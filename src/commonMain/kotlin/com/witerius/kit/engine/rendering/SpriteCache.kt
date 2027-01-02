package com.witerius.kit.engine.rendering

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.witerius.kit.engine.rendering.characters.AtlasArt
import com.witerius.kit.engine.rendering.characters.AtlasClip
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Character graphics in memory, never more than [limitBytes].
 *
 * Clips are loaded in the background when they first appear on screen, at the smallest scale that is not enlarged.
 * Vector art loads view by view: a lone character takes the space of the view it shows, not of all of them.
 * They share a few large textures, so sprites of different characters stay in one batch.
 * When space runs out, the clips unseen for the longest time are dropped. Visible ones never are.
 *
 * - While a scale loads, the closest loaded one is drawn, and while a view loads, the closest loaded view.
 *   A character with nothing loaded is not drawn yet, unless it has a still picture, see [keepStills].
 * - If everything visible does not fit, the largest cells are replaced with halved ones until it does.
 *   Such sprites look softer. Art with `keepSharp` is reduced last. Full detail returns once there is room for it.
 *
 * The limit covers pixels in RAM. The GPU keeps its own copy of the visible part, and Skia allows 256 MB for all
 * textures by default. With a higher limit also raise the skiko.gpu.resourceCacheLimit system property before the
 * window opens, otherwise textures are uploaded again on every frame.
 * Up to four sheets being loaded, or eight with a [store], are not counted.
 *
 * A changed page is uploaded to the GPU whole, so uploads are rare and carry several clips at once.
 * From about 220 MB the pages are 4096 pixels wide instead of 2048, so up to about 1.1 GB fits into the 16 pages
 * of one draw call. More pages break the batches of a mixed crowd into hundreds of calls per frame.
 * Test a limit of 1 GB on real hardware: on a GTX 1060 with Direct3D the driver sometimes reset the GPU
 * while sprites were loading. At 512 MB it did so only with smaller pages.
 *
 * BaseGameField calls [beginFrame] itself. Call it once per frame when drawing without a field. Render thread only.
 */
class SpriteCache(
    limitBytes: Long = DEFAULT_LIMIT,
    dispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    /** At least 32 MB. A change drops everything loaded, so set it before the game field opens. */
    var limitBytes: Long = checkedLimit(limitBytes)
        set(value) {
            if (field == value) return
            field = checkedLimit(value)
            pageSide = pageSideFor(field)
            clear()
        }

    private var pageSide = pageSideFor(limitBytes)

    /**
     * [com.witerius.kit.engine.math.Projection.squash] for the steps of vector art. BaseGameField sets it itself.
     * A change drops everything loaded, so fields with different projections need separate caches.
     */
    var groundSquash: Float = 1f
        set(value) {
            if (field == value) return
            field = value
            clear()
        }

    /**
     * Where drawn sheets are kept between launches, for example FileSheetStore on desktop. Reading one is several times
     * faster than drawing, so sharp frames appear sooner. Only art with a name is kept, see [AtlasArt.named].
     */
    var store: SheetStore? = null

    /** Pixels currently held, in bytes. */
    val usedBytes: Long get() = pages.sumOf { it.bytes } + frameBytes

    /** True while some visible sprites are drawn from reduced copies because of the limit. */
    val isReduced: Boolean get() = visible.any { it.frame >= frame - 1 && it.reduced }

    /** One scale of some [rows] of a clip. [pages] and [sources] are set while it is loaded, a cell per frame, row by row. */
    internal class Level(val clip: AtlasClip, val rows: IntRange, val cellSize: Int) {
        val block = SpritePage.blockFor(cellSize)
        val bytes = 4L * block * block * rows.count() * clip.frameCount
        var pages: List<SpritePage> = emptyList()
        var sources: List<IntRect> = emptyList()
        var loading = false
        var lastUsed = 0L
        var lastRequested = 0L

        val loaded get() = pages.isNotEmpty()

        /** Index of a cell in [pages]. If [row] is not here, this level replaces it while it loads. */
        fun cellOf(row: Int, frame: Int) = (if (row in rows) row - rows.first else 0) * clip.frameCount + frame
    }

    /** What the current frame needs from a clip. */
    private class ClipState(val clip: AtlasClip) {
        /** All scales of every part of the clip, see [AtlasClip.parts]. */
        val parts = clip.parts.map { rows -> clip.cellSizes.map { Level(clip, rows, it) } }
        var frame = -1L
        val wanted = parts.map { BooleanArray(clip.cellSizes.size) }
        var keepSharp = false
        var reduced = false
    }

    private class Loaded(val level: Level, val generation: Int, val sheet: Result<ImageBitmap>) {
        /** Where the cells go. */
        var cells = emptyList<Pair<SpritePage, IntOffset>>()

        /** Pages with cells of this sheet that were not uploaded yet. */
        val unsent = HashSet<SpritePage>()
    }

    private class Frame(val image: ImageBitmap) {
        var lastUsed = 0L
        val bytes get() = 4L * image.width * image.height
    }

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val results = Channel<Loaded>(Channel.UNLIMITED)
    private var redraw by mutableStateOf(Unit, neverEqualPolicy())

    /** How much went to the GPU since the start. */
    internal var uploadedBytes = 0L
        private set

    private var frame = 0L
    private var generation = 0
    private var inFlight = 0
    private val states = HashMap<AtlasClip, ClipState>()
    private val visible = ArrayList<ClipState>()
    private val requested = LinkedHashSet<Level>()
    private val waiting = ArrayList<Loaded>()

    // Sheets being copied into the pages in the background.
    private val copying = ArrayList<Loaded>()
    private val copied = Channel<Loaded>(Channel.UNLIMITED)

    // Sheets that are in the pages, but not on the GPU yet.
    private val placed = ArrayList<Loaded>()
    private var placedSince = 0L
    private var lastUpload = -1000L
    private val residents = LinkedHashSet<Level>()
    private val pages = ArrayList<SpritePage>()

    // Small pictures that are never dropped. They count towards the limit, but not towards the demand.
    private var stills = emptyList<Level>()
    private val stillBytes get() = stills.sumOf { if (it.loaded) it.bytes else 0L }

    // Larger cells are halved down to this size, see chooseMaxCell.
    private var maxCell = SpritePage.SIDE
    private var reduceSharp = false
    private var roomyFrames = 0

    // Idle frames of vector art, drawn at the exact screen size.
    private val frames = HashMap<Any, Frame>()
    private var frameBytes = 0L

    private val frameLimit get() = limitBytes / 8
    private val pageBytes get() = SpritePage.bytesOf(pageSide)
    private val pageLimit get() = (pageBudget(limitBytes) / pageBytes).toInt()

    /** Takes in what was loaded since the previous frame and starts new loads. Call inside the draw block. */
    fun beginFrame() {
        // Reading the state makes the canvas redraw when a load finishes.
        redraw
        chooseMaxCell()
        frame++
        visible.clear()
        receive()
        placeWaiting()
        uploadPage()
        requestStills()
        startLoads()
        requested.clear()
    }

    fun clear() {
        generation++
        inFlight = 0
        states.clear()
        visible.clear()
        requested.clear()
        waiting.clear()
        copying.clear()
        placed.clear()
        lastUpload = -1000
        residents.clear()
        pages.clear()
        frames.clear()
        frameBytes = 0
        stills = stills.map { Level(it.clip, it.rows, it.cellSize) }
        maxCell = SpritePage.SIDE
        reduceSharp = false
        roomyFrames = 0
        redraw = Unit
    }

    /**
     * Keeps a small still picture of every art in memory, 320 KB each, to show until its frames are ready. Without it
     * a character that appears suddenly is invisible for a moment. They are drawn after everything visible.
     * Call it on every frame if you like: the same list costs nothing.
     */
    fun keepStills(arts: Collection<AtlasArt>) {
        val clips = arts.mapNotNull { it.still }
        if (clips.size == stills.size && clips.indices.all { stills[it].clip === clips[it] }) return
        for (old in stills) if (old.clip !in clips && old.loaded) old.lastUsed = frame
        val known = stills.associateBy { it.clip }
        stills = clips.map { clip -> known[clip] ?: Level(clip, clip.rows.indices, clip.cellSize) }
    }

    /** The picture of [clip] from [keepStills] if it is ready. */
    internal fun stillOf(clip: AtlasClip?): Level? =
        if (clip == null) null else stills.firstOrNull { it.clip === clip }?.takeIf { it.loaded }

    private fun requestStills() {
        // The first ones wait until nothing visible is missing.
        for (still in stills) {
            still.lastRequested = frame
            if (!still.loaded) requested += still
        }
    }

    /** What to draw [row] of [clip] from at [side] pixels, or null if nothing is loaded yet. Requests the right scale. */
    internal fun levelFor(clip: AtlasClip, row: Int, side: Float, keepSharp: Boolean): Level? {
        val state = states.getOrPut(clip) { ClipState(clip) }
        if (state.frame != frame) {
            state.frame = frame
            state.wanted.forEach { it.fill(false) }
            state.keepSharp = false
            state.reduced = false
            visible += state
        }
        state.keepSharp = state.keepSharp || keepSharp
        val part = clip.partOf(row)
        val levels = state.parts[part]
        val wanted = levels.indexOfLast { it.cellSize >= side }.coerceAtLeast(0)
        state.wanted[part][wanted] = true
        val index = reducedIndex(state, wanted, maxCell, reduceSharp)
        if (index != wanted) state.reduced = true

        var level = levels[index]
        level.lastRequested = frame
        if (!level.loaded) {
            requested += level
            // A moment in the old view is less noticeable than a jump to another animation.
            level = closest(levels, index)
                ?: clip.partsNear(row).firstNotNullOfOrNull { closest(state.parts[it], index) }
                ?: return null
        }
        level.lastUsed = frame
        return level
    }

    /** The loaded scale to use instead of the one at [index], preferably a larger one. */
    private fun closest(levels: List<Level>, index: Int): Level? {
        for (i in index downTo 0) if (levels[i].loaded) return levels[i]
        for (i in index + 1..levels.lastIndex) if (levels[i].loaded) return levels[i]
        return null
    }

    /** True if [clip] can be drawn right now, at least at some scale. */
    internal fun isLoaded(clip: AtlasClip) = states[clip]?.parts?.any { part -> part.any { it.loaded } } == true

    /** A cached picture for [key], or null if it does not fit next to the ones already used in this frame. */
    internal fun frameFor(key: Any, width: Int, height: Int, create: () -> ImageBitmap): ImageBitmap? {
        val cached = frames[key] ?: run {
            val bytes = 4L * width * height
            if (bytes > frameLimit) return null
            while (frameBytes + bytes > frameLimit) {
                val oldest = frames.minBy { it.value.lastUsed }
                if (oldest.value.lastUsed == frame) return null
                frames.remove(oldest.key)
                frameBytes -= oldest.value.bytes
            }
            Frame(create()).also {
                frames[key] = it
                frameBytes += it.bytes
            }
        }
        cached.lastUsed = frame
        return cached.image
    }

    private fun reducedIndex(state: ClipState, wanted: Int, maxCell: Int, reduceSharp: Boolean): Int {
        if (state.keepSharp && !reduceSharp) return wanted
        val fitting = state.parts[0].indexOfFirst { it.block <= maxCell }
        return if (fitting < 0) state.parts[0].lastIndex else maxOf(wanted, fitting)
    }

    /** Space needed by the clips of the last frame if cells were at most [maxCell]. */
    private fun demand(maxCell: Int, reduceSharp: Boolean): Long = visible.sumOf { state ->
        state.parts.indices.sumOf { part ->
            val indices = HashSet<Int>()
            state.wanted[part].forEachIndexed { i, wanted ->
                if (wanted) indices += reducedIndex(state, i, maxCell, reduceSharp)
            }
            indices.sumOf { state.parts[part][it].bytes }
        }
    }

    /**
     * Shrinks cells at once when the visible clips do not fit, but enlarges them only after a second with
     * plenty of room. Otherwise characters at the edge of the screen would cause endless reloading.
     */
    private fun chooseMaxCell() {
        val capacity = pageLimit * pageBytes - stillBytes
        // Some space stays free: old and new scales coexist for a few frames.
        val tight = capacity * 9 / 10
        val roomy = capacity * 3 / 4
        if (demand(maxCell, reduceSharp) > tight) {
            roomyFrames = 0
            while (demand(maxCell, reduceSharp) > tight) {
                if (maxCell > SpritePage.MIN_BLOCK) maxCell /= 2
                else if (!reduceSharp) {
                    // Sharp art alone is too much, so it shares the limit with the rest.
                    reduceSharp = true
                    maxCell = SpritePage.SIDE
                } else break
            }
            return
        }
        if (maxCell == SpritePage.SIDE && !reduceSharp) return
        val nextSharp = reduceSharp && demand(SpritePage.MIN_BLOCK, false) > roomy
        val nextCell = if (nextSharp == reduceSharp) minOf(maxCell * 2, SpritePage.SIDE) else SpritePage.MIN_BLOCK
        if (demand(nextCell, nextSharp) > roomy) {
            roomyFrames = 0
        } else if (++roomyFrames >= ROOMY_FRAMES) {
            roomyFrames = 0
            maxCell = nextCell
            reduceSharp = nextSharp
        }
    }

    private fun receive() {
        while (true) {
            val loaded = results.tryReceive().getOrNull() ?: return
            if (loaded.generation != generation) continue
            loaded.sheet.getOrThrow()
            waiting += loaded
        }
    }

    private fun placeWaiting() {
        val iterator = waiting.iterator()
        while (iterator.hasNext()) {
            val loaded = iterator.next()
            val level = loaded.level
            // Nobody needs this scale anymore, for example after a quick zoom.
            if (frame - level.lastRequested > GRACE_FRAMES) {
                level.loading = false
            } else {
                loaded.cells = allocate(level.block, level.rows.count() * level.clip.frameCount) ?: continue
                loaded.cells.mapTo(loaded.unsent) { it.first }
                copying += loaded
                scope.launch {
                    loaded.copyToPages()
                    copied.trySend(loaded)
                    redraw = Unit
                }
            }
            inFlight--
            iterator.remove()
        }
        while (true) {
            val loaded = copied.tryReceive().getOrNull() ?: break
            if (loaded.generation != generation) continue
            copying -= loaded
            if (placed.isEmpty()) placedSince = frame
            placed += loaded
        }
        if (waiting.isNotEmpty() || placed.isNotEmpty()) redraw = Unit
    }

    /**
     * Any change uploads the whole page, as a new texture. Many of them in a row cause hitches and may even hang
     * the graphics driver, so an upload brings several sheets at once, and uploads have pauses between them.
     */
    private fun uploadPage() {
        val rest = pageBytes / UPLOAD_PER_FRAME
        if (frame - lastUpload < rest) return
        // The next upload is not soon, so the first sheet of a new scene waits a little for the others.
        val more = inFlight > 0 || copying.isNotEmpty() || requested.any { !it.loaded && !it.loading }
        if (more && frame - placedSince < GATHER_FRAMES) return
        val ready = HashMap<SpritePage, Long>()
        for (loaded in placed) for (page in loaded.unsent) ready[page] = (ready[page] ?: 0L) + loaded.level.bytes
        val [page, bytes] = ready.maxByOrNull { it.value } ?: return
        // A page with little new for it waits twice as long: more may come.
        if (bytes < pageBytes / 4 && frame - lastUpload < rest * 2) return
        lastUpload = frame
        uploadedBytes += page.bytes
        val iterator = placed.iterator()
        while (iterator.hasNext()) {
            val loaded = iterator.next()
            if (!loaded.unsent.remove(page)) continue
            if (loaded.unsent.isNotEmpty()) continue
            iterator.remove()
            val level = loaded.level
            level.pages = loaded.cells.map { it.first }
            level.sources = loaded.cells.map { IntRect(it.second, IntSize(level.cellSize, level.cellSize)) }
            level.lastUsed = if (level in stills) NEVER_DROPPED else frame
            level.loading = false
            residents += level
        }
        page.commit()
    }

    private fun Loaded.copyToPages() {
        val pixels = sheet.getOrThrow()
        val columns = level.clip.frameCount
        val writers = HashMap<SpritePage, SpritePage.Writer>()
        cells.forEachIndexed { i, [page, position] ->
            val source = IntOffset(i % columns, i / columns) * level.cellSize.toFloat()
            writers.getOrPut(page) { page.writer() }.write(pixels, source, level.cellSize, position, level.block)
        }
    }

    private fun allocate(block: Int, count: Int): List<Pair<SpritePage, IntOffset>>? {
        val cells = ArrayList<Pair<SpritePage, IntOffset>>(count)
        val dirty = HashSet<SpritePage>()
        for (loaded in copying) dirty += loaded.unsent
        for (loaded in placed) dirty += loaded.unsent
        // Every changed page is uploaded whole, so a clip should touch as few of them as possible:
        // the fullest page with room for all cells, then a new page, then what is left after evictions.
        // A clip larger than a page takes only as many pages as its cells need.
        val run = minOf(count, SpritePage.capacity(pageSide, block))
        while (pages.sumOf { it.roomFor(block) } < count ||
            pages.size < pageLimit && pages.none { it.roomFor(block) >= run }
        ) {
            if (pages.size < pageLimit) pages += SpritePage(pageSide)
            else if (!evictOldest()) return null
        }
        while (cells.size < count) {
            val left = count - cells.size
            val page = pages.filter { it.roomFor(block) >= left }
                .minWithOrNull(compareBy({ it !in dirty }, { it.roomFor(block) }))
                ?: pages.maxBy { it.roomFor(block) }
            repeat(minOf(left, page.roomFor(block))) { cells += page to page.allocate(block) }
            dirty += page
        }
        return cells
    }

    private fun evictOldest(): Boolean {
        val oldest = residents.minByOrNull { it.lastUsed } ?: return false
        // A frame recorded a moment ago may still be on its way to the screen.
        if (frame - oldest.lastUsed <= GRACE_FRAMES) return false
        residents -= oldest
        oldest.pages.forEachIndexed { i, page -> page.free(oldest.sources[i].topLeft, oldest.block) }
        oldest.pages = emptyList()
        oldest.sources = emptyList()
        return true
    }

    private fun startLoads() {
        if (requested.isEmpty()) return
        // Still pictures go last. Clips with nothing to show go first, then views shown from another side, then other scales.
        val queue = requested.filter { !it.loaded && !it.loading }.sortedBy { level ->
            val parts = states[level.clip]?.parts ?: return@sortedBy 3
            when {
                parts.none { part -> part.any { it.loaded } } -> 0
                parts[level.clip.partOf(level.rows.first)].none { it.loaded } -> 1
                else -> 2
            }
        }
        // A finished load gives its place to another only in the next frame, and reading takes less than a frame.
        val limit = if (store == null) MAX_LOADS else MAX_LOADS * 2
        for (level in queue) {
            if (inFlight >= limit) break
            level.loading = true
            inFlight++
            val startedIn = generation
            val squash = groundSquash
            scope.launch {
                val sheet = runCatching { level.clip.loadSheet(level.cellSize, squash, level.rows, store) }
                results.trySend(Loaded(level, startedIn, sheet))
                redraw = Unit
            }
        }
        // Loads that finished at once, or did not get a slot, need another frame.
        redraw = Unit
    }

    companion object {
        const val DEFAULT_LIMIT = 256L * 1024 * 1024

        /** The cache used unless another one is passed. */
        val shared = SpriteCache()

        private const val MAX_LOADS = 4
        private const val GRACE_FRAMES = 3
        private const val GATHER_FRAMES = 10
        private const val ROOMY_FRAMES = 60
        private const val NEVER_DROPPED = Long.MAX_VALUE

        // Spreads mass loading over frames: how much goes to the GPU on average.
        private const val UPLOAD_PER_FRAME = 4L * 1024 * 1024

        private fun pageBudget(limitBytes: Long) = limitBytes - limitBytes / 8

        /**
         * Small pages are cheaper to upload, but there are more uploads, and with Direct3D frequent ones sometimes hang
         * the driver: on a GTX 1060 the more pages were sent, the more often. So pages are large wherever three fit.
         */
        private fun pageSideFor(limitBytes: Long): Int =
            if (pageBudget(limitBytes) >= SpritePage.bytesOf(TEXTURE_STRIDE) * 3) TEXTURE_STRIDE else SpritePage.SIDE

        private fun checkedLimit(bytes: Long): Long {
            require(bytes >= 32L * 1024 * 1024) { "The limit must be at least 32 MB" }
            return bytes
        }
    }
}
