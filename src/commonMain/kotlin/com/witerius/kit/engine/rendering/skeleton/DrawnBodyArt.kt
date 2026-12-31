package com.witerius.kit.engine.rendering.skeleton

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.rendering.KitDrawScope
import kotlin.math.cos

/**
 * [BodyArt] for a character drawn by hand separately in each of the five left views.
 *
 * Give it finished vector pieces and the places of their joints. It takes only the moves of the joints from the
 * skeleton and adds them to the drawn ones, so at rest the picture stays as drawn. The right views are mirrored.
 *
 * Use [BodyArt] itself for a character whose pieces are computed from the pose, or need more than a joint can do.
 *
 * All drawings and joints use the coordinates of the skeleton: a square of [BodySkeleton.side] with the ground point
 * at [BodySkeleton.centerX], [BodySkeleton.groundY]. Set [BodySkeleton.wingFold] to 0 if the wings are drawn spread.
 * A body that turns over needs its own art, so [Locomotion.Roll] is not supported.
 */
abstract class DrawnBodyArt(skeleton: BodySkeleton, locomotion: Locomotion) : BodyArt(skeleton, locomotion) {
    init {
        require(locomotion !is Locomotion.Roll) { "Drawn views cannot roll. Extend BodyArt instead" }
    }

    /** The shadow around the point (0, 0), which is the ground under the character. */
    protected abstract val shadow: VectorDrawing

    /** The view for DOWN, DOWN_LEFT, LEFT, TOP_LEFT or TOP. It is asked for all the time, so do not build it here. */
    protected abstract fun viewOf(direction: DirectionWay): DrawnView

    override fun layerOf(pose: BodyPose, piece: BodyPose.Piece): Int = drawnOf(pose, piece)?.layer ?: 0

    override fun KitDrawScope.drawGround(pose: BodyPose) =
        translate(pose.ground.x, pose.ground.y) { draw(shadow) }

    override fun KitDrawScope.drawSegment(pose: BodyPose, segment: BodyPose.Segment) {
        val body = drawnOf(pose, segment)?.tip ?: return
        val move = pose.local(segment.move)
        inDrawing(pose) { translate(move.x, move.y) { draw(body) } }
    }

    override fun KitDrawScope.drawLeg(pose: BodyPose, leg: BodyPose.Part) = drawPart(pose, leg)
    override fun KitDrawScope.drawArm(pose: BodyPose, arm: BodyPose.Part) = drawPart(pose, arm)
    override fun KitDrawScope.drawWing(pose: BodyPose, wing: BodyPose.Part) = drawPart(pose, wing)
    override fun KitDrawScope.drawTail(pose: BodyPose, tail: BodyPose.Part) = drawPart(pose, tail)
    override fun KitDrawScope.drawHead(pose: BodyPose, head: BodyPose.Part) = drawPart(pose, head)

    private fun KitDrawScope.drawPart(pose: BodyPose, part: BodyPose.Part) {
        val drawn = drawnOf(pose, part) ?: return
        val swing = drawn.swing
        inDrawing(pose) {
            if (swing == null) {
                drawJoints(drawn, drawn.joints.zip(part.moves) { joint, move -> joint + pose.local(move) })
            } else {
                val root = drawn.joints.first()
                pinned(root, root + pose.local(part.moves.first()), swingAngle(pose, swing)) {
                    drawJoints(drawn, drawn.joints)
                }
            }
        }
    }

    private fun KitDrawScope.drawJoints(drawn: DrawnPart, joints: List<Offset>) {
        drawn.bones.forEachIndexed { i, bone ->
            stretched(drawn.joints[i], drawn.joints[i + 1], joints[i], joints[i + 1]) { draw(bone) }
        }
        drawn.tip?.let { tip -> pinned(drawn.joints.last(), joints.last()) { draw(tip) } }
        drawn.covers.forEachIndexed { i, cover ->
            if (cover != null) pinned(drawn.joints[i], joints[i]) { draw(cover) }
        }
    }

    private fun swingAngle(pose: BodyPose, swing: ClosedFloatingPointRange<Float>): Float {
        val beats = (locomotion as? Locomotion.Fly)?.flaps ?: 1
        val share = (1f - cos(pose.phase * beats)) / 2f
        return swing.start + (swing.endInclusive - swing.start) * share
    }

    private val BodyPose.isMirrored get() = turn < 0f

    /** A move on the screen in the coordinates of the drawing, which is mirrored in the right views. */
    private fun BodyPose.local(move: Offset) = if (isMirrored) Offset(-move.x, move.y) else move

    private fun KitDrawScope.inDrawing(pose: BodyPose, block: KitDrawScope.() -> Unit) =
        if (pose.isMirrored) scale(-1f, 1f, Offset(skeleton.centerX, 0f), block) else block()

    private fun drawnOf(pose: BodyPose, piece: BodyPose.Piece): DrawnPart? {
        val view = viewOf(if (pose.isMirrored) pose.view.mirrored else pose.view)
        return when (piece) {
            is BodyPose.Segment -> view.segments[piece.index].body
            is BodyPose.Part -> {
                val index = piece.segment.index
                val rest = skeleton.segments[index].partsOf(piece.kind)
                view.segments[index].partsOf(piece.kind)[
                    if (pose.isMirrored) otherSide(rest, piece.index) else piece.index
                ]
            }
        }
    }

    /** The same part on the other side of the body, or the part itself if it has no pair. */
    private fun otherSide(parts: List<BodyPart>, index: Int): Int {
        val joints = parts[index].joints
        val other = parts.indexOfFirst { part ->
            part.joints.size == joints.size && part.joints.zip(joints).all { [a, b] ->
                a.forward == b.forward && a.up == b.up && a.out + b.out == 0f
            }
        }
        return if (other < 0) index else other
    }

    private fun BodySegment.partsOf(kind: BodyPose.PartKind) = when (kind) {
        BodyPose.PartKind.LEG -> legs
        BodyPose.PartKind.ARM -> arms
        BodyPose.PartKind.WING -> wings
        BodyPose.PartKind.TAIL -> tails
        BodyPose.PartKind.HEAD -> heads
    }

    private fun DrawnSegment.partsOf(kind: BodyPose.PartKind) = when (kind) {
        BodyPose.PartKind.LEG -> legs
        BodyPose.PartKind.ARM -> arms
        BodyPose.PartKind.WING -> wings
        BodyPose.PartKind.TAIL -> tails
        BodyPose.PartKind.HEAD -> heads
    }
}

/** One view of [DrawnBodyArt], with the segments in the order of the skeleton. */
class DrawnView(vararg val segments: DrawnSegment)

/** The picture of a segment and its parts, in the order of the skeleton. Put null for a part hidden in this view. */
class DrawnSegment(
    val body: DrawnPart?,
    val legs: List<DrawnPart?> = emptyList(),
    val arms: List<DrawnPart?> = emptyList(),
    val wings: List<DrawnPart?> = emptyList(),
    val tails: List<DrawnPart?> = emptyList(),
    val heads: List<DrawnPart?> = emptyList()
)

/**
 * A piece of the picture.
 *
 * @param layer place in the drawing order of this view, a higher one is closer to the viewer
 * @param joints from the body to the tip, as many as the part has in the skeleton. A segment has one, its middle
 * @param bones drawings between neighboring joints. They stretch only along the bone
 * @param tip what keeps its shape and follows the last joint: a foot, a hand, a whole head or a whole segment
 * @param covers hinges over the bones, one per joint
 * @param swing for a wing or a head: angles around the first joint in degrees at the start and in the middle of
 * the cycle, clockwise. The part then ignores the swing of the skeleton. Give a pair opposite signs
 */
class DrawnPart(
    val layer: Int,
    val joints: List<Offset>,
    val bones: List<VectorDrawing> = emptyList(),
    val tip: VectorDrawing? = null,
    val covers: List<VectorDrawing?> = emptyList(),
    val swing: ClosedFloatingPointRange<Float>? = null
) {
    init {
        require(joints.isNotEmpty() && bones.size < joints.size && covers.size <= joints.size) {
            "${bones.size} bones and ${covers.size} covers do not fit ${joints.size} joints"
        }
    }
}
