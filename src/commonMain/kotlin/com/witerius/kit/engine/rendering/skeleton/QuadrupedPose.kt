package com.witerius.kit.engine.rendering.skeleton

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.math.DirectionWay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Where every joint of a [QuadrupedSkeleton] is at one moment. All places are those in the finished picture:
 * nothing is mirrored, the right views have their own coordinates.
 *
 * @param progress phase of the walk from 0 to 1
 * @param walk from 0, standing still, to 1, walking
 * @param groundSquash see [com.witerius.kit.engine.math.Projection.squash]
 */
class QuadrupedPose(
    val skeleton: QuadrupedSkeleton,
    private val motion: QuadrupedMotion,
    val view: DirectionWay,
    progress: Float,
    walk: Float,
    groundSquash: Float = 1f
) {
    /** Phase of the walk in radians, for the character's own details such as a swaying tail. */
    val phase = progress * 2f * PI.toFloat()

    /** From 0, standing still, to 1, walking. It starts and ends slowly, so use it to move from a resting pose. */
    val walk = walk.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    /**
     * The angle between the character and the viewer in radians: 0 when facing the viewer, positive for the left
     * views, negative for the right ones. Diagonals are turned less than 45° to keep the face visible.
     */
    val angle = when (view) {
        DirectionWay.DOWN -> 0f
        DirectionWay.TOP -> PI.toFloat()
        DirectionWay.LEFT -> PI.toFloat() / 2f
        DirectionWay.RIGHT -> -PI.toFloat() / 2f
        DirectionWay.DOWN_LEFT -> DIAGONAL
        DirectionWay.DOWN_RIGHT -> -DIAGONAL
        DirectionWay.TOP_LEFT -> PI.toFloat() - DIAGONAL
        DirectionWay.TOP_RIGHT -> DIAGONAL - PI.toFloat()
    }

    /** 1 when facing the viewer, 0 in profile, -1 from behind. */
    val facing = if (view == DirectionWay.LEFT || view == DirectionWay.RIGHT) 0f else cos(angle)

    /** 1 when looking to the left, -1 to the right, 0 when facing the viewer or away. */
    val turn = if (view == DirectionWay.TOP) 0f else sin(angle)

    val isBack get() = facing < 0f

    /**
     * How the picture moves when the character goes a unit of length. Shorter than that on a squashed ground.
     * Paws step along it, so they do not slide in any direction.
     */
    val travel: Offset = run {
        val x = if (turn > 0f) -1f else if (turn < 0f) 1f else 0f
        val y = if (facing > 0f) 1f else if (facing < 0f) -1f else 0f
        Offset(x, y * groundSquash) / sqrt(x * x + y * y)
    }

    /** How far the body is from its place at rest. The paws do not follow it. */
    val shift = run {
        // The body is highest in the middle between two steps.
        val step = (progress - motion.contact / 2f) * 4f * PI.toFloat()
        Offset(0f, -motion.bounce * (1f - cos(step)) / 2f * this.walk)
    }

    val chest = place(skeleton.chest) + shift
    val pelvis = place(skeleton.pelvis) + shift
    val head = place(skeleton.head) + shift * .7f
    val tail = place(skeleton.tail) + shift

    /** All four legs from the farthest to the nearest one. */
    val legs: List<Leg> = listOf(
        Leg(progress, isFront = true, isLeft = true),
        Leg(progress - motion.hindDelay, isFront = false, isLeft = false),
        Leg(progress + .5f, isFront = true, isLeft = false),
        Leg(progress + .5f - motion.hindDelay, isFront = false, isLeft = true)
    ).sortedBy { it.groundY }

    /** @param isLeft true for the legs on the character's own left side */
    inner class Leg internal constructor(phase: Float, val isFront: Boolean, val isLeft: Boolean) {
        private val joints = if (isFront) skeleton.frontLeg else skeleton.hindLeg

        /** Where the paw stands when the character does not walk. */
        private val stand = place(joints.paw, isLeft)

        internal val groundY = stand.y

        /** True for a leg closer to the viewer than the body. It is drawn over the body. */
        val isNear = groundY > skeleton.center.y

        private val time = phase.mod(1f)
        private val air = ((time - motion.contact) / (1f - motion.contact)).coerceAtLeast(0f)

        /** How high the paw is, from 0 to 1. */
        val lift = sin(air * PI.toFloat()) * walk

        /** From 1, the paw is in front of its place, to -1. */
        val swing = walk * if (time < motion.contact) {
            // An even movement, otherwise the paw would slide.
            1f - 2f * time / motion.contact
        } else {
            -cos(air * PI.toFloat())
        }

        /**
         * How far the paw is from its place at rest. If every view has its own drawn stance, add this and [kneeMove]
         * to the drawn joints instead of using [paw] and [knee]: the paws will not slide either.
         */
        val pawMove get() = paw - stand

        /** How far the knee is from its place at rest. The top of the leg moves by [shift]. */
        val kneeMove get() = knee - place(joints.knee, isLeft)

        val top = place(joints.top, isLeft) + shift
        val paw = stand + travel * (swing * motion.stride / 2f) - Offset(0f, lift * motion.stepHeight)
        val knee = (top + paw) / 2f + place(joints.knee, isLeft) - (place(joints.top, isLeft) + stand) / 2f +
                travel * (lift * motion.stepHeight * .5f)

        /** Clockwise. A raised paw points down. */
        val pawRotation = -25f * turn * lift

        /** 1 or -1: horizontal scale that points a paw drawn looking to the left where the character goes. */
        val pawFlip = if (turn < 0f) -1f else 1f
    }

    /** The place of a point of the standing body in the picture. [isLeft] chooses the side for points off the middle. */
    fun place(joint: QuadrupedSkeleton.Joint, isLeft: Boolean = true): Offset {
        val out = if (isLeft) joint.out else -joint.out
        return skeleton.center + Offset(
            facing * out - turn * joint.forward,
            (facing * joint.forward + turn * out) * TILT - joint.up
        )
    }

    private companion object {
        const val DIAGONAL = .55f

        // The camera looks slightly from above: what is closer to the viewer is lower in the picture.
        const val TILT = .35f
    }
}
