package com.witerius.kit.engine.rendering.skeleton

import androidx.compose.ui.geometry.Offset

/**
 * Joints of a standing two-legged character seen from the front, in the units of its drawing.
 * Only the limbs on the left of the picture are given, the right ones mirror them.
 *
 * The joints define the proportions. The parts may be drawn elsewhere: [pinned] and [stretched] move them here.
 * Defaults fit a character about 440 units tall in a 512 × 512 drawing.
 *
 * @param side side of the square drawing
 * @param pelvis the point the body moves around
 * @param head the point the head turns around
 * @param headForward how far the head leans forward in profile
 */
class HumanoidSkeleton(
    val side: Float = 512f,
    val shoulder: Offset = Offset(175f, 173f),
    val elbow: Offset = Offset(155f, 243f),
    val hand: Offset = Offset(135f, 313f),
    val hip: Offset = Offset(216f, 311f),
    val knee: Offset = Offset(215.5f, 364.5f),
    val ankle: Offset = Offset(201f, 438f),
    val pelvis: Offset = Offset(256f, 295f),
    val head: Offset = Offset(256f, 100f),
    val headForward: Float = 18f
) {
    init {
        require(hand.y > shoulder.y && ankle.y > hip.y) { "Hands must be below shoulders and ankles below hips" }
    }

    val centerX get() = side / 2f

    // Movement is proportional to the limbs. The motion constants were tuned for these lengths.
    internal val armUnit = (hand.y - shoulder.y) / 140f
    internal val legUnit = (ankle.y - hip.y) / 127f
}

/** How strongly a character moves compared to the usual walk and breathing. 1 is normal, 0 is no movement. */
class HumanoidMotion(
    val stride: Float = 1f,
    val stepHeight: Float = 1f,
    val armSwing: Float = 1f,
    val bounce: Float = 1f,
    val breath: Float = 1f
)
