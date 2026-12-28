package com.witerius.kit.engine.rendering

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill

/** Drawing commands for character art. A scope is valid only during the draw call. */
interface KitDrawScope {
    fun drawCircle(color: Color, radius: Float, center: Offset, style: DrawStyle = Fill)
    fun drawRect(color: Color, topLeft: Offset, size: Size, style: DrawStyle = Fill)
    fun drawOval(color: Color, topLeft: Offset, size: Size, style: DrawStyle = Fill)
    fun drawOval(brush: Brush, topLeft: Offset, size: Size, style: DrawStyle = Fill)
    fun drawPath(path: Path, color: Color, style: DrawStyle = Fill)
    fun drawPath(path: Path, brush: Brush, style: DrawStyle = Fill)
    fun drawImage(image: ImageBitmap, topLeft: Offset)
    fun translate(left: Float, top: Float, block: KitDrawScope.() -> Unit)
    fun rotate(degrees: Float, pivot: Offset, block: KitDrawScope.() -> Unit)
    fun scale(scaleX: Float, scaleY: Float, pivot: Offset, block: KitDrawScope.() -> Unit)
    fun scale(scale: Float, pivot: Offset, block: KitDrawScope.() -> Unit) =
        scale(scale, scale, pivot, block)
}
