package com.witerius.kit.engine.mascot

import com.witerius.kit.engine.rendering.KitDrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.rendering.skeleton.QuadrupedArt
import com.witerius.kit.engine.rendering.skeleton.QuadrupedMotion
import com.witerius.kit.engine.rendering.skeleton.QuadrupedPose
import com.witerius.kit.engine.rendering.skeleton.QuadrupedSkeleton
import com.witerius.kit.engine.rendering.skeleton.QuadrupedSkeleton.Joint
import com.witerius.kit.engine.rendering.skeleton.QuadrupedSkeleton.Leg
import kotlin.math.abs
import kotlin.math.sin

/**
 * KiT sits and walks on four paws. After walking away from the viewer it stays with its back to us,
 * in all other directions it sits facing us. Every part has a place in the sitting picture and another one
 * on the skeleton, and moves between them with [QuadrupedPose.walk].
 *
 * Local coordinates span a 100 × 100 square. All contours are resolution independent.
 */
object KitArt : QuadrupedArt(
    QuadrupedSkeleton(
        side = 100f,
        center = Offset(50f, 80f),
        chest = Joint(15f, 25f), pelvis = Joint(-15f, 25f),
        head = Joint(20f, 43f), tail = Joint(-20f, 29f),
        frontLeg = Leg(Joint(15f, 20f, 9f), Joint(14f, 11f, 9.5f), Joint(15f, 1f, 9.5f)),
        hindLeg = Leg(Joint(-15f, 20f, 9f), Joint(-17f, 11f, 9.5f), Joint(-15f, 1f, 9.5f))
    ),
    QuadrupedMotion(stride = 20f, contact = .27f, stepHeight = 8f, bounce = 4f)
) {
    private val blue = Color(0xFF193CDC)
    private val violet = Color(0xFF862BDF)
    private val pink = Color(0xFFEE54A4)
    private val amber = Color(0xFFFF9647)
    private val indigo = Color(0xFF2221A9)
    private val helmetColors = listOf(blue, Color(0xFFA347FA), pink, amber)
    private val shell = Brush.linearGradient(
        listOf(blue, violet, pink, amber), Offset(30f, 66f), Offset(89f, 45f)
    )
    private val helmet = Brush.linearGradient(helmetColors, Offset(26f, 47f), Offset(83f, 24f))
    private val farLeg = SolidColor(indigo)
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

    // The sitting picture. The body goes from the left corner over the top to the right one.
    private val sittingBody = listOf(
        Offset(36f, 95f), Offset(23f, 94f), Offset(32f, 44f), Offset(53f, 43f),
        Offset(77f, 41f), Offset(87f, 94f), Offset(73f, 95f)
    )
    private val sittingTail = listOf(Offset(38f, 88f), Offset(12f, 82f), Offset(8f, 61f), Offset(18f, 47f))
    private val sittingTailBehind = listOf(Offset(54f, 86f), Offset(26f, 92f), Offset(6f, 68f), Offset(17f, 50f))
    private val leftPaw = Rect(Offset(30f, 83f), Size(21f, 13f))
    private val rightPaw = Rect(Offset(59f, 83f), Size(20f, 13f))
    private val leftPawBehind = Rect(Offset(27f, 86f), Size(17f, 10f))
    private val rightPawBehind = Rect(Offset(65f, 86f), Size(17f, 10f))
    private val neck = Offset(55f, 36f)

    override fun KitDrawScope.drawGround(pose: QuadrupedPose) {
        val width = 42f + 20f * abs(pose.turn)
        val standing = Rect(Offset(skeleton.center.x - width / 2f, 77f), Size(width, 11f))
        val shadow = lerp(Rect(Offset(22f, 89f), Size(64f, 9f)), standing, pose.walk)
        drawOval(Color(0x33201750), shadow.topLeft, shadow.size)
    }

    override fun KitDrawScope.drawTail(pose: QuadrupedPose) {
        // Away from where KiT looks. From the front it is seen beside the head.
        val side = if (pose.turn > 0f) 1f else -1f
        val reach = side * (1.45f - .45f * abs(pose.turn))
        val sway = 3f * sin(pose.phase)
        // From behind the head is above the tail, so the tail is lower there.
        val height = if (pose.isBack) .7f else 1f
        val raised = listOf(
            pose.tail, pose.tail + Offset(15f * reach, 5f),
            pose.tail + Offset(24f * reach, -8f * height), pose.tail + Offset(17f * reach + sway, -24f * height)
        )
        val sitting = if (pose.isBack) {
            sittingTailBehind.map { Offset(54f + (54f - it.x) * side, it.y) }
        } else sittingTail
        val points = sitting.mapIndexed { i, point -> lerp(point, raised[i], pose.walk) }
        val tail = Path().apply {
            moveTo(points[0])
            cubicTo(points[1], points[2], points[3])
        }
        // The tail is blue on either side, although the rest of the right side is amber.
        val mirrored = if (side < 0f) 0f else if (pose.isBack) 1f else pose.walk
        val brush = Brush.linearGradient(
            helmetColors, lerp(Offset(26f, 47f), Offset(74f, 47f), mirrored), lerp(Offset(83f, 24f), Offset(17f, 24f), mirrored)
        )
        drawPath(tail, brush, style = Stroke(10f, cap = StrokeCap.Round))
        drawCircle(amber, 5f, points[3])
    }

    override fun KitDrawScope.drawBody(pose: QuadrupedPose) {
        val left = minOf(pose.chest.x, pose.pelvis.x) - 15f
        val right = maxOf(pose.chest.x, pose.pelvis.x) + 15f
        val top = minOf(pose.chest.y, pose.pelvis.y) - 13f
        val bottom = maxOf(pose.chest.y, pose.pelvis.y) + 12f
        val middle = (left + right) / 2f
        val half = (right - left) / 2f
        val standing = listOf(
            Offset(middle - half * .5f, bottom), Offset(middle - half * 1.25f, bottom),
            Offset(middle - half * 1.1f, top), Offset(middle, top),
            Offset(middle + half * 1.1f, top), Offset(middle + half * 1.25f, bottom),
            Offset(middle + half * .5f, bottom)
        )
        val points = sittingBody.mapIndexed { i, point -> lerp(point, standing[i], pose.walk) }
        val body = Path().apply {
            moveTo(points[0])
            cubicTo(points[1], points[2], points[3])
            cubicTo(points[4], points[5], points[6])
            close()
        }
        drawPath(body, shell)
    }

    override fun KitDrawScope.drawLeg(pose: QuadrupedPose, leg: QuadrupedPose.Leg) {
        val walk = pose.walk
        // The two paws of the sitting picture become the legs nearest to the viewer, the other two hide in the body.
        val onLeft = if (abs(pose.turn) == 1f) leg.isFront == pose.turn > 0f else leg.isLeft == pose.isBack
        val resting = when {
            leg.isNear && pose.isBack -> if (onLeft) leftPawBehind else rightPawBehind
            leg.isNear -> if (onLeft) leftPaw else rightPaw
            walk == 0f -> return
            else -> Rect(Offset(if (onLeft) 46f else 62f, 84f), 6f)
        }
        val sole = Rect(leg.paw + pose.travel * 1.5f - Offset(7.5f, 5f), Size(15f, 10f))
        val shape = lerp(resting, sole, walk)
        val brush = if (leg.isNear) {
            Brush.verticalGradient(listOf(violet, indigo), 82f - 24f * walk, 96f - 10f * walk)
        } else farLeg
        if (walk > 0f) {
            val limb = Path().apply {
                moveTo(lerp(resting.center, leg.top, walk))
                val knee = lerp(resting.center, leg.knee, walk)
                val foot = lerp(resting.center, leg.paw, walk)
                quadraticTo(knee.x, knee.y, foot.x, foot.y)
            }
            drawPath(limb, brush, Stroke(10f, cap = StrokeCap.Round))
        }
        rotate(leg.pawRotation, shape.center) {
            drawOval(brush, shape.topLeft, shape.size)
        }
    }

    override fun KitDrawScope.drawHead(pose: QuadrupedPose) {
        val walk = pose.walk
        // From rest the face turns together with the body. From behind the head is already turned.
        val back = pose.isBack
        val turn = pose.turn * walk
        val place = (pose.head - Offset(55f, 37f)) * walk
        translate(place.x, place.y) {
            rotate(-13f * (1f - walk) + 2f * sin(pose.phase * 2f) * walk, neck) {
                scale(1f - .14f * walk, neck) {
                    for (sign in listOf(1f, -1f)) {
                        translate((5f * turn + 6f * sign * abs(turn)), 0f) {
                            scale(sign, 1f, neck) {
                                drawPath(ear, helmet)
                                // The back of an ear is darker, otherwise it merges with the head.
                                if (back) drawPath(ear, Color(0x552221A9)) else drawPath(inner, amber)
                            }
                        }
                    }
                    drawOval(helmet, Offset(24f, 14f), Size(62f, 46f))
                    if (!back) drawFace(pose, turn)
                }
            }
        }
    }

    private fun KitDrawScope.drawFace(pose: QuadrupedPose, turn: Float) {
        translate(-14f * turn, 0f) {
            scale(1f - .42f * abs(turn), 1f, Offset(55.5f, 39f)) {
                drawOval(Color(0xFF0C0B29), Offset(28f, 21f), Size(55f, 36f))
                drawOval(Color(0x443994FF), Offset(36f, 24f), Size(15f, 4f))
                val gaze = gazeOf(pose.view) * (1f - pose.walk)
                for (x in listOf(44f, 65f)) {
                    val eye = Offset(x, 33f) + gaze
                    drawOval(Color(0xAA44DFFF), eye - Offset(1f, 1f), Size(8f, 13f))
                    drawOval(Color.White, eye, Size(6f, 11f))
                }
            }
        }
    }

    private fun gazeOf(direction: DirectionWay) = when (direction) {
        DirectionWay.LEFT -> Offset(-4f, 0f)
        DirectionWay.RIGHT -> Offset(4f, 0f)
        DirectionWay.DOWN -> Offset(0f, 1f)
        DirectionWay.DOWN_LEFT -> Offset(-3f, 1f)
        DirectionWay.DOWN_RIGHT -> Offset(3f, 1f)
        else -> Offset.Zero
    }

    private fun Path.moveTo(point: Offset) = moveTo(point.x, point.y)

    private fun Path.cubicTo(a: Offset, b: Offset, c: Offset) = cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
}
