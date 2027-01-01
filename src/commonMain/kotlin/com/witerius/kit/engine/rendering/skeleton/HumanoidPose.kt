package com.witerius.kit.engine.rendering.skeleton

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.math.DirectionWay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Where every joint of a [HumanoidSkeleton] is at one moment of an animation.
 *
 * @param view DOWN, TOP or one of the left views. [HumanoidArt] mirrors them for the right ones
 * @param progress animation phase from 0 to 1. Both animations are loops
 * @param groundSquash see [com.witerius.kit.engine.math.Projection.squash]
 */
class HumanoidPose(
    val skeleton: HumanoidSkeleton,
    motion: HumanoidMotion,
    val view: DirectionWay,
    val animation: CharacterAnimation,
    progress: Float,
    groundSquash: Float = 1f
) {
    // Seen from above, full steps towards the viewer would tear the legs off, so they stay shorter and slide a little.
    private val stepDepth = minOf(groundSquash, .49f)

    /** Animation phase in radians, for the character's own details: blinking, swaying antennas. */
    val phase = progress * 2f * PI.toFloat()

    // The angle between the character and the viewer. Diagonals are turned less than 45° to keep the face visible.
    private val angle = when (view) {
        DirectionWay.DOWN -> 0f
        DirectionWay.TOP -> PI.toFloat()
        DirectionWay.LEFT -> PI.toFloat() / 2f
        DirectionWay.DOWN_LEFT -> DIAGONAL
        DirectionWay.TOP_LEFT -> PI.toFloat() - DIAGONAL
        else -> throw IllegalArgumentException("$view is drawn as mirrored ${view.mirrored}")
    }

    /** 1 when facing the viewer, 0 in profile, -1 from behind. */
    val facing = if (view == DirectionWay.LEFT) 0f else cos(angle)

    /** 0 when facing the viewer or away, 1 in profile. */
    val turn = if (view == DirectionWay.TOP) 0f else sin(angle)

    val isBack get() = facing < 0f
    val isProfile get() = view == DirectionWay.LEFT

    private val walking = animation == CharacterAnimation.WALK

    /** How far the body is from its place at rest. The feet do not follow it. */
    val shift = if (walking) {
        Offset(
            5f * sin(phase) * facing,
            -3f * cos(2f * phase) + 2f * sin(2f * phase)
        ) * motion.bounce * skeleton.legUnit
    } else {
        Offset(0f, 3f * sin(phase) * motion.breath * skeleton.legUnit)
    }

    val pelvis = skeleton.pelvis + shift

    val head = skeleton.head + Offset(shift.x - turn * skeleton.headForward, shift.y * .73f)
    val headRotation = 1.6f * sin(phase - .4f) * motion.breath

    /** The side on the left of the front view, and the opposite one. */
    val left = Side(motion, mirrored = false)
    val right = Side(motion, mirrored = true)

    /**
     * An arm and a leg. Art draws only the left side: for the right one [HumanoidArt] mirrors the drawing,
     * and all coordinates and angles here are already given for that mirrored drawing.
     */
    inner class Side internal constructor(motion: HumanoidMotion, val mirrored: Boolean) {
        private val sign = if (mirrored) -1f else 1f

        /** True for an arm in front of the body. It is drawn last. */
        val isNear = mirrored && turn > .1f

        private val step = if (mirrored) phase + PI.toFloat() else phase

        /** From 1, the leg is in front and the arm behind, to -1. Always 0 at rest. */
        val swing = if (walking) cos(step) else 0f

        /** How high the foot is, from 0 to 1. */
        val lift = if (walking) max(0f, -sin(step)) else 0f

        val shoulder: Offset
        val elbow: Offset
        val hand: Offset
        val handRotation: Float

        /** 1 or -1: horizontal scale that keeps the fingers curved towards the body. */
        val handFlip: Float

        val hip: Offset
        val knee: Offset
        val ankle: Offset
        val footRotation: Float

        /** 1 or -1: horizontal scale that points the foot forward. */
        val footFlip: Float

        /** Height of the foot's place on the ground. The leg with the larger one is closer to the viewer. */
        internal val groundY: Float

        init {
            val arm = skeleton.armUnit
            val armSwing = swing * motion.armSwing
            val breath = sin(phase) * motion.breath * arm
            shoulder = attached(skeleton.shoulder, forward = 5f * arm)
            elbow = attached(skeleton.elbow, forward = -(12f + 26f * armSwing) * arm) -
                    Offset(0f, facing * armSwing * 10f * arm)
            hand = attached(skeleton.hand, forward = -(1f + 60f * armSwing) * arm) -
                    Offset(4f * facing * breath, (facing * armSwing * 22f + 10f * abs(armSwing)) * arm + 3f * breath)
            handRotation = angle(
                if (isProfile) 4f * armSwing
                else 12f * turn * armSwing + 3f * sin(phase - sign) * motion.breath
            )
            handFlip = when {
                !isProfile -> if (isBack) -1f else 1f
                abs(swing) > .01f -> if (sign * swing < 0f) 1f else -1f
                else -> -sign
            }

            val leg = skeleton.legUnit
            val legDepth = -sign * turn * DEPTH_LEG * (skeleton.centerX - skeleton.ankle.x)
            // The foot moves evenly while it is on the ground, otherwise it would slide.
            val stride = if (walking) 47f * (1f - 2f * acos(cos(step)) / PI.toFloat()) * motion.stride * leg else 0f
            val raise = lift * 32f * motion.stepHeight * leg
            groundY = skeleton.ankle.y + stride * facing * stepDepth + legDepth
            hip = place(skeleton.hip, 0f, .8f * legDepth) + bodyShift
            ankle = place(skeleton.ankle, stride, 0f).copy(y = groundY - raise)
            val bend = skeleton.knee - (skeleton.hip + skeleton.ankle) / 2f
            knee = (hip + ankle) / 2f + Offset(
                bend.x * facing - sign * turn * (10f * leg + raise * 1.09f),
                bend.y + facing * (swing * 9f * motion.stride * leg + raise * .16f)
            )
            footRotation = angle(-turn * lift * 15f * motion.stepHeight)
            // Seen from the front or from behind, the feet point outwards. Once the body turns, both point where it goes.
            footFlip = if (turn > 0f) sign else facing
        }

        private val bodyShift get() = Offset(sign * shift.x, shift.y)

        /**
         * The current place of a point of the body given by its place in the front view at rest.
         *
         * @param forward how far the point is in front of the middle of the body. Visible when the character turns
         * @param deep false for points in the middle plane of the body: in profile both sides have them at one height
         */
        fun attached(rest: Offset, forward: Float = 0f, deep: Boolean = true): Offset {
            val depth = if (deep) -sign * turn * DEPTH_ARM * (skeleton.centerX - skeleton.shoulder.x) else 0f
            return place(rest, forward, depth) + bodyShift
        }

        /** Converts a clockwise angle in the finished picture to an angle in the drawing of this side. */
        fun angle(degrees: Float) = sign * degrees

        private fun place(rest: Offset, forward: Float, depth: Float) = Offset(
            skeleton.centerX - (skeleton.centerX - rest.x) * facing - sign * turn * forward,
            rest.y + depth
        )
    }

    private companion object {
        const val DIAGONAL = .55f

        // The camera looks slightly from above, so in profile the near limbs are lower than the far ones.
        const val DEPTH_ARM = .21f
        const val DEPTH_LEG = .182f
    }
}
