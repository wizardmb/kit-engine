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
import kotlin.math.roundToInt

/**
 * How to draw a character
 * */

private data class FrameKey(
    val art: CharacterArt,
    val direction: DirectionWay,
    val resolution: Int
)

// Shared by characters using the same immutable registry art. Render thread only.
private val idleFrames = mutableMapOf<FrameKey, ImageBitmap>()

fun clearCharacterBitmapCache() = idleFrames.clear()

fun DrawScope.drawCharacter(
    character: CharacterInt,
    art: CharacterArt,
    frameIndex: Int,
    animation: CharacterAnimation,
    progress: Float,
    viewport: Viewport,
    batch: SpriteBatch? = null
) {
    val position = viewport.worldToScreen(character.position)
    val sizePx = viewport.cellSize * character.scale
    if (sizePx <= 0f) return
    val direction = art.viewFor(character.directionWay)

    if (batch != null && art is AtlasArt) {
        art.draw(this, batch, position, sizePx, direction, frameIndex, animation, progress)
        return
    }

    if (art is AtlasArt || animation != CharacterAnimation.IDLE || frameIndex != 0 || progress != 0f) {
        batch?.flush(this)
        art.draw(this.asKitDrawScope(), position, sizePx, direction, frameIndex, animation, progress)
        return
    }

    val screen = this
    val resolution = sizePx.roundToInt().coerceAtLeast(1)
    val bitmap = idleFrames.getOrPut(FrameKey(art, direction, resolution)) {
        val image = ImageBitmap(resolution, resolution)
        val side = resolution.toFloat()
        CanvasDrawScope().draw(
            density = screen,
            layoutDirection = screen.layoutDirection,
            canvas = Canvas(image),
            size = Size(side, side)
        ) {
            art.draw(this.asKitDrawScope(), center, side, direction, 0, CharacterAnimation.IDLE, 0f)
        }
        image.freezeBitmap()
        image
    }

    val topLeft = Offset(
        (position.x - resolution / 2f).roundToInt().toFloat(),
        (position.y - resolution / 2f).roundToInt().toFloat()
    )
    if (batch != null) batch.draw(this, bitmap, topLeft)
    else drawImage(bitmap, topLeft)
}
