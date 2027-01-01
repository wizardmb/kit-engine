package com.witerius.kit.engine.rendering

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.unit.IntRect

/** Drawing commands for character art. A scope is valid only during the draw call. */
interface KitDrawScope {
    /** [com.witerius.kit.engine.math.Projection.squash] of the ground the character walks on. Steps must follow it. */
    val groundSquash: Float get() = 1f

    fun drawCircle(color: Color, radius: Float, center: Offset, style: DrawStyle = Fill)
    fun drawRect(color: Color, topLeft: Offset, size: Size, style: DrawStyle = Fill)
    fun drawOval(color: Color, topLeft: Offset, size: Size, style: DrawStyle = Fill)
    fun drawOval(brush: Brush, topLeft: Offset, size: Size, style: DrawStyle = Fill)
    fun drawPath(path: Path, color: Color, style: DrawStyle = Fill)
    fun drawPath(path: Path, brush: Brush, style: DrawStyle = Fill)
    fun drawImage(image: ImageBitmap, topLeft: Offset)

    /** Draws the [source] region scaled to [size]; [mirrored] flips it horizontally around its own center. */
    fun drawImageRegion(
        image: ImageBitmap, source: IntRect, topLeft: Offset, size: Size, mirrored: Boolean = false
    )

    fun translate(left: Float, top: Float, block: KitDrawScope.() -> Unit)
    fun rotate(degrees: Float, pivot: Offset, block: KitDrawScope.() -> Unit)
    fun scale(scaleX: Float, scaleY: Float, pivot: Offset, block: KitDrawScope.() -> Unit)
    fun scale(scale: Float, pivot: Offset, block: KitDrawScope.() -> Unit) =
        scale(scale, scale, pivot, block)

    /** Draws [block] as one semi-transparent picture. Everything it draws must stay within [bounds]. */
    fun fade(alpha: Float, bounds: Rect, block: KitDrawScope.() -> Unit)
}
