package com.witerius.kit.engine.fog

import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntSize
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.rendering.writeBlack
import kotlin.math.roundToInt

/**
 * Draws a [FogOfWar] over the ground and everything on it. Every canvas needs a painter of its own, for example
 * the field, the minimap and the map of the world: the painter keeps the last picture until something changes.
 */
class FogPainter {
    private data class Area(val left: Int, val top: Int, val width: Int, val height: Int, val step: Int)

    private var fog: FogOfWar? = null
    private var revision = 0
    private var area: Area? = null
    private var image: ImageBitmap? = null
    private var darkness = FloatArray(0)
    private var pixels = ByteArray(0)

    fun draw(scope: DrawScope, fog: FogOfWar, viewport: Viewport) = with(scope) {
        val area = areaOf(viewport)
        if (this@FogPainter.fog !== fog || revision != fog.revision || this@FogPainter.area != area) paint(fog, area)
        val corner = WorldPosition(area.left.toFloat(), area.top.toFloat())
        withTransform({ transform(viewport.groundMatrix(corner, area.step.toFloat())) }) {
            drawImage(image!!, dstSize = IntSize(area.width, area.height), filterQuality = FilterQuality.Low)
        }
    }

    /** One pixel is one tile, or more tiles if there are very many of them. The smoothing of the image does the rest. */
    private fun areaOf(viewport: Viewport): Area {
        var step = 1
        while (maxOf(viewport.endX - viewport.startX, viewport.endY - viewport.startY) > MAX_SIDE * step) step *= 2
        // A spare pixel on every side hides the edges of the image.
        val left = viewport.startX.floorDiv(step) - 1
        val top = viewport.startY.floorDiv(step) - 1
        // Rounded up, because otherwise the size would change all the time while the camera moves.
        fun side(from: Int, until: Int) = ((until - 1).floorDiv(step) + 2 - from + ROUNDING - 1) / ROUNDING * ROUNDING
        return Area(left * step, top * step, side(left, viewport.endX), side(top, viewport.endY), step)
    }

    private fun paint(fog: FogOfWar, area: Area) {
        val count = area.width * area.height
        val old = image
        val image = if (old != null && old.width == area.width && old.height == area.height) old else {
            darkness = FloatArray(count)
            pixels = ByteArray(count)
            ImageBitmap(area.width, area.height)
        }
        fog.darkness(darkness, area.left, area.top, area.width, area.height, area.step)
        for (i in 0..<count) pixels[i] = (darkness[i] * 255).roundToInt().toByte()
        image.writeBlack(pixels)
        this.image = image
        this.fog = fog
        this.area = area
        revision = fog.revision
    }

    private companion object {
        const val MAX_SIDE = 512
        const val ROUNDING = 16
    }
}
