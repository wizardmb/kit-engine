package com.witerius.kit.engine.rendering.skeleton

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.rendering.KitDrawScope
import com.witerius.kit.engine.rendering.characters.CharacterArt
import com.witerius.kit.engine.rendering.characters.toAtlasArt

/**
 * Vector art of a four-legged character. The engine moves the skeleton and chooses the order of the parts,
 * a subclass draws the parts at the joints of the pose, for example with [pinned] and [stretched].
 *
 * At rest the character stands on its four legs. For another resting pose, such as sitting, move the parts there
 * while [QuadrupedPose.walk] goes to 0. The change takes [transitionSeconds].
 *
 * If the stance is drawn by hand for every view and does not match the computed joints, move the drawn joints by
 * [QuadrupedPose.shift], [QuadrupedPose.Leg.kneeMove] and [QuadrupedPose.Leg.pawMove].
 *
 * [toAtlasArt] works too, but prepared frames have no transitions: the character starts and stops at once.
 * Do not change any state while drawing.
 */
abstract class QuadrupedArt(
    val skeleton: QuadrupedSkeleton = QuadrupedSkeleton(),
    val motion: QuadrupedMotion = QuadrupedMotion(),
    override val transitionSeconds: Float = .2f
) : CharacterArt {

    protected abstract fun KitDrawScope.drawBody(pose: QuadrupedPose)

    protected abstract fun KitDrawScope.drawHead(pose: QuadrupedPose)

    protected abstract fun KitDrawScope.drawLeg(pose: QuadrupedPose, leg: QuadrupedPose.Leg)

    /** Drawn behind the body, and over it when the character is seen from behind. */
    protected open fun KitDrawScope.drawTail(pose: QuadrupedPose) {}

    /** Where the head is among the other parts. By default it is over all of them. */
    protected open fun headLayer(pose: QuadrupedPose) = HeadLayer.OVER_ALL

    protected enum class HeadLayer {
        /** Under everything except the shadow, for a head hidden by the body in the views from behind. */
        BEHIND_BODY,

        /** Over the body, under the legs nearest to the viewer. */
        UNDER_NEAR_LEGS,
        OVER_ALL
    }

    /** The shadow, under all parts. */
    protected open fun KitDrawScope.drawGround(pose: QuadrupedPose) {}

    /**
     * Cycles of the walk per second at which the paws do not slide.
     *
     * @param speed tiles per second
     * @param scale size of the character in tiles
     */
    fun cyclesPerSecond(speed: Float, scale: Float) = speed * skeleton.side / (scale * motion.cycleLength)

    final override fun draw(
        scope: KitDrawScope,
        center: Offset,
        sidePx: Float,
        direction: DirectionWay,
        frameIndex: Int,
        animation: CharacterAnimation,
        progress: Float
    ) = drawTransition(scope, center, sidePx, direction, animation, progress, 1f)

    final override fun drawTransition(
        scope: KitDrawScope,
        center: Offset,
        sidePx: Float,
        direction: DirectionWay,
        animation: CharacterAnimation,
        progress: Float,
        weight: Float
    ) {
        if (sidePx <= 0f) return
        val walk = if (animation == CharacterAnimation.WALK) weight else 0f
        val pose = QuadrupedPose(skeleton, motion, direction, progress, walk, scope.groundSquash)
        scope.translate(center.x - sidePx / 2f, center.y - sidePx / 2f) {
            scale(sidePx / skeleton.side, Offset.Zero) { drawPose(pose) }
        }
    }

    private fun KitDrawScope.drawPose(pose: QuadrupedPose) {
        val headLayer = headLayer(pose)
        drawGround(pose)
        if (headLayer == HeadLayer.BEHIND_BODY) drawHead(pose)
        if (!pose.isBack) drawTail(pose)
        for (leg in pose.legs) if (!leg.isNear) drawLeg(pose, leg)
        drawBody(pose)
        if (headLayer == HeadLayer.UNDER_NEAR_LEGS) drawHead(pose)
        for (leg in pose.legs) if (leg.isNear) drawLeg(pose, leg)
        if (pose.isBack) drawTail(pose)
        if (headLayer == HeadLayer.OVER_ALL) drawHead(pose)
    }
}
