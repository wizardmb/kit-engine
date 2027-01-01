package com.witerius.kit.engine.math

import androidx.compose.ui.geometry.Offset
import kotlin.math.sqrt

/**
 * From where the player sees the ground. The world itself always stays a square grid: paths, collisions and distances
 * do not depend on the projection.
 *
 * Characters are pictures that stand upright, so they are neither turned nor squashed. Only the view of them changes,
 * see [viewOf].
 *
 * @param turn how far the ground is turned clockwise, in steps of 45°. Characters have eight views, so there is
 * nothing to show between the steps. An odd number turns square tiles into diamonds
 * @param squash height of the ground on the screen as a share of its real length: 1 is seen straight from above,
 * 0.5 makes diamonds twice as wide as they are high
 */
data class Projection(val turn: Int = 0, val squash: Float = 1f) {
    init {
        require(squash > 0f && squash <= 1f) { "Squash must be above 0 and at most 1, not $squash" }
    }

    private val cos = COS[turn.mod(8)]
    private val sin = COS[(turn - 2).mod(8)]
    private val views = DirectionWay.entries.map { CLOCKWISE[(CLOCKWISE.indexOf(it) + turn).mod(8)] }

    val isTopDown: Boolean get() = turn.mod(8) == 0 && squash == 1f

    /** A way in the world as it looks on the screen, in tiles. */
    fun toScreen(way: Offset): Offset = Offset(screenX(way.x, way.y), depthOf(way.x, way.y) * squash)

    /** The way in the world that looks like [way] on the screen. The reverse of [toScreen]. */
    fun toWorld(way: Offset): Offset = onGround(Offset(way.x, way.y / squash))

    /**
     * The world direction for a direction chosen on the screen, for example with the keys. The length stays the same,
     * so characters are equally fast in the world in all directions, and up on the screen they only look slower.
     */
    fun onGround(direction: Offset): Offset =
        Offset(cos * direction.x + sin * direction.y, cos * direction.y - sin * direction.x)

    /** How near to the viewer a place in the world is, for sortedByDepth. Larger is nearer. */
    fun depthOf(x: Float, y: Float): Float = sin * x + cos * y

    /** The view of a character that looks in [direction] in the world. */
    fun viewOf(direction: DirectionWay): DirectionWay = views[direction.ordinal]

    internal fun screenX(x: Float, y: Float): Float = cos * x - sin * y

    companion object {
        // The tables come first: the projections below already need them.
        private val DIAGONAL = sqrt(.5f)

        /** Exact values, so that tiles seen from above stay on whole pixels. */
        private val COS = floatArrayOf(1f, DIAGONAL, 0f, -DIAGONAL, -1f, -DIAGONAL, 0f, DIAGONAL)

        private val CLOCKWISE = listOf(
            DirectionWay.RIGHT, DirectionWay.DOWN_RIGHT, DirectionWay.DOWN, DirectionWay.DOWN_LEFT,
            DirectionWay.LEFT, DirectionWay.TOP_LEFT, DirectionWay.TOP, DirectionWay.TOP_RIGHT
        )

        /** Square tiles seen straight from above. */
        val TOP_DOWN = Projection()

        /** Diamonds twice as wide as they are high. */
        val ISOMETRIC = Projection(turn = 1, squash = .5f)
    }
}
