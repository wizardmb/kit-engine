package com.witerius.kit.engine.mascot

import com.witerius.kit.engine.rendering.KitDrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.rendering.characters.CharacterArt
import kotlin.math.sin

// Local coordinates span a 100 × 100 square. All contours are resolution independent.
object KitArt : CharacterArt {
    private val blue = Color(0xFF193CDC)
    private val violet = Color(0xFF862BDF)
    private val pink = Color(0xFFEE54A4)
    private val amber = Color(0xFFFF9647)
    private val shell = Brush.linearGradient(
        listOf(blue, violet, pink, amber), Offset(30f, 66f), Offset(89f, 45f)
    )
    private val helmet = Brush.linearGradient(
        listOf(blue, Color(0xFFA347FA), pink, amber), Offset(26f, 47f), Offset(83f, 24f)
    )
    private val paw = Brush.verticalGradient(listOf(violet, Color(0xFF2221A9)), 82f, 96f)
    private val tail = Path().apply {
        moveTo(38f, 88f)
        cubicTo(12f, 82f, 8f, 61f, 18f, 47f)
    }
    private val body = Path().apply {
        moveTo(36f, 95f)
        cubicTo(23f, 94f, 32f, 44f, 53f, 43f)
        cubicTo(77f, 41f, 87f, 94f, 73f, 95f)
        close()
    }
    private val ear = Path().apply {
        moveTo(29f, 34f)
        quadraticTo(19f, -6f, 46f, 20f)
        close()
    }
    private val inner = Path().apply {
        moveTo(31f, 27f)
        quadraticTo(25f, 7f, 41f, 21f)
        close()
    }

    override fun draw(
        scope: KitDrawScope, center: Offset, sidePx: Float, direction: DirectionWay,
        frameIndex: Int, animation: CharacterAnimation, progress: Float
    ) {
        val stride = if (animation == CharacterAnimation.WALK) sin(progress * 6.2831855f) else 0f
        scope.translate(center.x - sidePx / 2, center.y - sidePx / 2) {
            scale(sidePx / 100f, pivot = Offset.Zero) {
                drawOval(Color(0x33201750), Offset(22f, 89f), Size(64f, 9f))
                translate(0f, -2f * kotlin.math.abs(stride)) {
                    rotate(6f * stride, Offset(38f, 88f)) {
                        drawPath(tail, helmet, style = Stroke(10f, cap = StrokeCap.Round))
                        drawCircle(amber, 5f, Offset(18f, 47f))
                    }
                    drawPath(body, shell)
                    drawOval(paw, Offset(30f, 83f - stride * 3), Size(21f, 13f))
                    drawOval(paw, Offset(59f, 83f + stride * 3), Size(20f, 13f))
                    rotate(-13f + 3f * stride, Offset(55f, 36f)) {
                        for (sign in listOf(1f, -1f)) {
                            scale(sign, 1f, Offset(55f, 36f)) {
                                drawPath(ear, helmet)
                                drawPath(inner, amber)
                            }
                        }
                        drawOval(helmet, Offset(24f, 14f), Size(62f, 46f))
                        drawOval(Color(0xFF0C0B29), Offset(28f, 21f), Size(55f, 36f))
                        drawOval(Color(0x443994FF), Offset(36f, 24f), Size(15f, 4f))
                        val gaze = when (direction) {
                            DirectionWay.LEFT -> Offset(-4f, 0f)
                            DirectionWay.RIGHT -> Offset(4f, 0f)
                            DirectionWay.TOP -> Offset(0f, -3f)
                            DirectionWay.DOWN -> Offset(0f, 1f)
                            DirectionWay.TOP_LEFT -> Offset(-3f, -2f)
                            DirectionWay.TOP_RIGHT -> Offset(3f, -2f)
                            DirectionWay.DOWN_LEFT -> Offset(-3f, 1f)
                            DirectionWay.DOWN_RIGHT -> Offset(3f, 1f)
                        }
                        for (x in listOf(44f, 65f)) {
                            val eye = Offset(x, 33f) + gaze
                            drawOval(Color(0xAA44DFFF), eye - Offset(1f, 1f), Size(8f, 13f))
                            drawOval(Color.White, eye, Size(6f, 11f))
                        }
                    }
                }
            }
        }
    }
}
