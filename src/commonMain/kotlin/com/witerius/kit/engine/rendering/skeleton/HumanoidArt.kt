package com.witerius.kit.engine.rendering.skeleton

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.rendering.KitDrawScope
import com.witerius.kit.engine.rendering.characters.CharacterArt
import com.witerius.kit.engine.rendering.characters.toAtlasArt

/**
 * Vector art of a two-legged character. The engine moves the skeleton and chooses the order of the parts,
 * a subclass draws the parts at the joints of the pose with [pinned] and [stretched].
 *
 * All eight directions and both animations come from one set of parts. Use [HumanoidPose.isBack],
 * [HumanoidPose.isProfile] and [HumanoidPose.turn] where a part looks different from another side.
 *
 * Drawing the parts anew for every character on every frame is slow. Give the game [toAtlasArt] instead.
 * Frames are then drawn in the background, possibly several at once, so do not change any state while drawing.
 */
abstract class HumanoidArt(
    val skeleton: HumanoidSkeleton = HumanoidSkeleton(),
    val motion: HumanoidMotion = HumanoidMotion()
) : CharacterArt {

    /** The left leg. The right one is the same drawing mirrored, see [HumanoidPose.Side]. */
    protected abstract fun KitDrawScope.drawLeg(pose: HumanoidPose, side: HumanoidPose.Side)

    /** The left arm. The right one is the same drawing mirrored. */
    protected abstract fun KitDrawScope.drawArm(pose: HumanoidPose, side: HumanoidPose.Side)

    protected abstract fun KitDrawScope.drawTorso(pose: HumanoidPose)

    protected abstract fun KitDrawScope.drawHead(pose: HumanoidPose)

    /** The shadow, under all parts. To keep it still while the character walks, do not use the moving joints. */
    protected open fun KitDrawScope.drawGround(pose: HumanoidPose) {}

    /** Paired details under the arms and the body: antennas, wings. Drawn for both sides like an arm. */
    protected open fun KitDrawScope.drawBack(pose: HumanoidPose, side: HumanoidPose.Side) {}

    final override fun draw(
        scope: KitDrawScope,
        center: Offset,
        sidePx: Float,
        direction: DirectionWay,
        frameIndex: Int,
        animation: CharacterAnimation,
        progress: Float
    ) {
        if (sidePx <= 0f) return
        val mirrored = direction.mirrored in LEFT_SIDE
        val pose = HumanoidPose(
            skeleton,
            motion,
            if (mirrored) direction.mirrored else direction,
            animation,
            progress,
            scope.groundSquash
        )
        scope.translate(center.x - sidePx / 2f, center.y - sidePx / 2f) {
            scale(sidePx / skeleton.side, Offset.Zero) {
                mirroredIf(mirrored) { drawPose(pose) }
            }
        }
    }

    private fun KitDrawScope.drawPose(pose: HumanoidPose) {
        drawGround(pose)
        val sides = listOf(pose.left, pose.right)
        for (side in sides.sortedBy { it.groundY }) mirroredIf(side.mirrored) { drawLeg(pose, side) }
        for (side in sides) mirroredIf(side.mirrored) { drawBack(pose, side) }
        for (side in sides) if (!side.isNear) mirroredIf(side.mirrored) { drawArm(pose, side) }
        drawTorso(pose)
        drawHead(pose)
        for (side in sides) if (side.isNear) mirroredIf(side.mirrored) { drawArm(pose, side) }
    }

    private fun KitDrawScope.mirroredIf(mirrored: Boolean, block: KitDrawScope.() -> Unit) =
        if (mirrored) scale(-1f, 1f, Offset(skeleton.centerX, 0f), block) else block()

    private companion object {
        val LEFT_SIDE = setOf(DirectionWay.LEFT, DirectionWay.TOP_LEFT, DirectionWay.DOWN_LEFT)
    }
}
