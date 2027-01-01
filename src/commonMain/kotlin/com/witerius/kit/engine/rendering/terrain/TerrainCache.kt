package com.witerius.kit.engine.rendering.terrain

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.draw
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.witerius.kit.engine.core.mapChunks
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.rendering.freezeBitmap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlin.concurrent.Volatile
import kotlin.math.roundToInt

/** Screen pixels per world tile, already adjusted for density and camera zoom. */
fun terrainResolution(cellSize: Float): Int = when {
    cellSize < 12f -> 1
    cellSize < 24f -> 16
    cellSize < 48f -> 32
    cellSize < 96f -> 64
    else -> 128
}

/** Lets [drawFlat] draw the visible ground as if seen straight from above and puts it on the screen as in [viewport]. */
internal fun DrawScope.drawProjected(viewport: Viewport, drawFlat: DrawScope.(Viewport) -> Unit) {
    if (viewport.projection.isTopDown) return drawFlat(viewport)
    val cellSize = viewport.cellSize
    val [width, height] = viewport.endX - viewport.startX to viewport.endY - viewport.startY
    val flat = Viewport(
        size = Size(width * cellSize, height * cellSize),
        cameraPosition = Offset(viewport.startX + width / 2f, viewport.startY + height / 2f),
        cellSize = cellSize
    )
    val corner = WorldPosition(viewport.startX.toFloat(), viewport.startY.toFloat())
    withTransform({ transform(viewport.groundMatrix(corner, 1f / cellSize)) }) {
        draw(this, layoutDirection, drawContext.canvas, flat.size) { drawFlat(flat) }
    }
}

private const val HALF_DIAGONAL = .7072f

/** Coarse chunks that are painted at once when nothing better is ready. Their tiles have this many pixels. */
private const val COARSE = 8
private const val MAX_PAINTING = 4
private const val MEMORY_LIMIT = 96 * 1024 * 1024

/**
 * Ground painted once into square images, chunks.
 *
 * @param dispatcher if given, chunks are painted there, and until they are ready the ground is drawn from a coarse copy or
 * from the chunks of the previous zoom. The drawing code must then be safe to run on several threads at once and must not
 * read Compose state. Without it everything missing is painted at once, which may take long after a change of zoom
 */
class TerrainCache(
    private val chunkSize: Int = 32,
    private val maxChunks: Int = 256,
    private val dispatcher: CoroutineDispatcher? = null
) {
    private data class ChunkKey(val x: Int, val y: Int)

    /** Chunks of one resolution, the least recently used first. */
    private inner class Level(val resolution: Int) {
        val tiles = minOf(chunkSize, 512 / resolution)
        private val sidePx = tiles * resolution
        val limit = minOf(maxChunks, MEMORY_LIMIT / (4 * sidePx * sidePx))
        val chunks = linkedMapOf<ChunkKey, ImageBitmap>()
        val painting = HashSet<ChunkKey>()

        fun put(key: ChunkKey, bitmap: ImageBitmap) {
            chunks.remove(key)
            while (chunks.size >= limit) chunks.remove(chunks.keys.first())
            chunks[key] = bitmap
        }

        fun touch(key: ChunkKey): ImageBitmap? = chunks.remove(key)?.also { chunks[key] = it }

        /** Chunks in sight and up to [margin] chunks around them, the nearest to the middle first. */
        fun keysIn(viewport: Viewport, margin: Int = 0): List<ChunkKey> {
            val keys = ArrayList<ChunkKey>()
            for (y in viewport.startY.floorDiv(tiles) - margin..(viewport.endY - 1).floorDiv(tiles) + margin) {
                for (x in viewport.startX.floorDiv(tiles) - margin..(viewport.endX - 1).floorDiv(tiles) + margin) {
                    // Corners of the area around a turned screen are not visible.
                    if (!viewport.projection.isTopDown && !viewport.isVisible(
                            WorldPosition((x + .5f) * tiles, (y + .5f) * tiles), tiles * (HALF_DIAGONAL + margin)
                        )
                    ) continue
                    keys += ChunkKey(x, y)
                }
            }
            if (dispatcher == null) return keys
            val middle = viewport.cameraPosition / tiles.toFloat() - Offset(.5f, .5f)
            return keys.sortedBy { (Offset(it.x.toFloat(), it.y.toFloat()) - middle).getDistanceSquared() }
        }

        /** More chunks than this would push each other out on every frame. */
        fun fits(viewport: Viewport): Boolean {
            val columns = (viewport.endX - 1).floorDiv(tiles) - viewport.startX.floorDiv(tiles) + 1L
            val rows = (viewport.endY - 1).floorDiv(tiles) - viewport.startY.floorDiv(tiles) + 1L
            return columns * rows <= limit
        }

        fun paint(key: ChunkKey, density: Density, direction: LayoutDirection, drawChunk: DrawScope.(Viewport) -> Unit): ImageBitmap {
            val bitmap = ImageBitmap(sidePx, sidePx)
            val side = sidePx.toFloat()
            val viewport = Viewport(
                size = Size(side, side),
                cameraPosition = Offset((key.x + .5f) * tiles, (key.y + .5f) * tiles),
                cellSize = resolution.toFloat()
            )
            CanvasDrawScope().draw(density, direction, Canvas(bitmap), Size(side, side)) { drawChunk(viewport) }
            bitmap.freezeBitmap()
            return bitmap
        }
    }

    private class Painted(val level: Any, val key: Any, val version: Int, val bitmap: Result<ImageBitmap?>)

    @Volatile
    private var current = Level(1)

    /** Chunks of the last zoom, shown while those of the new one are painted. */
    private var previous: Level? = null
    private val coarse = Level(COARSE)

    private val scope = dispatcher?.let { CoroutineScope(SupervisorJob() + it) }
    private val results = Channel<Painted>(Channel.UNLIMITED)
    private var redraw by mutableStateOf(Unit, neverEqualPolicy())
    private var version = 0
    private var paintingCount = 0

    init {
        require(chunkSize > 0)
        require(maxChunks > 0)
    }

    fun draw(
        scope: DrawScope,
        viewport: Viewport,
        drawChunk: DrawScope.(Viewport) -> Unit
    ) = draw(scope, viewport, 1, drawChunk)

    /** Keep one level resident. Bound bitmap sides and total RGBA pixel storage. */
    fun draw(
        scope: DrawScope,
        viewport: Viewport,
        pixelsPerTile: Int,
        drawChunk: DrawScope.(Viewport) -> Unit
    ) = with(scope) {
        require(pixelsPerTile in 1..512)
        if (current.resolution != pixelsPerTile) {
            if (dispatcher != null && current.chunks.isNotEmpty()) previous = current
            current = Level(pixelsPerTile)
        }
        if (!current.fits(viewport)) {
            drawProjected(viewport, drawChunk)
            return@with
        }
        val keys = current.keysIn(viewport)
        if (dispatcher == null) {
            for (key in keys) {
                val bitmap = current.touch(key) ?: current.paint(key, this, layoutDirection, drawChunk).also { current.put(key, it) }
                drawChunk(bitmap, current, key, viewport)
            }
            return@with
        }

        // Reading the state makes the canvas redraw when a chunk is ready.
        redraw
        receive()
        val missing = keys.filter { current.touch(it) == null }
        if (missing.isNotEmpty()) {
            drawCoarse(viewport, drawChunk)
            previous?.let { level ->
                for (key in level.keysIn(viewport)) level.touch(key)?.let { drawChunk(it, level, key, viewport) }
            }
            startPainting(missing, this, drawChunk)
        } else {
            previous = null
            // The next chunks are ready before the camera gets there.
            val around = current.keysIn(viewport, margin = 1)
            if (around.size <= current.limit) startPainting(around.filter { it !in current.chunks }, this, drawChunk)
        }
        for (key in keys) current.chunks[key]?.let { drawChunk(it, current, key, viewport) }
    }

    private fun DrawScope.drawCoarse(viewport: Viewport, drawChunk: DrawScope.(Viewport) -> Unit) {
        if (!coarse.fits(viewport)) return
        val keys = coarse.keysIn(viewport)
        val missing = keys.filter { coarse.touch(it) == null }
        mapChunks(missing.size, 1) { from, until ->
            (from until until).map { missing[it] to coarse.paint(missing[it], this, layoutDirection, drawChunk) }
        }.forEach { part -> part.forEach { [key, bitmap] -> coarse.put(key, bitmap) } }
        for (key in keys) coarse.chunks[key]?.let { drawChunk(it, coarse, key, viewport) }
    }

    private fun startPainting(keys: List<ChunkKey>, scope: DrawScope, drawChunk: DrawScope.(Viewport) -> Unit) {
        val level = current
        val startedIn = version
        val density = Density(scope.density, scope.fontScale)
        val direction = scope.layoutDirection
        for (key in keys) {
            if (paintingCount >= MAX_PAINTING) return
            if (!level.painting.add(key)) continue
            paintingCount++
            this.scope!!.launch {
                val bitmap = runCatching {
                    // Nobody needs this chunk after another change of zoom.
                    if (level === current) level.paint(key, density, direction, drawChunk) else null
                }
                results.trySend(Painted(level, key, startedIn, bitmap))
                redraw = Unit
            }
        }
    }

    private fun receive() {
        while (true) {
            val painted = results.tryReceive().getOrNull() ?: return
            paintingCount--
            val bitmap = painted.bitmap.getOrThrow()
            if (painted.level !== current || bitmap == null) continue
            val key = painted.key as ChunkKey
            current.painting -= key
            if (painted.version == version) current.put(key, bitmap)
        }
    }

    private fun DrawScope.drawChunk(bitmap: ImageBitmap, level: Level, key: ChunkKey, viewport: Viewport) {
        val tiles = level.tiles
        val cellSize = viewport.cellSize
        val x = key.x * tiles
        val y = key.y * tiles
        if (!viewport.projection.isTopDown) {
            // Chunks overlap by a pixel, otherwise their smoothed edges leave light seams.
            val overlap = 1f + 1f / (tiles * cellSize * viewport.projection.squash)
            withTransform({ transform(viewport.groundMatrix(WorldPosition(x.toFloat(), y.toFloat()), overlap)) }) {
                drawImage(bitmap, dstSize = IntSize(tiles, tiles), filterQuality = FilterQuality.Low)
            }
            return
        }
        val origin = viewport.origin
        val left = (origin.x + x * cellSize).roundToInt()
        val top = (origin.y + y * cellSize).roundToInt()
        val right = (origin.x + (x + tiles) * cellSize).roundToInt()
        val bottom = (origin.y + (y + tiles) * cellSize).roundToInt()
        drawImage(
            image = bitmap,
            dstOffset = IntOffset(left, top),
            dstSize = IntSize(right - left, bottom - top),
            filterQuality = if (level.resolution == 1) FilterQuality.None else FilterQuality.Low
        )
    }

    fun clear() {
        version++
        current.chunks.clear()
        coarse.chunks.clear()
        previous = null
    }

    fun invalidate(x: Int, y: Int) {
        version++
        for (level in listOfNotNull(current, previous, coarse)) {
            level.chunks.remove(ChunkKey(x.floorDiv(level.tiles), y.floorDiv(level.tiles)))
        }
    }
}
