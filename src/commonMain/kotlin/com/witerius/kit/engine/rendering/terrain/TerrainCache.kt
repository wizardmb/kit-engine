package com.witerius.kit.engine.rendering.terrain

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.rendering.freezeBitmap
import kotlin.math.roundToInt

class TerrainCache(
    private val chunkSize: Int = 32,
    private val maxChunks: Int = 256
) {
    private data class ChunkKey(
        val x: Int,
        val y: Int
    )

    private val chunks = linkedMapOf<ChunkKey, ImageBitmap>()

    init {
        require(chunkSize > 0)
        require(maxChunks > 0)
    }

    fun draw(
        scope: DrawScope,
        viewport: Viewport,
        drawChunk: DrawScope.(Viewport) -> Unit
    ) = with(scope) {
        val cellSize = viewport.cellSize
        val origin = viewport.origin

        val startX = viewport.startX.floorDiv(chunkSize)
        val startY = viewport.startY.floorDiv(chunkSize)

        val endX = (viewport.endX - 1).floorDiv(chunkSize)
        val endY = (viewport.endY - 1).floorDiv(chunkSize)

        for (cy in startY..endY) {
            for (cx in startX..endX) {
                val key = ChunkKey(cx, cy)

                val bitmap = chunks.getOrPut(key) {
                    if (chunks.size >= maxChunks) {
                        chunks.remove(chunks.keys.first())
                    }

                    createChunk(scope, cx, cy, drawChunk)
                }

                val x = cx * chunkSize
                val y = cy * chunkSize

                val left = (origin.x + x * cellSize).roundToInt()
                val top = (origin.y + y * cellSize).roundToInt()

                val right =
                    (origin.x + (x + chunkSize) * cellSize).roundToInt()

                val bottom =
                    (origin.y + (y + chunkSize) * cellSize).roundToInt()

                drawImage(
                    image = bitmap,
                    dstOffset = IntOffset(left, top),
                    dstSize = IntSize(right - left, bottom - top),
                    filterQuality = FilterQuality.None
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
        val bitmap = ImageBitmap(chunkSize, chunkSize)
        val side = chunkSize.toFloat()

        val viewport = Viewport(
            size = Size(side, side),
            cameraPosition = Offset(
                cx * side + side / 2f,
                cy * side + side / 2f
            ),
            cellSize = 1f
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
                x.floorDiv(chunkSize),
                y.floorDiv(chunkSize)
            )
        )
    }
}