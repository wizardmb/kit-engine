package com.witerius.kit.engine.rendering.skeleton

import androidx.compose.ui.geometry.Offset

/**
 * Joints of a standing four-legged character, in the units of its drawing.
 * Unlike [HumanoidSkeleton] they are not tied to one view: every joint is given by its place on the body.
 *
 * Both legs of a pair are the same, so only one of them is given.
 *
 * @param side side of the square drawing
 * @param center the point on the ground under the middle of the body
 * @param chest the middle of the front part of the body
 * @param pelvis the middle of the rear part of the body
 * @param tail where the tail begins
 */
class QuadrupedSkeleton(
    val side: Float = 512f,
    val center: Offset = Offset(256f, 400f),
    val chest: Joint = Joint(forward = 82f, up = 120f),
    val pelvis: Joint = Joint(forward = -82f, up = 120f),
    val head: Joint = Joint(forward = 118f, up = 215f),
    val tail: Joint = Joint(forward = -118f, up = 140f),
    val frontLeg: Leg = Leg(Joint(72f, 100f, 45f), Joint(66f, 52f, 46f), Joint(72f, 0f, 46f)),
    val hindLeg: Leg = Leg(Joint(-72f, 100f, 45f), Joint(-80f, 52f, 46f), Joint(-72f, 0f, 46f))
) {
    /**
     * @param forward distance from the middle of the body towards the head
     * @param up height above the ground
     * @param out distance from the middle plane of the body to the side
     */
    class Joint(val forward: Float, val up: Float, val out: Float = 0f)

    class Leg(val top: Joint, val knee: Joint, val paw: Joint) {
        init {
            require(top.up > paw.up) { "Paws must be below the top of the leg" }
        }
    }
}

/**
 * The gait of a four-legged character. By default it trots: diagonal legs step together. For a heavy walk with
 * at least two paws always on the ground set [hindDelay] to 0.25 and [contact] to 0.6 or more.
 * Distances are in the units of the drawing.
 *
 * @param stride how far a paw moves relative to the body while it is on the ground
 * @param contact share of the cycle a paw spends on the ground. Below 0.5 the character runs: between the steps
 * all four paws are in the air
 * @param stepHeight how high a paw is raised
 * @param bounce how high the body jumps
 * @param hindDelay how much later than the diagonal front paw a hind paw lands, as a share of the cycle.
 * 0 is a trot, 0.25 is a walk in which the paws land one by one
 */
class QuadrupedMotion(
    val stride: Float = 110f,
    val contact: Float = .4f,
    val stepHeight: Float = 34f,
    val bounce: Float = 10f,
    val hindDelay: Float = 0f
) {
    init {
        require(contact > 0f && contact < 1f) { "Contact must be between 0 and 1, not $contact" }
    }

    /** How far the character goes in one cycle without its paws sliding on the ground. */
    val cycleLength get() = stride / contact
}
