package com.witerius.kit.engine.rendering.scenery

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.rendering.SpriteBatch
import com.witerius.kit.engine.rendering.freezeBitmap

/**
 * Pictures of trees, stones and other things that stand still. All of them share one image, so thousands are drawn in
 * one call. Smaller copies keep them from flickering when the camera is far.
 *
 * @param pixelsPerTile how large a tile is in the pictures
 */
class ScenerySheet(image: ImageBitmap, val pixelsPerTile: Float) {
    private val levels = generateSequence(image) { it.half() }.take(LEVELS).toList().onEach { it.freezeBitmap() }

    internal fun levelFor(cellSize: Float): Int {
        var level = 0
        while (level < LEVELS - 1 && pixelsPerTile / (1 shl level) >= cellSize * 1.5f) level++
        return level
    }

    internal fun image(level: Int) = levels[level]

    private fun ImageBitmap.half(): ImageBitmap {
        val small = ImageBitmap(width / 2, height / 2)
        CanvasDrawScope().draw(
            Density(1f), LayoutDirection.Ltr, Canvas(small), Size(small.width.toFloat(), small.height.toFloat())
        ) {
            drawImage(this@half, dstSize = IntSize(small.width, small.height), filterQuality = FilterQuality.Medium)
        }
        return small
    }

    private companion object {
        const val LEVELS = 4
    }
}

/**
 * One picture of a [sheet].
 *
 * @param source sides must be divisible by 8, so that the picture is found in the smaller copies too
 * @param foot the point of the picture that touches the ground, in pixels from its top left corner
 */
class ScenerySprite(val sheet: ScenerySheet, val source: IntRect, val foot: Offset)

/** A thing that stands still at [position]. */
class Scenery(val sprite: ScenerySprite, val position: WorldPosition, val mirrored: Boolean = false)

/** Draws [item] upright with its foot at its position. */
fun SpriteBatch.draw(scope: DrawScope, item: Scenery, viewport: Viewport) {
    val sprite = item.sprite
    val scale = viewport.cellSize / sprite.sheet.pixelsPerTile
    val place = viewport.worldToScreen(item.position)
    val source = sprite.source
    val left = place.x - (if (item.mirrored) source.width - sprite.foot.x else sprite.foot.x) * scale
    val top = place.y - sprite.foot.y * scale
    val width = source.width * scale
    val height = source.height * scale
    if (left > scope.size.width || top > scope.size.height || left + width < 0f || top + height < 0f) return
    val level = sprite.sheet.levelFor(viewport.cellSize)
    draw(
        scope, sprite.sheet.image(level),
        IntRect(source.left shr level, source.top shr level, source.right shr level, source.bottom shr level),
        Offset(left, top), Size(width, height), item.mirrored
    )
}
