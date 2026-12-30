package com.witerius.kit.engine.rendering.skeleton

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.PathParser
import com.witerius.kit.engine.rendering.KitDrawScope

/**
 * A fixed piece of vector art: filled and outlined shapes, bottom to top. Paths are parsed once.
 * It never changes, so several threads may draw it at the same time.
 */
class VectorDrawing(build: Builder.() -> Unit) {

    internal class Shape(val path: Path, val fill: Brush?, val line: Brush?, val stroke: Stroke)

    private val shapes: List<Shape> = Builder().apply(build).shapes

    init {
        // Compose finishes a path when it is first drawn, and two threads must not do that at once.
        val canvas = Canvas(ImageBitmap(1, 1))
        val paint = Paint()
        for (shape in shapes) canvas.drawPath(shape.path, paint)
    }

    fun draw(scope: KitDrawScope) {
        for (shape in shapes) {
            shape.fill?.let { scope.drawPath(shape.path, it) }
            shape.line?.let { scope.drawPath(shape.path, it, shape.stroke) }
        }
    }

    class Builder internal constructor() {
        internal val shapes = mutableListOf<Shape>()

        /** A shape from SVG path [data]. Lines have round caps and joins. */
        fun path(data: String, fill: Brush? = null, line: Brush? = null, width: Float = 1f) =
            add(PathParser().parsePathString(data).toPath(), fill, line, width)

        fun oval(
            x: Float, y: Float, radiusX: Float, radiusY: Float,
            fill: Brush? = null, line: Brush? = null, width: Float = 1f
        ) = add(
            Path().apply { addOval(Rect(x - radiusX, y - radiusY, x + radiusX, y + radiusY)) }, fill, line, width
        )

        fun circle(x: Float, y: Float, radius: Float, fill: Brush? = null, line: Brush? = null, width: Float = 1f) =
            oval(x, y, radius, radius, fill, line, width)

        private fun add(path: Path, fill: Brush?, line: Brush?, width: Float) {
            shapes += Shape(path, fill, line, Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

fun KitDrawScope.draw(drawing: VectorDrawing) = drawing.draw(this)
