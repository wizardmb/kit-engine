package com.witerius.kit.engine.rendering

import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Point

internal actual fun DrawScope.drawSpriteMesh(image: ImageBitmap, xy: FloatArray, count: Int) {
    val w = image.width.toFloat()
    val h = image.height.toFloat()
    val a = Point(0f, 0f)
    val b = Point(w, 0f)
    val c = Point(w, h)
    val d = Point(0f, h)
    val uv = arrayOf(a, b, c, a, c, d)
    val coords = Array(count * 6) { uv[it % 6] }
    val vertices = Array(count * 6) { a }
    for (i in 0 until count) {
        val x = xy[2 * i]
        val y = xy[2 * i + 1]
        val j = 6 * i
        vertices[j] = Point(x, y)
        vertices[j + 1] = Point(x + w, y)
        vertices[j + 2] = Point(x + w, y + h)
        vertices[j + 3] = vertices[j]
        vertices[j + 4] = vertices[j + 2]
        vertices[j + 5] = Point(x, y + h)
    }
    val paint = Paint().apply {
        shader = ImageShader(image)
        isAntiAlias = false
    }
    drawContext.canvas.skiaCanvas.drawTriangles(
        positions = vertices,
        texCoords = coords,
        blendMode = BlendMode.SRC_OVER,
        paint = paint.skiaPaint
    )
}
