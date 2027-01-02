package com.witerius.kit.engine.hud

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.witerius.kit.engine.core.mapChunks
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.rendering.freezeBitmap

private const val MAX_PIXELS = 2048

/** Side of a part in tiles and in pixels. */
private const val PART = 128

/**
 * Paints a whole closed planet from above, with (0, 0) in the middle. Takes a while, so call it in the background.
 *
 * @param side length of the planet in tiles
 * @param drawGround called from several threads, each time for another part
 */
fun paintPlanet(side: Int, drawGround: DrawScope.(Viewport) -> Unit): ImageBitmap {
    val pixels = minOf(side, MAX_PIXELS)
    val scale = pixels / side.toFloat()
    // Parts are painted on several cores, each into a picture of its own.
    val count = (side + PART - 1) / PART
    val parts = mapChunks(count * count, 1) { from, until ->
        (from..<until).map { index ->
            val picture = ImageBitmap(PART, PART)
            val size = Size(PART.toFloat(), PART.toFloat())
            val center = Offset((index % count + .5f) * PART - side / 2f, (index / count + .5f) * PART - side / 2f)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(picture), size) { drawGround(Viewport(size, center, 1f)) }
            picture
        }
    }.flatten()
    return ImageBitmap(pixels, pixels).also { whole ->
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(whole), Size(pixels.toFloat(), pixels.toFloat())) {
            withTransform({ scale(scale, scale, Offset.Zero) }) {
                parts.forEachIndexed { i, part -> drawImage(part, Offset(i % count * PART.toFloat(), i / count * PART.toFloat())) }
            }
        }
        whole.freezeBitmap()
    }
}
