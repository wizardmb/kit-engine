package com.witerius.kit.engine.rendering.skeleton

/**
 * A character of any shape: a body of one or more segments, each with its own legs, arms, wings, tails and heads.
 * All of them are optional. A single bare segment is a character too.
 *
 * Joints are places on the standing body, so all eight views are computed from them. The skeleton does not say
 * how the character moves, that is the job of [Locomotion].
 *
 * @param segments in any order. When two are equally close to the viewer, the one listed first is drawn on top
 * @param side side of the square drawing
 * @param centerX the place of the ground point under the middle of the body in the drawing
 * @param tilt how much of the body's length is seen from the front and from behind, from 0 to 1. The default suits
 * characters that stand high on their legs. A long low body needs about 0.6, otherwise it looks squeezed
 * @param wingFold how far wings turn back when they are not used, in degrees. 0 leaves them spread
 */
class BodySkeleton(
    val segments: List<BodySegment>,
    val side: Float = 512f,
    val centerX: Float = side / 2f,
    val groundY: Float = side * .78f,
    val tilt: Float = .35f,
    val wingFold: Float = 70f
) {
    constructor(vararg segments: BodySegment) : this(segments.toList())

    init {
        require(segments.isNotEmpty()) { "A body needs at least one segment" }
        require(tilt in 0f..1f) { "Tilt must be between 0 and 1, not $tilt" }
    }

    internal val hasLegs = segments.any { it.legs.isNotEmpty() }
}

/**
 * A piece of the body with up to [MAX_PARTS] parts of every kind. If that is not enough, add another segment,
 * their number is not limited.
 *
 * @param middle the middle of the segment. Its parts count `forward` and `out` from here, and `up` from the ground,
 * so the same leg fits every segment
 */
class BodySegment(
    val middle: BodyPoint,
    val legs: List<BodyPart> = emptyList(),
    val arms: List<BodyPart> = emptyList(),
    val wings: List<BodyPart> = emptyList(),
    val tails: List<BodyPart> = emptyList(),
    val heads: List<BodyPart> = emptyList()
) {
    init {
        checkCount("legs", legs)
        checkCount("arms", arms)
        checkCount("wings", wings)
        checkCount("tails", tails)
        checkCount("heads", heads)
        require(legs.all { it.joints.size > 1 && it.joints.first().up > it.joints.last().up }) {
            "A leg needs at least two joints, from the body down to the foot"
        }
    }

    private fun checkCount(name: String, parts: List<BodyPart>) = require(parts.size <= MAX_PARTS) {
        "A segment can have at most $MAX_PARTS $name, not ${parts.size}. Move the rest to another segment"
    }

    companion object {
        const val MAX_PARTS = 4
    }
}

/** Anything attached to a segment: a chain of joints from the body to the tip. A head may be a single point. */
class BodyPart(val joints: List<BodyPoint>) {
    constructor(vararg joints: BodyPoint) : this(joints.toList())

    init {
        require(joints.isNotEmpty()) { "A part needs at least one joint" }
    }

    /** This part and the same one on the other side of the body. */
    fun pair(): List<BodyPart> = listOf(this, BodyPart(joints.map { it.copy(out = -it.out) }))

    /** 1 on the character's own left side, -1 on the right, 0 in the middle. */
    internal val side: Int
        get() {
            val out = joints.sumOf { it.out.toDouble() }
            return if (out > .01) 1 else if (out < -.01) -1 else 0
        }
}

/**
 * A place on the body, or a direction from one, in the units of the drawing.
 *
 * @param forward towards where the character looks
 * @param out towards the character's own left side, negative for the right one
 */
data class BodyPoint(val forward: Float = 0f, val up: Float = 0f, val out: Float = 0f) {
    operator fun plus(other: BodyPoint) = BodyPoint(forward + other.forward, up + other.up, out + other.out)
    operator fun minus(other: BodyPoint) = BodyPoint(forward - other.forward, up - other.up, out - other.out)
}
