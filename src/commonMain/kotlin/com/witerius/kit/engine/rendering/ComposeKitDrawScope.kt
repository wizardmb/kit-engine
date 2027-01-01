package com.witerius.kit.engine.rendering

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.IntRect

fun DrawScope.asKitDrawScope(groundSquash: Float = 1f): KitDrawScope = ComposeKitDrawScope(this, groundSquash)

private class ComposeKitDrawScope(private val target: DrawScope, override val groundSquash: Float) : KitDrawScope {
    override fun drawCircle(color: Color, radius: Float, center: Offset, style: DrawStyle) =
        target.drawCircle(color, radius, center, style = style)

    override fun drawRect(color: Color, topLeft: Offset, size: Size, style: DrawStyle) =
        target.drawRect(color, topLeft, size, style = style)

    override fun drawOval(color: Color, topLeft: Offset, size: Size, style: DrawStyle) =
        target.drawOval(color, topLeft, size, style = style)

    override fun drawOval(brush: Brush, topLeft: Offset, size: Size, style: DrawStyle) =
        target.drawOval(brush, topLeft, size, style = style)

    override fun drawPath(path: Path, color: Color, style: DrawStyle) =
        target.drawPath(path, color, style = style)

    override fun drawPath(path: Path, brush: Brush, style: DrawStyle) =
        target.drawPath(path, brush, style = style)

    override fun drawImage(image: ImageBitmap, topLeft: Offset) =
        target.drawImage(image, topLeft)

    override fun drawImageRegion(
        image: ImageBitmap, source: IntRect, topLeft: Offset, size: Size, mirrored: Boolean
    ) = target.drawImageRegion(image, source, topLeft, size, mirrored)

    override fun translate(left: Float, top: Float, block: KitDrawScope.() -> Unit) =
        target.translate(left, top) { block(this@ComposeKitDrawScope) }

    override fun rotate(degrees: Float, pivot: Offset, block: KitDrawScope.() -> Unit) =
        target.rotate(degrees, pivot) { block(this@ComposeKitDrawScope) }

    override fun scale(scaleX: Float, scaleY: Float, pivot: Offset, block: KitDrawScope.() -> Unit) =
        target.scale(scaleX, scaleY, pivot) { block(this@ComposeKitDrawScope) }

    override fun fade(alpha: Float, bounds: Rect, block: KitDrawScope.() -> Unit) {
        val canvas = target.drawContext.canvas
        canvas.saveLayer(bounds, Paint().apply { this.alpha = alpha.coerceIn(0f, 1f) })
        block(this)
        canvas.restore()
    }
}
