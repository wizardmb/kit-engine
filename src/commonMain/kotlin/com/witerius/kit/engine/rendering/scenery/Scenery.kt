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
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.witerius.kit.engine.math.Projection
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.narrative.trimmed
import com.witerius.kit.engine.rendering.SpriteBatch
import com.witerius.kit.engine.rendering.freezeBitmap
import kotlin.math.ceil
import kotlin.math.floor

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
 *
 * @param subject what the picture shows, for the game itself. Lets it tell what the player has pointed at, see BaseGameField.actionsFor
 */
class Scenery(val sprite: ScenerySprite, var position: WorldPosition, val mirrored: Boolean = false, val subject: Any? = null) {
    internal var opacity = 1f
}

/**
 * A picture of an item from the catalog for the map, see [com.witerius.kit.engine.items.MapItems]. Make it once and keep it.
 * Empty margins do not count.
 *
 * @param size of the longer side in tiles
 */
fun itemSprite(picture: ImageBitmap, size: Float = .6f): ScenerySprite {
    val whole = picture.trimmed()
    val scale = ITEM_SIDE.toFloat() / maxOf(whole.width, whole.height)
    val fitted = IntSize((whole.width * scale).toInt().coerceAtLeast(1), (whole.height * scale).toInt().coerceAtLeast(1))
    val image = ImageBitmap(ITEM_SIDE, ITEM_SIDE)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(ITEM_SIDE.toFloat(), ITEM_SIDE.toFloat())) {
        val corner = IntOffset((ITEM_SIDE - fitted.width) / 2, ITEM_SIDE - fitted.height)
        drawImage(whole, dstOffset = corner, dstSize = fitted, filterQuality = FilterQuality.High)
    }
    // It lies on the ground, so its lower part is nearer than the place itself.
    val foot = Offset(ITEM_SIDE / 2f, ITEM_SIDE - fitted.height * .15f)
    return ScenerySprite(ScenerySheet(image, ITEM_SIDE / size), IntRect(0, 0, ITEM_SIDE, ITEM_SIDE), foot)
}

private const val ITEM_SIDE = 128

/** Both lists must be sorted from far to near, and so is the result, as BaseGameField.sceneryIn needs it. */
fun List<Scenery>.mergedByDepth(others: List<Scenery>, projection: Projection): List<Scenery> = when {
    others.isEmpty() -> this
    isEmpty() -> others
    else -> (this + others).sortedBy { projection.depthOf(it.position.x, it.position.y) }
}

/** The whole picture on the screen in pixels, along with its empty margins. */
fun Scenery.boundsIn(viewport: Viewport): Rect = sprite.boundsOnScreen(this, viewport)

/** Whether the picture itself, not its empty margins, is within about [reach] pixels of [point] on the screen. */
internal fun Scenery.isAt(point: Offset, viewport: Viewport, reach: Float): Boolean {
    val bounds = boundsIn(viewport)
    if (!bounds.inflate(reach).contains(point)) return false
    val source = sprite.source
    val scale = source.width / bounds.width
    val x = (point.x - bounds.left) * scale
    val y = (point.y - bounds.top) * scale
    val column = if (mirrored) source.width - x else x
    val left = floor(column - reach * scale).toInt().coerceIn(0, source.width - 1)
    val top = floor(y - reach * scale).toInt().coerceIn(0, source.height - 1)
    val right = ceil(column + reach * scale).toInt().coerceIn(left + 1, source.width)
    val bottom = ceil(y + reach * scale).toInt().coerceIn(top + 1, source.height)
    val pixels = sprite.sheet.image(0).toPixelMap(source.left + left, source.top + top, right - left, bottom - top)
    return (0 until pixels.height).any { j -> (0 until pixels.width).any { i -> pixels[i, j].alpha > .5f } }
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
