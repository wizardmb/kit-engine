package com.witerius.kit.engine.rendering

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Fills the shape of [picture] widened by [width] pixels with one [color]. The picture itself is then drawn over it,
 * and only the edge stays visible. Soft shadows on the ground do not count as a part of the shape.
 *
 * @param bounds of the picture on the screen
 * @param picture is called several times, each time with a small shift
 */
internal fun DrawScope.drawOutline(bounds: Rect, color: Color, width: Float, picture: DrawScope.() -> Unit) {
    val canvas = drawContext.canvas
    val paint = Paint().apply { colorFilter = ColorFilter.colorMatrix(solid(color)) }
    canvas.saveLayer(bounds.inflate(width + 1f), paint)
    for (i in 0 until TURNS) {
        val angle = 2 * PI.toFloat() * i / TURNS
        translate(cos(angle) * width, sin(angle) * width) { picture() }
    }
    canvas.restore()
}

/** Paints everything that is almost opaque with [color]. */
private fun solid(color: Color) = ColorMatrix(
    floatArrayOf(
        0f, 0f, 0f, 0f, color.red * 255f,
        0f, 0f, 0f, 0f, color.green * 255f,
        0f, 0f, 0f, 0f, color.blue * 255f,
        0f, 0f, 0f, CONTRAST, -CONTRAST * 200f
    )
)

private const val TURNS = 12
private const val CONTRAST = 6f
