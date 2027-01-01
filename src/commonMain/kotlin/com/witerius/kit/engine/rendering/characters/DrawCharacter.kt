package com.witerius.kit.engine.rendering.characters

import com.witerius.kit.engine.rendering.asKitDrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.rendering.freezeBitmap
import com.witerius.kit.engine.rendering.SpriteBatch
import com.witerius.kit.engine.rendering.SpriteCache
import kotlin.math.roundToInt

/**
 * How to draw a character
 * */

private data class FrameKey(
    val art: CharacterArt,
    val direction: DirectionWay,
    val resolution: Int
)

fun clearCharacterBitmapCache() = SpriteCache.shared.clear()

/**
 * [AtlasArt] is drawn from its own cache. The idle frame of any other art is kept in [cache] at the exact screen size.
 * Other frames of such art, and idle frames beyond the cache limit, are drawn directly and end the current batch.
 *
 * @param groundOffset how far above its position the middle of the picture is, as a share of the character scale
 * @param simplified draw a soft still picture, for characters too small to make out their steps. Only for [AtlasArt],
 * other art ignores it: draw such characters idle
 * @param weight below 1 the character is between its idle pose and [animation], see [CharacterArt.drawTransition]
 */
fun DrawScope.drawCharacter(
    character: CharacterInt,
    art: CharacterArt,
    frameIndex: Int,
    animation: CharacterAnimation,
    progress: Float,
    viewport: Viewport,
    batch: SpriteBatch? = null,
    cache: SpriteCache = SpriteCache.shared,
    weight: Float = 1f,
    groundOffset: Float = 0f,
    simplified: Boolean = false
) {
    val sizePx = viewport.cellSize * character.scale
    val position = viewport.worldToScreen(character.position) - Offset(0f, groundOffset * sizePx)
    if (sizePx <= 0f) return
    val direction = art.viewFor(viewport.projection.viewOf(character.directionWay))
    val squash = viewport.projection.squash

    if (batch != null && art is AtlasArt) {
        if (simplified) art.drawSimplified(this, batch, position, sizePx, direction)
        else art.draw(this, batch, position, sizePx, direction, frameIndex, animation, progress)
        return
    }

    if (weight < 1f && art !is AtlasArt) {
        batch?.flush(this)
        art.drawTransition(this.asKitDrawScope(squash), position, sizePx, direction, animation, progress, weight)
        return
    }

    if (art is AtlasArt || animation != CharacterAnimation.IDLE || frameIndex != 0 || progress != 0f) {
        batch?.flush(this)
        art.draw(this.asKitDrawScope(squash), position, sizePx, direction, frameIndex, animation, progress)
        return
    }

    val screen = this
    val resolution = sizePx.roundToInt().coerceAtLeast(1)
    val bitmap = cache.frameFor(FrameKey(art, direction, resolution), resolution, resolution) {
        val image = ImageBitmap(resolution, resolution)
        val side = resolution.toFloat()
        CanvasDrawScope().draw(
            density = screen,
            layoutDirection = screen.layoutDirection,
            canvas = Canvas(image),
            size = Size(side, side)
        ) {
            art.draw(this.asKitDrawScope(squash), center, side, direction, 0, CharacterAnimation.IDLE, 0f)
        }
        image.freezeBitmap()
        image
    }
    if (bitmap == null) {
        batch?.flush(this)
        art.draw(this.asKitDrawScope(squash), position, sizePx, direction, frameIndex, animation, progress)
        return
    }

    val topLeft = Offset(
        (position.x - resolution / 2f).roundToInt().toFloat(),
        (position.y - resolution / 2f).roundToInt().toFloat()
    )
    if (batch != null) batch.draw(this, bitmap, topLeft)
    else drawImage(bitmap, topLeft)
}
