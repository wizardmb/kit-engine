package com.witerius.kit.engine.rendering

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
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
 * They share a few large textures, so sprites of different characters stay in one batch.
 * When space runs out, the clips unseen for the longest time are dropped. Visible ones never are.
 *
 * - While a scale loads, the closest loaded one is drawn. A clip with no loaded scale is not drawn yet.
 * - If everything visible does not fit, the largest cells are replaced with halved ones until it does.
 *   Such sprites look softer. Art with `keepSharp` is reduced last. Full detail returns once there is room for it.
 *
 * The limit covers pixels in RAM. The GPU keeps its own copy of the visible part, and Skia allows 256 MB for all
 * textures by default. With a higher limit also raise the skiko.gpu.resourceCacheLimit system property before the
 * window opens, otherwise textures are uploaded again on every frame.
 * Up to four sheets being loaded are not counted.
 *
 * From about 310 MB the pages are 4096 pixels wide instead of 2048, so up to about 1.1 GB fits into the 16 pages
 * of one draw call. More pages break the batches of a mixed crowd into hundreds of calls per frame.
 * Test a limit of 1 GB on real hardware: on a GTX 1060 with Direct3D the driver sometimes reset the GPU
 * while sprites were loading, at 512 MB it never did.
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

    /** Pixels currently held, in bytes. */
    val usedBytes: Long get() = pages.sumOf { it.bytes } + frameBytes

    /** True while some visible sprites are drawn from reduced copies because of the limit. */
    val isReduced: Boolean get() = visible.any { it.frame >= frame - 1 && it.reduced }

    /** One scale of a clip. [pages] and [sources] are set while it is loaded, a cell per frame, row by row. */
    internal class Level(val clip: AtlasClip, val cellSize: Int) {
        val block = SpritePage.blockFor(cellSize)
        val bytes = 4L * block * block * clip.rows.size * clip.frameCount
        var pages: List<SpritePage> = emptyList()
        var sources: List<IntRect> = emptyList()
        var loading = false
        var lastUsed = 0L
        var lastRequested = 0L

        val loaded get() = pages.isNotEmpty()
    }

    /** What the current frame needs from a clip. */
    private class ClipState(val clip: AtlasClip) {
        val levels = clip.cellSizes.map { Level(clip, it) }
        var frame = -1L
        var wanted = BooleanArray(levels.size)
        var keepSharp = false
        var reduced = false
    }

    private class Loaded(val level: Level, val generation: Int, val sheet: Result<ImageBitmap>)

    private class Frame(val image: ImageBitmap) {
        var lastUsed = 0L
        val bytes get() = 4L * image.width * image.height
    }

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val results = Channel<Loaded>(Channel.UNLIMITED)
    private var redraw by mutableStateOf(Unit, neverEqualPolicy())

    private var frame = 0L
    private var generation = 0
    private var inFlight = 0
    private val states = HashMap<AtlasClip, ClipState>()
    private val visible = ArrayList<ClipState>()
    private val requested = LinkedHashSet<Level>()
    private val waiting = ArrayList<Loaded>()
    private val residents = LinkedHashSet<Level>()
    private val pages = ArrayList<SpritePage>()

    // Larger cells are halved down to this size, see chooseMaxCell.
    private var maxCell = SpritePage.SIDE
    private var reduceSharp = false
    private var roomyFrames = 0

    // Idle frames of vector art, drawn at the exact screen size.
    private val frames = HashMap<Any, Frame>()
    private var frameBytes = 0L

    private val frameLimit get() = limitBytes / 8
    private val pageLimit get() = (pageBudget(limitBytes) / SpritePage.bytesOf(pageSide)).toInt()

    /** Takes in what was loaded since the previous frame and starts new loads. Call inside the draw block. */
    fun beginFrame() {
        // Reading the state makes the canvas redraw when a load finishes.
        redraw
        chooseMaxCell()
        frame++
        visible.clear()
        receive()
        placeWaiting()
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
        residents.clear()
        pages.clear()
        frames.clear()
        frameBytes = 0
        maxCell = SpritePage.SIDE
        reduceSharp = false
        roomyFrames = 0
        redraw = Unit
    }

    /** The loaded scale of [clip] to draw at [side] pixels, or null if there is none yet. Requests the right one. */
    internal fun levelFor(clip: AtlasClip, side: Float, keepSharp: Boolean): Level? {
        val state = states.getOrPut(clip) { ClipState(clip) }
        if (state.frame != frame) {
            state.frame = frame
            state.wanted.fill(false)
            state.keepSharp = false
            state.reduced = false
            visible += state
        }
        state.keepSharp = state.keepSharp || keepSharp
        val levels = state.levels
        val wanted = levels.indexOfLast { it.cellSize >= side }.coerceAtLeast(0)
        state.wanted[wanted] = true
        val index = reducedIndex(state, wanted, maxCell, reduceSharp)
        if (index != wanted) state.reduced = true

        var level = levels[index]
        level.lastRequested = frame
        if (!level.loaded) {
            requested += level
            level = (index - 1 downTo 0).firstNotNullOfOrNull { i -> levels[i].takeIf { it.loaded } }
                ?: (index + 1..levels.lastIndex).firstNotNullOfOrNull { i -> levels[i].takeIf { it.loaded } }
                ?: return null
        }
        level.lastUsed = frame
        return level
    }

    /** True if [clip] can be drawn right now, at least at some scale. */
    internal fun isLoaded(clip: AtlasClip) = states[clip]?.levels?.any { it.loaded } == true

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
        val fitting = state.levels.indexOfFirst { it.block <= maxCell }
        return if (fitting < 0) state.levels.lastIndex else maxOf(wanted, fitting)
    }

    /** Space needed by the clips of the last frame if cells were at most [maxCell]. */
    private fun demand(maxCell: Int, reduceSharp: Boolean): Long = visible.sumOf { state ->
        val indices = HashSet<Int>()
        state.wanted.forEachIndexed { i, wanted ->
            if (wanted) indices += reducedIndex(state, i, maxCell, reduceSharp)
        }
        indices.sumOf { state.levels[it].bytes }
    }

    /**
     * Shrinks cells at once when the visible clips do not fit, but enlarges them only after a second with
     * plenty of room. Otherwise characters at the edge of the screen would cause endless reloading.
     */
    private fun chooseMaxCell() {
        val capacity = pageLimit * SpritePage.bytesOf(pageSide)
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
        val dirty = LinkedHashSet<SpritePage>()
        var written = 0L
        val iterator = waiting.iterator()
        while (iterator.hasNext() && written < BYTES_PER_FRAME && dirty.sumOf { it.bytes } < UPLOAD_PER_FRAME) {
            val loaded = iterator.next()
            val level = loaded.level
            // Nobody needs this scale anymore, for example after a quick zoom.
            val stale = frame - level.lastRequested > GRACE_FRAMES
            if (!stale) {
                if (!place(level, loaded.sheet.getOrThrow(), dirty)) continue
                written += level.bytes
            }
            level.loading = false
            inFlight--
            iterator.remove()
        }
        dirty.forEach { it.commit() }
        if (waiting.isNotEmpty()) redraw = Unit
    }

    private fun place(level: Level, sheet: ImageBitmap, dirty: MutableSet<SpritePage>): Boolean {
        val rows = level.clip.rows.size
        val columns = level.clip.frameCount
        val cells = allocate(level.block, rows * columns, dirty) ?: return false
        cells.forEachIndexed { i, [page, position] ->
            val source = IntOffset(i % columns, i / columns) * level.cellSize.toFloat()
            page.write(sheet, source, level.cellSize, position, level.block)
            dirty += page
        }
        level.pages = cells.map { it.first }
        level.sources = cells.map { IntRect(it.second, IntSize(level.cellSize, level.cellSize)) }
        level.lastUsed = frame
        residents += level
        return true
    }

    private fun allocate(block: Int, count: Int, dirty: Set<SpritePage>): List<Pair<SpritePage, IntOffset>>? {
        val cells = ArrayList<Pair<SpritePage, IntOffset>>(count)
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
        // Clips with nothing to show go first.
        val queue = requested.filter { !it.loaded && !it.loading }
            .sortedBy { level -> states.getValue(level.clip).levels.any { it.loaded } }
        for (level in queue) {
            if (inFlight >= MAX_LOADS) break
            level.loading = true
            inFlight++
            val startedIn = generation
            val squash = groundSquash
            scope.launch {
                val sheet = runCatching { level.clip.loadSheet(level.cellSize, squash) }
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
        private const val ROOMY_FRAMES = 60

        // Spreads mass loading over frames: every changed page is uploaded to the GPU whole.
        private const val BYTES_PER_FRAME = 2L * 1024 * 1024
        private const val UPLOAD_PER_FRAME = 32L * 1024 * 1024

        private fun pageBudget(limitBytes: Long) = limitBytes - limitBytes / 8

        /** The smallest page that lets one draw call reach the whole budget. Small pages are cheaper to upload. */
        private fun pageSideFor(limitBytes: Long): Int {
            var side = SpritePage.SIDE
            while (side < TEXTURE_STRIDE && pageBudget(limitBytes) / SpritePage.bytesOf(side) > MAX_TEXTURES) side *= 2
            return side
        }

        private fun checkedLimit(bytes: Long): Long {
            require(bytes >= 32L * 1024 * 1024) { "The limit must be at least 32 MB" }
            return bytes
        }
    }
}
