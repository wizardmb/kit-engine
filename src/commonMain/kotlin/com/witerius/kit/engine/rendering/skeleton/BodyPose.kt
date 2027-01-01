package com.witerius.kit.engine.rendering.skeleton

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.math.DirectionWay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Where every joint of a [BodySkeleton] is at one moment. All places are those in the finished picture:
 * nothing is mirrored, the right views have their own coordinates.
 *
 * @param progress phase of the animation from 0 to 1. At rest it moves the breathing
 * @param walk from 0, at rest, to 1, on the move
 * @param groundSquash see [com.witerius.kit.engine.math.Projection.squash]
 */
class BodyPose(
    val skeleton: BodySkeleton,
    val locomotion: Locomotion,
    val view: DirectionWay,
    private val progress: Float,
    walk: Float,
    groundSquash: Float = 1f
) {
    /** Phase of the animation in radians, for the character's own details. */
    val phase = progress * TURN

    /** From 0, at rest, to 1, on the move. It starts and ends slowly. */
    val walk = walk.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    // Diagonals are turned less than 45° to keep the face visible, like in the other skeletons.
    private val angle = when (view) {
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

    /** How the picture moves when the character goes a unit of length. Shorter than that on a squashed ground. */
    val travel: Offset = run {
        val x = if (turn > 0f) -1f else if (turn < 0f) 1f else 0f
        val y = if (facing > 0f) 1f else if (facing < 0f) -1f else 0f
        val length = sqrt(x * x + y * y)
        Offset(x, y * groundSquash) / if ((locomotion as? Locomotion.Vault)?.backward == true) -length else length
    }

    // How long a unit of the body's length is in this view.
    private val lengthScale = sqrt(turn * turn + facing * facing * skeleton.tilt * skeleton.tilt)

    // Jump: from 0 to 1 while the character is in the air, and where it is relative to its even movement.
    private val air = (locomotion as? Locomotion.Jump)?.let { airShare(progress, it.contact) } ?: 0f
    private val leap = (locomotion as? Locomotion.Jump)?.let {
        travel * (swing(progress, it.contact) * it.distance * it.contact / 2f * this.walk)
    } ?: Offset.Zero

    private val roll = if (locomotion is Locomotion.Roll) phase * this.walk else 0f

    /** How much taller the body is than at rest. Draw segments narrower by the same factor to keep their volume. */
    val stretch: Float = 1f + BREATH * sin(phase) * (1f - this.walk) + when {
        locomotion !is Locomotion.Jump -> 0f
        air > 0f -> .1f * sin(air * PI.toFloat()) * this.walk
        else -> -locomotion.squash * sin(progress.mod(1f) / locomotion.contact * PI.toFloat()) * this.walk
    }

    // From 0, folded or idle wings, to 1, flight.
    private val flight = when {
        locomotion !is Locomotion.Fly -> 0f
        locomotion.restAltitude > 0f -> 1f
        else -> this.walk
    }

    /** How high the character is above the ground, for the size of its shadow. */
    val altitude: Float = when (locomotion) {
        is Locomotion.Fly -> locomotion.restAltitude + (locomotion.altitude - locomotion.restAltitude) * this.walk
        is Locomotion.Jump -> locomotion.height * 4f * air * (1f - air) * this.walk
        is Locomotion.Vault ->
            locomotion.wayAt(progress.mod(1f)).let { way -> locomotion.height * 4f * way * (1f - way) * this.walk }
        else -> 0f
    }

    private val rise = altitude + when (locomotion) {
        // The body goes up while the wings go down.
        is Locomotion.Fly -> -locomotion.bob * sin(phase) * flight
        // Highest in the middle between two steps.
        is Locomotion.Walk ->
            locomotion.bounce * (1f - cos((progress - locomotion.contact / 2f) * 2f * TURN)) / 2f * this.walk
        else -> 0f
    }

    /** The point on the ground under the character, for its shadow. */
    val ground: Offset = project(BodyPoint()) + leap

    // Rows of legs from the front one, so that neighbors do not step together.
    private val legRows = skeleton.segments
        .flatMap { segment -> segment.legs.map { rowOf(segment, it) } }
        .distinct().sortedDescending()

    /** All segments in the order of the skeleton. */
    val segments: List<Segment> = skeleton.segments.mapIndexed { index, segment -> Segment(index, segment) }

    /** Segments and parts from the farthest to the nearest one. */
    internal val drawOrder: List<Piece> = segments
        // Of equally close pieces the later one is on top: heads over segments, the first segments over the others.
        .asReversed().let { all ->
            all.flatMap { it.tails } + all + all.flatMap { it.legs + it.wings + it.arms } + all.flatMap { it.heads }
        }
        .sortedBy { it.depth }

    /** Anything drawn separately. */
    sealed class Piece {
        internal abstract val depth: Float
    }

    inner class Segment internal constructor(val index: Int, rest: BodySegment) : Piece() {
        internal val middle = rest.middle
        val center: Offset = placed(rest.middle)

        /** How far the segment is from its place on the standing body. See [Part.moves]. */
        val move: Offset = center - project(rest.middle)

        override val depth = depthOf(rest.middle)

        val legs = rest.legs.mapIndexed { i, part -> Part(PartKind.LEG, i, this, part, stepping(rest, part)) }
        val arms = rest.arms.mapIndexed { i, part -> Part(PartKind.ARM, i, this, part, swinging(rest, part, i)) }
        val wings = rest.wings.mapIndexed { i, part -> Part(PartKind.WING, i, this, part, flapping(rest, part, i)) }
        val tails = rest.tails.mapIndexed { i, part -> Part(PartKind.TAIL, i, this, part, swaying(rest, part, i)) }
        val heads = rest.heads.mapIndexed { i, part -> Part(PartKind.HEAD, i, this, part, nodding(rest, part, i)) }
    }

    enum class PartKind { LEG, ARM, WING, TAIL, HEAD }

    /**
     * @param index number of the part among those of the same kind on its segment
     * @param points joints from the body to the tip
     */
    inner class Part internal constructor(
        val kind: PartKind, val index: Int, val segment: Segment, rest: BodyPart, val points: List<Offset>
    ) : Piece() {
        /** 1 on the character's own left side, -1 on the right, 0 in the middle. */
        val side = rest.side
        val root get() = points.first()
        val tip get() = points.last()

        /**
         * How far every joint is from its place on the standing body. If each view has its own drawn stance, add this to
         * the drawn joints instead of using [points].
         */
        val moves: List<Offset> = points.zip(rest.joints) { point, joint -> point - project(at(segment.middle, joint)) }

        // The place at rest: with a moving one, parts would jump over each other during the animation.
        override val depth = rest.joints.map { depthOf(at(segment.middle, it)) }.average().toFloat()
    }

    /**
     * How a small [direction] from any point of the body looks in the picture. Add it to the center of a segment or
     * the tip of a part to place eyes, ears or spots there. See [nearness] for whether they are visible.
     */
    fun offset(direction: BodyPoint): Offset = project(rolled(direction, 0f)) - project(BodyPoint())

    /** 1 when [direction] points straight at the viewer, 0 to the side, below 0 when hidden behind a round body. */
    fun nearness(direction: BodyPoint): Float {
        val point = rolled(direction, 0f)
        val length = sqrt(point.forward * point.forward + point.up * point.up + point.out * point.out)
        if (length == 0f) return 0f
        return (towardsViewer(point) * sqrt(1f - skeleton.tilt * skeleton.tilt) + point.up * skeleton.tilt) / length
    }

    private fun towardsViewer(point: BodyPoint) = facing * point.forward + turn * point.out

    private fun depthOf(rest: BodyPoint) = rolled(rest, axis).let { towardsViewer(it) + it.up * skeleton.tilt }

    private val axis get() = (locomotion as? Locomotion.Roll)?.radius ?: 0f

    /** Turns a point over together with a rolling body. */
    private fun rolled(point: BodyPoint, axisUp: Float): BodyPoint {
        if (roll == 0f) return point
        val up = point.up - axisUp
        return point.copy(
            forward = point.forward * cos(roll) + up * sin(roll),
            up = axisUp + up * cos(roll) - point.forward * sin(roll)
        )
    }

    private fun project(point: BodyPoint) = Offset(
        skeleton.centerX + facing * point.out - turn * point.forward,
        skeleton.groundY + towardsViewer(point) * skeleton.tilt - point.up
    )

    /** The place of a point carried by the body. */
    private fun placed(rest: BodyPoint): Offset {
        var point = rolled(rest, axis)
        point = point.copy(up = point.up * stretch + rise)
        if (locomotion is Locomotion.Crawl) {
            // Depends only on the place on the ground, so the whole body follows one track.
            val wave = (progress * walk + rest.forward * lengthScale / locomotion.waveLength) * TURN
            point += BodyPoint(
                up = locomotion.hump * (1f - cos(wave)) / 2f * walk,
                out = locomotion.sway * sin(wave)
            )
        }
        return project(point) + leap
    }

    private fun at(middle: BodyPoint, joint: BodyPoint) = joint + middle.copy(up = 0f)

    private fun rowOf(segment: BodySegment, leg: BodyPart) = segment.middle.forward + leg.joints.last().forward

    /** The foot goes its own way, and the joints between it and the body follow both ends. */
    private fun stepping(segment: BodySegment, leg: BodyPart): List<Offset> {
        val rest = leg.joints.map { at(segment.middle, it) }
        val stand = project(rest.last())
        var kick = Offset.Zero
        val foot = when (locomotion) {
            is Locomotion.Walk -> {
                val time = progress - legRows.indexOf(rowOf(segment, leg)) * locomotion.rowDelay +
                        if (leg.side < 0) .5f else 0f
                val lift = sin(airShare(time, locomotion.contact) * PI.toFloat()) * locomotion.stepHeight * walk
                kick = travel * (lift * .5f)
                stand + travel * (swing(time, locomotion.contact) * locomotion.stride / 2f * walk) - Offset(0f, lift)
            }
            // Feet hang back in the air.
            is Locomotion.Fly ->
                trailing(rest, flight * (locomotion.restTrail + (locomotion.trail - locomotion.restTrail) * walk))
            is Locomotion.Jump -> trailing(rest, sin(air * PI.toFloat()) * walk)
            is Locomotion.Vault -> {
                val time = progress.mod(1f)
                // Two steps: ahead of the body before the leap and the rest of the way after it.
                val reach = locomotion.reachAt(time) * PI.toFloat()
                val catchUp = locomotion.catchUpAt(time) * PI.toFloat()
                val stepped = locomotion.reach * (1f - cos(reach)) / 2f +
                        (locomotion.distance - locomotion.reach) * (1f - cos(catchUp)) / 2f
                val lift = (sin(reach) + sin(catchUp)) * locomotion.stepHeight
                stand + (travel * (stepped - locomotion.wayAt(time) * locomotion.distance) - Offset(0f, lift)) * walk
            }
            else -> placed(rest.last())
        }
        val rootMove = placed(rest.first()) - project(rest.first())
        val footMove = foot - stand
        return rest.mapIndexed { i, joint ->
            val share = i.toFloat() / rest.lastIndex
            project(joint) + rootMove * (1f - share) + footMove * share + kick * (4f * share * (1f - share))
        }
    }

    private fun trailing(leg: List<BodyPoint>, amount: Float): Offset {
        val length = leg.first().up - leg.last().up
        return project(leg.last() + BodyPoint(-.45f * length * amount, altitude + .3f * length * amount)) + leap
    }

    private fun swinging(segment: BodySegment, arm: BodyPart, index: Int): List<Offset> {
        val opposite = (if (arm.side < 0) 1f else -1f) * if (index / 2 % 2 == 0) 1f else -1f
        val swing = when (locomotion) {
            is Locomotion.Walk -> locomotion.armSwing * cos(phase) * opposite * walk
            // Arms fly up in a leap and trail in flight.
            is Locomotion.Jump -> 70f * sin(air * PI.toFloat()) * walk
            is Locomotion.Fly -> -30f * walk
            else -> 0f
        }
        return bent(segment, arm) { _, bone -> bone.swung(swing + 3f * sin(phase - index)) }
    }

    private fun flapping(segment: BodySegment, wing: BodyPart, index: Int): List<Offset> {
        val side = if (wing.side < 0) -1f else 1f
        val flap = (locomotion as? Locomotion.Fly)?.flap ?: 0f
        val beat = phase * ((locomotion as? Locomotion.Fly)?.flaps ?: 1)
        // The hind pair and the tips are a little late.
        val late = index / 2 * .9f
        return bent(segment, wing) { joint, bone ->
            bone.raised((flap * sin(beat - late - (joint - 1) * .6f) * flight + 2f * sin(phase)) * side)
                .turned(skeleton.wingFold * (1f - flight) * side)
        }
    }

    private fun swaying(segment: BodySegment, tail: BodyPart, index: Int): List<Offset> {
        // A crawling body already bends its tail.
        val sway = if (locomotion is Locomotion.Crawl) 0f else 12f
        return bent(segment, tail) { joint, bone -> bone.turned(sway * sin(phase - joint * .8f - index)) }
    }

    private fun nodding(segment: BodySegment, head: BodyPart, index: Int) =
        bent(segment, head) { _, bone -> bone.swung(3f * sin(phase - .5f - index * 2f)) }

    /** Rebuilds a chain of joints from its bones, so they keep their length. The first bone ends at joint 1. */
    private fun bent(segment: BodySegment, part: BodyPart, turn: (joint: Int, bone: BodyPoint) -> BodyPoint): List<Offset> {
        var end = at(segment.middle, part.joints.first())
        return listOf(placed(end)) + part.joints.zipWithNext().mapIndexed { i, bone ->
            end += turn(i + 1, bone.second - bone.first)
            placed(end)
        }
    }

    private companion object {
        const val DIAGONAL = .55f
        const val BREATH = .015f
        const val TURN = 2f * PI.toFloat()

        /** From 0 to 1 while a foot is in the air, 0 on the ground. */
        fun airShare(time: Float, contact: Float) = ((time.mod(1f) - contact) / (1f - contact)).coerceAtLeast(0f)

        /** From 1, in front of the body, to -1. Even on the ground, otherwise the foot would slide. */
        fun swing(time: Float, contact: Float): Float {
            val phase = time.mod(1f)
            return if (phase < contact) 1f - 2f * phase / contact else -cos(airShare(time, contact) * PI.toFloat())
        }

        /** Swings a hanging bone forward. */
        fun BodyPoint.swung(degrees: Float) = rotated(degrees) { cos, sin ->
            copy(forward = forward * cos - up * sin, up = up * cos + forward * sin)
        }

        /** Raises the end of a bone that points to the left side. */
        fun BodyPoint.raised(degrees: Float) = rotated(degrees) { cos, sin ->
            copy(out = out * cos - up * sin, up = up * cos + out * sin)
        }

        /** Turns a bone that points to the left side back. */
        fun BodyPoint.turned(degrees: Float) = rotated(degrees) { cos, sin ->
            copy(forward = forward * cos - out * sin, out = out * cos + forward * sin)
        }

        private inline fun rotated(degrees: Float, turn: (cos: Float, sin: Float) -> BodyPoint): BodyPoint {
            val radians = degrees * PI.toFloat() / 180f
            return turn(cos(radians), sin(radians))
        }
    }
}
