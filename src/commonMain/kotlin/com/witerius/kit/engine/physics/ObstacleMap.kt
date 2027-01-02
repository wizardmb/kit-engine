package com.witerius.kit.engine.physics

import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.movement.Mobility
import com.witerius.kit.engine.movement.MovementType
import com.witerius.kit.engine.movement.bits
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * A circle on the ground that not everybody can enter, for example the trunk of a tree.
 * An [item] of another shape takes several circles.
 *
 * @param passableFor who is not stopped by it: a character passes if at least one of its [Mobility.lasting] ways is here
 */
class Obstacle<out T>(val item: T, val x: Float, val y: Float, val radius: Float, passableFor: Set<MovementType>) {
    init {
        require(x.isFinite() && y.isFinite() && radius.isFinite() && radius > 0f)
    }

    private val openFor = passableFor.bits

    fun blocks(mobility: Mobility): Boolean = openFor and mobility.lastingBits == 0
}

/**
 * Keeps characters out of [obstacles]. Unlike CollisionSystem it is not soft: nobody squeezes through a wall,
 * however fast they walk or strongly they are pushed.
 *
 * It never changes, so many threads may use it at once. When an obstacle moves, make a new map.
 *
 * @param maxRadius of the largest character
 */
class ObstacleMap<T>(private val obstacles: List<Obstacle<T>>, private val maxRadius: Float) {

    /** Where to shift a character, in tiles, and the obstacle it has entered the deepest. */
    class Push<out T>(val dx: Float, val dy: Float, val obstacle: Obstacle<T>)

    private val left: Int
    private val top: Int
    private val columns: Int
    private val rows: Int

    /** Cell c holds the obstacles cellItems[cellStart[c]] until cellItems[cellStart[c + 1]]: all that reach a character in it. */
    private val cellStart: IntArray
    private val cellItems: IntArray

    init {
        require(maxRadius >= 0f)
        left = obstacles.minOfOrNull { cell(it.x - reach(it)) } ?: 0
        top = obstacles.minOfOrNull { cell(it.y - reach(it)) } ?: 0
        columns = (obstacles.maxOfOrNull { cell(it.x + reach(it)) } ?: -1) - left + 1
        rows = (obstacles.maxOfOrNull { cell(it.y + reach(it)) } ?: -1) - top + 1
        cellStart = IntArray(columns * rows + 1)
        forEachCell { cell, _ -> cellStart[cell]++ }
        // Each start is first the end of its cell, then moves back to the start.
        for (i in 1..cellStart.lastIndex) cellStart[i] += cellStart[i - 1]
        cellItems = IntArray(cellStart.last())
        forEachCell { cell, index -> cellItems[--cellStart[cell]] = index }
    }

    private fun reach(obstacle: Obstacle<T>) = obstacle.radius + maxRadius

    private inline fun forEachCell(visit: (cell: Int, index: Int) -> Unit) {
        for (index in obstacles.indices) {
            val obstacle = obstacles[index]
            val reach = reach(obstacle)
            for (y in cell(obstacle.y - reach)..cell(obstacle.y + reach))
                for (x in cell(obstacle.x - reach)..cell(obstacle.x + reach)) visit((y - top) * columns + x - left, index)
        }
    }

    /** All circles of [item]. */
    fun of(item: Any?): List<Obstacle<T>> = obstacles.filter { it.item === item }

    /**
     * How to get a character out of everything it has entered by the shortest way, or null if it is free.
     * Between obstacles that are too close to each other it may stay a little inside.
     *
     * @param except obstacles of this item do not count
     */
    fun pushOut(position: WorldPosition, radius: Float, mobility: Mobility, except: Any? = null): Push<T>? {
        require(radius <= maxRadius)
        var x = position.x
        var y = position.y
        var deepest: Obstacle<T>? = null
        var depth = 0f
        // Leaving one obstacle may lead into another.
        for (round in 1..ROUNDS) {
            val column = cell(x) - left
            val row = cell(y) - top
            if (column !in 0..<columns || row !in 0..<rows) break
            val cell = row * columns + column
            var isFree = true
            for (i in cellStart[cell]..<cellStart[cell + 1]) {
                val obstacle = obstacles[cellItems[i]]
                val dx = x - obstacle.x
                val dy = y - obstacle.y
                val touching = radius + obstacle.radius
                val squared = dx * dx + dy * dy
                if (squared >= touching * touching || !obstacle.blocks(mobility) || except != null && obstacle.item === except) continue
                val distance = sqrt(squared)
                val overlap = touching - distance
                // A hair more than needed, otherwise rounding leaves it inside.
                if (distance > MIN_DISTANCE) {
                    x += dx / distance * (overlap + GAP)
                    y += dy / distance * (overlap + GAP)
                } else x += overlap + GAP
                isFree = false
                if (overlap > depth) {
                    depth = overlap
                    deepest = obstacle
                }
            }
            if (isFree) break
        }
        return deepest?.let { Push(x - position.x, y - position.y, it) }
    }

    private fun cell(value: Float) = floor(value / CELL).toInt()

    private companion object {
        /** In tiles. */
        const val CELL = 4f
        const val ROUNDS = 4
        const val MIN_DISTANCE = 1e-4f
        const val GAP = 1e-4f
    }
}
