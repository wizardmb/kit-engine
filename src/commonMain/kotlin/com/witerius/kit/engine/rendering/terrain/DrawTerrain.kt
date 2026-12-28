package com.witerius.kit.engine.rendering.terrain

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.witerius.kit.engine.math.Viewport
import kotlin.math.roundToInt

/**
* How to iterate over visible tiles
* */
inline fun DrawScope.drawTerrain(
    viewport: Viewport,
    drawCell: DrawScope.(
        x: Int,
        y: Int,
        topLeft: Offset,
        size: Size
    ) -> Unit
) {
    val cellSize = viewport.cellSize
    val origin = viewport.origin

    for (y in viewport.startY until viewport.endY) {

        val top = (origin.y + y * cellSize).roundToInt()
        val bottom = (origin.y + (y + 1) * cellSize).roundToInt()

        for (x in viewport.startX until viewport.endX) {

            val left = (origin.x + x * cellSize).roundToInt()
            val right = (origin.x + (x + 1) * cellSize).roundToInt()

            drawCell(
                x,
                y,
                Offset(left.toFloat(), top.toFloat()),
                Size(
                    (right - left).toFloat(),
                    (bottom - top).toFloat()
                )
            )
        }
    }
}