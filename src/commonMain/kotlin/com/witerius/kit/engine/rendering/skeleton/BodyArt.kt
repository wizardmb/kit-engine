package com.witerius.kit.engine.rendering.skeleton

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.rendering.KitDrawScope
import com.witerius.kit.engine.rendering.characters.AtlasArt
import com.witerius.kit.engine.rendering.characters.CharacterArt
import com.witerius.kit.engine.rendering.characters.toAtlasArt

/**
 * Vector art of a character of any shape. The engine moves the [skeleton] and draws its pieces from the farthest
 * to the nearest one, a subclass draws every kind of piece at the joints of the pose.
 *
 * One function draws all parts of a kind. Tell them apart by [BodyPose.Part.segment], [BodyPose.Part.index] and
 * [BodyPose.Part.side]. Only the kinds the skeleton has need a function.
 *
 * For the game use [toAtlas]. Do not change any state while drawing.
 */
abstract class BodyArt(
    val skeleton: BodySkeleton,
    val locomotion: Locomotion,
    override val transitionSeconds: Float = .2f
) : CharacterArt {
    init {
        require(locomotion !is Locomotion.Walk || skeleton.hasLegs) {
            "A character without legs cannot walk. Add legs or choose Crawl, Fly, Jump or Roll"
        }
        require(locomotion !is Locomotion.Vault || skeleton.hasLegs) { "A character needs legs to vault over them" }
    }

    protected abstract fun KitDrawScope.drawSegment(pose: BodyPose, segment: BodyPose.Segment)

    protected open fun KitDrawScope.drawLeg(pose: BodyPose, leg: BodyPose.Part): Unit = missing(leg)

    protected open fun KitDrawScope.drawArm(pose: BodyPose, arm: BodyPose.Part): Unit = missing(arm)

    protected open fun KitDrawScope.drawWing(pose: BodyPose, wing: BodyPose.Part): Unit = missing(wing)

    protected open fun KitDrawScope.drawTail(pose: BodyPose, tail: BodyPose.Part): Unit = missing(tail)

    protected open fun KitDrawScope.drawHead(pose: BodyPose, head: BodyPose.Part): Unit = missing(head)

    /** The shadow, under everything. See [BodyPose.ground] and [BodyPose.altitude]. */
    protected open fun KitDrawScope.drawGround(pose: BodyPose) {}

    /**
     * Pieces of a lower layer are drawn first, those of the same layer from the farthest to the nearest one.
     * Override if the art needs another order than the skeleton gives, for example wings always under the body.
     */
    protected open fun layerOf(pose: BodyPose, piece: BodyPose.Piece): Int = 0

    private fun missing(part: BodyPose.Part): Nothing =
        error("The skeleton has a part of kind ${part.kind}, but ${this::class.simpleName} does not draw it")

    /**
     * Cycles of the animation per second at which the character does not slide on the ground.
     *
     * @param speed tiles per second
     * @param scale size of the character in tiles
     */
    fun cyclesPerSecond(speed: Float, scale: Float) = speed * skeleton.side / (scale * locomotion.cycleLength)

    /** [toAtlasArt] with the right pace for a character of this [speed] and [scale]. */
    fun toAtlas(speed: Float, scale: Float, frameCount: Int = 12, keepSharp: Boolean = false): AtlasArt = toAtlasArt(
        frameCount = frameCount,
        idleFramesPerSecond = frameCount * .75f,
        walkFramesPerSecond = frameCount * cyclesPerSecond(speed, scale),
        keepSharp = keepSharp
    )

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
        val pose = BodyPose(skeleton, locomotion, direction, progress, walk, scope.groundSquash)
        scope.translate(center.x - sidePx / 2f, center.y - sidePx / 2f) {
            scale(sidePx / skeleton.side, Offset.Zero) {
                drawGround(pose)
                for (piece in pose.drawOrder.sortedBy { layerOf(pose, it) }) drawPiece(pose, piece)
            }
        }
    }

    private fun KitDrawScope.drawPiece(pose: BodyPose, piece: BodyPose.Piece) = when (piece) {
        is BodyPose.Segment -> drawSegment(pose, piece)
        is BodyPose.Part -> when (piece.kind) {
            BodyPose.PartKind.LEG -> drawLeg(pose, piece)
            BodyPose.PartKind.ARM -> drawArm(pose, piece)
            BodyPose.PartKind.WING -> drawWing(pose, piece)
            BodyPose.PartKind.TAIL -> drawTail(pose, piece)
            BodyPose.PartKind.HEAD -> drawHead(pose, piece)
        }
    }
}
