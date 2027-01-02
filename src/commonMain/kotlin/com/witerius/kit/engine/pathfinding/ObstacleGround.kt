package com.witerius.kit.engine.pathfinding

import com.witerius.kit.engine.movement.Mobility
import com.witerius.kit.engine.physics.Obstacle
import kotlin.math.ceil
import kotlin.math.floor

/**
 * [land] with obstacles on it. Tiles where the character cannot stand are closed.
 *
 * Asks for obstacles only where the search comes, one square block of tiles after another, and remembers them.
 * So make a new one for every search.
 *
 * @param radius of the character
 * @param obstaclesIn all obstacles whose circles touch the rectangle, others do no harm
 */
class ObstacleGround(
    private val radius: Float,
    private val mobility: Mobility,
    private val land: PathGround = PathGround.Open,
    private val obstaclesIn: (left: Float, top: Float, right: Float, bottom: Float) -> List<Obstacle<*>>
) : PathGround {
    private val blocks = HashMap<Long, BooleanArray>()

    override fun costAt(x: Int, y: Int): Float {
        val blockX = x.floorDiv(SIDE)
        val blockY = y.floorDiv(SIDE)
        val closed = blocks.getOrPut(tileKey(blockX, blockY)) { closedIn(blockX * SIDE, blockY * SIDE) }
        return if (closed[y.mod(SIDE) * SIDE + x.mod(SIDE)]) PathGround.IMPASSABLE else land.costAt(x, y)
    }

    private fun closedIn(left: Int, top: Int): BooleanArray {
        val closed = BooleanArray(SIDE * SIDE)
        for (obstacle in obstaclesIn(left - radius, top - radius, left + SIDE + radius, top + SIDE + radius)) {
            if (!obstacle.blocks(mobility)) continue
            fun close(x: Int, y: Int) {
                if (x in left..<left + SIDE && y in top..<top + SIDE) closed[(y - top) * SIDE + x - left] = true
            }
            // Even a tiny one closes its own tile: a way straight through its center would never slide off it.
            close(floor(obstacle.x).toInt(), floor(obstacle.y).toInt())
            val reach = obstacle.radius + radius
            for (y in ceil(obstacle.y - reach - .5f).toInt()..floor(obstacle.y + reach - .5f).toInt())
                for (x in ceil(obstacle.x - reach - .5f).toInt()..floor(obstacle.x + reach - .5f).toInt()) {
                    val dx = x + .5f - obstacle.x
                    val dy = y + .5f - obstacle.y
                    if (dx * dx + dy * dy < reach * reach) close(x, y)
                }
        }
        return closed
    }

    private companion object {
        const val SIDE = 16
    }
}
