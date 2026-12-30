package com.witerius.kit.sample

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import com.witerius.kit.engine.rendering.KitDrawScope
import com.witerius.kit.engine.rendering.skeleton.*
import kotlin.math.sin

/**
 * KiT with a two-legged body, an example of skeletal animation. The colors and the face are those of KitArt.
 * This class only draws the parts in the front view at rest and attaches them to the joints.
 * [HumanoidArt] does the rest: walking, breathing, eight directions and the order of the parts.
 *
 * The stride suits the demo: a cat of [SCALE] running at 4 tiles per second, [FRAMES] frames per cycle at [WALK_FPS].
 * The feet then do not slide when it runs sideways. Tune the stride again after changing any of these.
 */
internal class HumanoidKitArt : HumanoidArt(
    HumanoidSkeleton(
        shoulder = SHOULDER, elbow = ELBOW, hand = HAND,
        hip = HIP, knee = KNEE, ankle = ANKLE,
        pelvis = PELVIS, head = NECK, headForward = 12f
    ),
    HumanoidMotion(stride = 2f, stepHeight = 1.3f, armSwing = 1.1f, bounce = 1.3f, breath = 1.3f)
) {
    companion object {
        const val SCALE = 2.4f
        const val FRAMES = 12
        const val WALK_FPS = 38.5f
    }

    override fun KitDrawScope.drawGround(pose: HumanoidPose) {
        draw(shadow)
        // From behind the tail is in front of the body, see drawTorso.
        if (!pose.isBack) drawTail(pose)
    }

    override fun KitDrawScope.drawLeg(pose: HumanoidPose, side: HumanoidPose.Side) {
        stretched(HIP, KNEE, side.hip, side.knee) { draw(if (side.mirrored) rightThigh else leftThigh) }
        stretched(KNEE, ANKLE, side.knee, side.ankle) { draw(if (side.mirrored) rightShin else leftShin) }
        pinned(ANKLE, side.ankle, side.footRotation, scaleX = side.footFlip) { draw(foot) }
    }

    override fun KitDrawScope.drawArm(pose: HumanoidPose, side: HumanoidPose.Side) {
        stretched(SHOULDER, ELBOW, side.shoulder, side.elbow) { draw(if (side.mirrored) rightUpperArm else leftUpperArm) }
        stretched(ELBOW, HAND, side.elbow, side.hand) { draw(if (side.mirrored) rightForearm else leftForearm) }
        pinned(HAND, side.hand, side.handRotation, scaleX = side.handFlip) { draw(hand) }
    }

    override fun KitDrawScope.drawTorso(pose: HumanoidPose) {
        pinned(PELVIS, pose.pelvis, scaleX = 1f - .2f * pose.turn) { draw(torso) }
        if (pose.isBack) drawTail(pose)
    }

    override fun KitDrawScope.drawHead(pose: HumanoidPose) = pinned(NECK, pose.head, pose.headRotation) {
        // In profile both ears are near the middle of the head, one behind the other.
        for (side in listOf(1f, -1f)) {
            val x = CENTER - side * 66f * (1f - .4f * pose.turn) + 16f * pose.turn
            pinned(EAR, Offset(x, EAR.y), scaleX = side * (1f - .15f * pose.turn)) {
                draw(ear)
                draw(if (pose.isBack) earBack else innerEar)
            }
        }
        draw(helmet)
        if (!pose.isBack) {
            pinned(FACE, FACE - Offset(56f * pose.turn, 0f), scaleX = 1f - .42f * pose.turn) {
                draw(visor)
                draw(eyes)
            }
        }
    }

    /** The tail grows from the back, so it points away from where the cat looks. */
    private fun KitDrawScope.drawTail(pose: HumanoidPose) = pinned(
        from = TAIL,
        to = pose.pelvis + Offset(30f * pose.turn, TAIL.y - PELVIS.y),
        degrees = 7f * sin(pose.phase),
        scaleX = if (pose.turn > 0f) -1f else 1f
    ) { draw(tail) }
}

private const val CENTER = 256f

// Joints of the standing cat. The parts below are drawn around the same points.
private val SHOULDER = Offset(208f, 256f)
private val ELBOW = Offset(182f, 296f)
private val HAND = Offset(168f, 340f)
private val HIP = Offset(230f, 352f)
private val KNEE = Offset(226f, 396f)
private val ANKLE = Offset(220f, 442f)
private val PELVIS = Offset(CENTER, 340f)
private val NECK = Offset(CENTER, 226f)

private val EAR = Offset(190f, 92f)
private val FACE = Offset(CENTER, 144f)
private val TAIL = Offset(CENTER, 352f)

private val BLUE = Color(0xFF193CDC)
private val VIOLET = Color(0xFF862BDF)
private val PINK = Color(0xFFEE54A4)
private val AMBER = Color(0xFFFF9647)
private val AMBER_FILL = SolidColor(AMBER)

private val shell = Brush.linearGradient(listOf(BLUE, VIOLET, PINK, AMBER), Offset(186f, 340f), Offset(330f, 250f))
private val helmetShell =
    Brush.linearGradient(listOf(BLUE, Color(0xFFA347FA), PINK, AMBER), Offset(136f, 184f), Offset(376f, 96f))
private val paw = Brush.verticalGradient(listOf(VIOLET, Color(0xFF2221A9)), 432f, 474f)
private val glove = Brush.verticalGradient(listOf(VIOLET, Color(0xFF2221A9)), 326f, 366f)

private val shadow = VectorDrawing { oval(CENTER, 466f, 118f, 17f, SolidColor(Color(0x33201750))) }

/** A round-ended piece of a limb between two joints. */
private fun limb(from: Offset, to: Offset, width: Float, start: Color, end: Color) = VectorDrawing {
    path("M${from.x} ${from.y}L${to.x} ${to.y}", line = Brush.linearGradient(listOf(start, end), from, to), width = width)
}

// The body is blue on the left and amber on the right, and so are the limbs.
private val leftThigh = limb(HIP, KNEE, 42f, Color(0xFF4A35DE), BLUE)
private val rightThigh = limb(HIP, KNEE, 42f, Color(0xFFC03FC0), PINK)
private val leftShin = limb(KNEE, ANKLE, 36f, BLUE, VIOLET)
private val rightShin = limb(KNEE, ANKLE, 36f, PINK, VIOLET)
private val leftUpperArm = limb(SHOULDER, ELBOW, 34f, Color(0xFF3A38DD), BLUE)
private val rightUpperArm = limb(SHOULDER, ELBOW, 34f, AMBER, AMBER)
private val leftForearm = limb(ELBOW, HAND, 30f, BLUE, VIOLET)
private val rightForearm = limb(ELBOW, HAND, 30f, AMBER, PINK)

private val foot = VectorDrawing { oval(210f, 453f, 36f, 21f, paw) }
private val hand = VectorDrawing {
    circle(166f, 346f, 21f, glove)
    circle(182f, 338f, 9f, glove)
}

private val torso = VectorDrawing {
    path("M212 226C186 250 184 372 214 382Q256 394 298 382C328 372 326 250 300 226Z", shell)
}

private val tail = VectorDrawing {
    path("M256 352C190 366 112 352 128 268", line = helmetShell, width = 32f)
    circle(128f, 266f, 17f, AMBER_FILL)
}

private val ear = VectorDrawing { path("M144 124Q134 -26 246 66Z", helmetShell) }
private val innerEar = VectorDrawing { path("M156 84Q152 10 214 62Z", AMBER_FILL) }
// Darker than the head, otherwise they merge from behind.
private val earBack = VectorDrawing { path("M144 124Q134 -26 246 66Z", SolidColor(Color(0x552221A9))) }
private val helmet = VectorDrawing { oval(CENTER, 142f, 122f, 94f, helmetShell) }

private val visor = VectorDrawing {
    oval(FACE.x, FACE.y, 106f, 74f, SolidColor(Color(0xFF0C0B29)))
    oval(214f, 98f, 30f, 8f, SolidColor(Color(0x443994FF)))
}

private val eyes = VectorDrawing {
    for (x in listOf(212f, 300f)) {
        oval(x, 150f, 20f, 32f, SolidColor(Color(0xAA44DFFF)))
        oval(x, 150f, 15f, 27f, SolidColor(Color.White))
    }
}
