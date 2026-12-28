package com.witerius.kit.engine.rendering.characters

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.rendering.KitDrawScope
import com.witerius.kit.engine.rendering.SpriteBatch
import com.witerius.kit.engine.rendering.freezeBitmap
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * A sprite sheet of one animation: a row of square cells per view, a column per frame.
 * Leave at least one transparent pixel around the cells, otherwise neighbors show through when a sprite is enlarged.
 *
 * @param rows the view drawn in each row, top to bottom
 */
class AtlasClip(
    val image: ImageBitmap,
    val rows: List<DirectionWay>,
    val frameCount: Int,
    val framesPerSecond: Float
) {
    internal val cellSize: Int

    init {
        require(rows.isNotEmpty() && rows.toSet().size == rows.size) { "Rows must be non-empty and unique: $rows" }
        require(frameCount > 0 && framesPerSecond > 0f) { "Frame count and rate must be positive" }
        cellSize = image.width / frameCount
        require(cellSize > 0 && image.width == cellSize * frameCount && image.height == cellSize * rows.size) {
            "A ${image.width}x${image.height} image does not split into $frameCount x ${rows.size} square cells"
        }
    }
}

/**
 * Character art made of sprite sheets. Every animation, not only the idle frame, goes through [SpriteBatch].
 *
 * All clips are copied into one texture, so characters with different animations, frames, directions
 * and sizes stay in one batch as long as they share the art instance. The source images can be released.
 * The texture also holds reduced copies of every clip for small sprites, which takes half as much memory again.
 *
 * A view without its own row uses the mirrored row, so left views also cover the right ones.
 * If that is missing too, a diagonal uses its horizontal view, and anything else uses the first row.
 *
 * @param clips must contain IDLE, which also replaces missing animations
 */
class AtlasArt(clips: Map<CharacterAnimation, AtlasClip>) : CharacterArt {

    private class Sprite(val source: IntRect, val mirrored: Boolean)

    /** One scale of a clip. [sprites] holds the frames of every direction, indexed by its ordinal. */
    private class Level(val cellSize: Int, val sprites: List<List<Sprite>>)

    /** [levels] go from full size down, each half the previous one. */
    private class Clip(val frameCount: Int, val framesPerSecond: Float, val levels: List<Level>)

    private val texture: ImageBitmap
    private val clips: Map<CharacterAnimation, Clip>

    init {
        require(CharacterAnimation.IDLE in clips) { "The IDLE clip is required" }
        // Reduced copies stand in a column to the right of the clip: their total height is less than its own.
        texture = ImageBitmap(
            clips.values.maxOf { it.image.width + it.image.width / 2 },
            clips.values.sumOf { it.image.height }
        )
        val canvas = Canvas(texture)
        var top = 0
        this.clips = clips.mapValues { (_, clip) ->
            clip.copyTo(canvas, top).also { top += clip.image.height }
        }
        // An immutable bitmap is uploaded to the GPU once.
        texture.freezeBitmap()
    }

    /** Phase from 0 to 1 after [seconds] of [animation], for BaseGameField.animationProgressOf. */
    fun progressAt(animation: CharacterAnimation, seconds: Float): Float {
        val clip = clipOf(animation)
        return (seconds * clip.framesPerSecond / clip.frameCount).mod(1f)
    }

    override fun draw(
        scope: KitDrawScope,
        center: Offset,
        sidePx: Float,
        direction: DirectionWay,
        frameIndex: Int,
        animation: CharacterAnimation,
        progress: Float
    ) {
        val side = pixelSide(sidePx)
        val sprite = spriteOf(side, direction, frameIndex, animation, progress)
        scope.drawImageRegion(texture, sprite.source, pixelTopLeft(center, side), Size(side, side), sprite.mirrored)
    }

    internal fun draw(
        scope: DrawScope,
        batch: SpriteBatch,
        center: Offset,
        sidePx: Float,
        direction: DirectionWay,
        frameIndex: Int,
        animation: CharacterAnimation,
        progress: Float
    ) {
        val side = pixelSide(sidePx)
        val sprite = spriteOf(side, direction, frameIndex, animation, progress)
        batch.draw(scope, texture, sprite.source, pixelTopLeft(center, side), Size(side, side), sprite.mirrored)
    }

    private fun clipOf(animation: CharacterAnimation) =
        clips[animation] ?: clips.getValue(CharacterAnimation.IDLE)

    private fun spriteOf(
        side: Float, direction: DirectionWay, frameIndex: Int, animation: CharacterAnimation, progress: Float
    ): Sprite {
        val clip = clipOf(animation)
        val frame = (frameIndex + floor(progress * clip.frameCount).toInt()).mod(clip.frameCount)
        // The smallest copy that is not enlarged: linear filtering skips pixels when it shrinks more than twice.
        val level = clip.levels.lastOrNull { it.cellSize >= side } ?: clip.levels.first()
        return level.sprites[direction.ordinal][frame]
    }

    private fun AtlasClip.copyTo(canvas: Canvas, top: Int): Clip {
        val levels = mutableListOf<Level>()
        var copy = image
        var cell = cellSize
        var origin = IntOffset(0, top)
        while (true) {
            canvas.drawImage(copy, Offset(origin.x.toFloat(), origin.y.toFloat()), Paint())
            levels += Level(cell, locate(origin, cell))
            // Halving an even cell averages pixels of that cell only.
            if (cell % 2 != 0 || cell / 2 < MIN_CELL) break
            origin = if (levels.size == 1) IntOffset(image.width, top) else IntOffset(origin.x, origin.y + copy.height)
            copy = copy.halved()
            cell /= 2
        }
        return Clip(frameCount, framesPerSecond, levels)
    }

    private fun AtlasClip.locate(origin: IntOffset, cell: Int): List<List<Sprite>> =
        DirectionWay.entries.map { direction ->
            val view = listOf(direction, direction.mirrored, direction.side, direction.side.mirrored)
                .firstOrNull { it in rows }
            val row = if (view == null) 0 else rows.indexOf(view)
            val mirrored = view != null && view != direction && view != direction.side
            List(frameCount) { frame ->
                val topLeft = origin + IntOffset(frame * cell, row * cell)
                Sprite(IntRect(topLeft, IntSize(cell, cell)), mirrored)
            }
        }

    private companion object {
        const val MIN_CELL = 8
    }
}

private fun ImageBitmap.halved(): ImageBitmap {
    val half = ImageBitmap(width / 2, height / 2)
    Canvas(half).drawImageRect(
        image = this,
        dstSize = IntSize(half.width, half.height),
        paint = Paint().apply { filterQuality = FilterQuality.Low }
    )
    return half
}

/** The horizontal view of a diagonal. Other directions stay the same. */
private val DirectionWay.side: DirectionWay
    get() = when (this) {
        DirectionWay.TOP_LEFT, DirectionWay.DOWN_LEFT -> DirectionWay.LEFT
        DirectionWay.TOP_RIGHT, DirectionWay.DOWN_RIGHT -> DirectionWay.RIGHT
        else -> this
    }

// Whole pixels, like the cached idle frames.
private fun pixelSide(sidePx: Float) = sidePx.roundToInt().coerceAtLeast(1).toFloat()

private fun pixelTopLeft(center: Offset, side: Float) = Offset(
    (center.x - side / 2f).roundToInt().toFloat(),
    (center.y - side / 2f).roundToInt().toFloat()
)
