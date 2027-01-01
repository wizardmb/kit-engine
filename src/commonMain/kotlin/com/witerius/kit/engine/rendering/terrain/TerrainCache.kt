package com.witerius.kit.engine.rendering.terrain

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.draw
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.rendering.freezeBitmap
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

class TerrainCache(
    private val chunkSize: Int = 32,
    private val maxChunks: Int = 256
) {
    private data class ChunkKey(
        val x: Int,
        val y: Int
    )

    private var resolution = 1
    private var tiles = chunkSize
    private val chunks = linkedMapOf<ChunkKey, ImageBitmap>()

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
        if (resolution != pixelsPerTile) {
            clear()
            resolution = pixelsPerTile
        }
        tiles = minOf(chunkSize, 512 / resolution)
        val sidePx = tiles * resolution
        val limit = minOf(maxChunks, (96 * 1024 * 1024) / (4 * sidePx * sidePx))
        val isTopDown = viewport.projection.isTopDown
        val cellSize = viewport.cellSize
        val origin = viewport.origin

        val startX = viewport.startX.floorDiv(tiles)
        val startY = viewport.startY.floorDiv(tiles)

        val endX = (viewport.endX - 1).floorDiv(tiles)
        val endY = (viewport.endY - 1).floorDiv(tiles)

        // A viewport that cannot fit would repeatedly evict its own visible chunks.
        if ((endX - startX + 1L) * (endY - startY + 1L) > limit) {
            drawProjected(viewport, drawChunk)
            return@with
        }

        for (cy in startY..endY) {
            for (cx in startX..endX) {
                // Corners of the area around a turned screen are not visible.
                if (!isTopDown && !viewport.isVisible(
                        WorldPosition((cx + .5f) * tiles, (cy + .5f) * tiles), tiles * HALF_DIAGONAL
                    )
                ) continue

                val key = ChunkKey(cx, cy)

                val bitmap = chunks.remove(key) ?: run {
                    if (chunks.size >= limit) {
                        chunks.remove(chunks.keys.first())
                    }

                    createChunk(scope, cx, cy, drawChunk)
                }

                chunks[key] = bitmap

                val x = cx * tiles
                val y = cy * tiles

                if (!isTopDown) {
                    // Chunks overlap by a pixel, otherwise their smoothed edges leave light seams.
                    val overlap = 1f + 1f / (tiles * cellSize * viewport.projection.squash)
                    val corner = WorldPosition(x.toFloat(), y.toFloat())
                    withTransform({ transform(viewport.groundMatrix(corner, overlap)) }) {
                        drawImage(bitmap, dstSize = IntSize(tiles, tiles), filterQuality = FilterQuality.Low)
                    }
                    continue
                }

                val left = (origin.x + x * cellSize).roundToInt()
                val top = (origin.y + y * cellSize).roundToInt()

                val right =
                    (origin.x + (x + tiles) * cellSize).roundToInt()

                val bottom =
                    (origin.y + (y + tiles) * cellSize).roundToInt()

                drawImage(
                    image = bitmap,
                    dstOffset = IntOffset(left, top),
                    dstSize = IntSize(right - left, bottom - top),
                    filterQuality = if (resolution == 1) FilterQuality.None else FilterQuality.Low
                )
            }
        }
    }

    private fun createChunk(
        scope: DrawScope,
        cx: Int,
        cy: Int,
        drawChunk: DrawScope.(Viewport) -> Unit
    ): ImageBitmap {
        val pixels = tiles * resolution
        val bitmap = ImageBitmap(pixels, pixels)
        val side = pixels.toFloat()

        val viewport = Viewport(
            size = Size(side, side),
            cameraPosition = Offset(
                (cx + .5f) * tiles,
                (cy + .5f) * tiles
            ),
            cellSize = resolution.toFloat()
        )

        CanvasDrawScope().draw(
            density = scope,
            layoutDirection = scope.layoutDirection,
            canvas = Canvas(bitmap),
            size = Size(side, side)
        ) {
            drawChunk(viewport)
        }

        bitmap.freezeBitmap()

        return bitmap
    }

    fun clear() {
        chunks.clear()
    }

    fun invalidate(x: Int, y: Int) {
        chunks.remove(
            ChunkKey(
                x.floorDiv(tiles),
                y.floorDiv(tiles)
            )
        )
    }
}