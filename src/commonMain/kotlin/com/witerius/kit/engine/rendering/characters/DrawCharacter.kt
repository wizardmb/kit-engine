package com.witerius.kit.engine.rendering.characters

import com.witerius.kit.engine.rendering.asKitDrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.rendering.freezeBitmap
import kotlin.math.roundToInt

/**
 * Как нарисовать персонажа
 * */
// Switch to false to compare with direct vector drawing.
private const val USE_BITMAP_CACHE = true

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
    viewport: Viewport
) {
    val position = viewport.worldToScreen(character.position)
    val sizePx = viewport.cellSize * character.scale
    if (sizePx <= 0f) return
    val direction = character.directionWay

    if (!USE_BITMAP_CACHE || animation != CharacterAnimation.IDLE || frameIndex != 0 || progress != 0f) {
        art.draw(this.asKitDrawScope(), position, sizePx, direction, frameIndex, animation, progress)
        return
    }

    val screen = this
//    val resolution = getResolution(sizePx)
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

    val px = sizePx.roundToInt().coerceAtLeast(1)
    /*drawImage(
        image = bitmap,
        dstOffset = IntOffset(
            x = (position.x - px / 2f).roundToInt(),
            y = (position.y - px / 2f).roundToInt()
        ),
        dstSize = IntSize(px, px),
        filterQuality = FilterQuality.Low
    )*/
    drawImage(
        image = bitmap,
        topLeft = Offset(
            x = (position.x - resolution / 2f).roundToInt().toFloat(),
            y = (position.y - resolution / 2f).roundToInt().toFloat()
        )
    )
}

private fun getResolution(size: Float): Int {
    return when {
        size <= 32f -> 32
        size <= 64f -> 64
        size <= 128f -> 128
        size <= 256f -> 256
        else -> 512
    }
}
