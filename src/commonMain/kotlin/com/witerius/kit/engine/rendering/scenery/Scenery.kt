package com.witerius.kit.engine.rendering.scenery

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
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

/**
 * A thing that stands still at [position]. If something moves it after all, change the position between frames
 * and sort the list again.
 */
class Scenery(val sprite: ScenerySprite, var position: WorldPosition, val mirrored: Boolean = false) {
    internal var opacity = 1f
}

internal fun ScenerySprite.boundsOnScreen(item: Scenery, viewport: Viewport): Rect {
    val scale = viewport.cellSize / sheet.pixelsPerTile
    val place = viewport.worldToScreen(item.position)
    val left = place.x - (if (item.mirrored) source.width - foot.x else foot.x) * scale
    return Rect(Offset(left, place.y - foot.y * scale), Size(source.width * scale, source.height * scale))
}

/** Draws [item] upright with its foot at its position. Anything but an [opacity] of 1 takes a draw call of its own. */
fun SpriteBatch.draw(scope: DrawScope, item: Scenery, viewport: Viewport, opacity: Float = 1f) {
    val sprite = item.sprite
    val source = sprite.source
    val bounds = sprite.boundsOnScreen(item, viewport)
    if (!bounds.overlaps(Rect(Offset.Zero, scope.size))) return
    val level = sprite.sheet.levelFor(viewport.cellSize)
    if (opacity < 1f) {
        flush(scope)
        scope.drawContext.canvas.saveLayer(bounds, Paint().apply { alpha = opacity })
    }
    draw(
        scope, sprite.sheet.image(level),
        IntRect(source.left shr level, source.top shr level, source.right shr level, source.bottom shr level),
        bounds.topLeft, bounds.size, item.mirrored
    )
    if (opacity < 1f) {
        flush(scope)
        scope.drawContext.canvas.restore()
    }
}
