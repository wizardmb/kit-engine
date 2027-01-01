package com.witerius.kit.engine.pathfinding

import com.witerius.kit.engine.math.WorldPosition
import kotlin.math.ceil
import kotlin.math.floor

/** How hard it is to walk over each tile. Tile (x, y) covers the world from x to x + 1 and from y to y + 1. */
fun interface PathGround {
    /** 1 for free ground, more for tiles worth avoiding, [IMPASSABLE] if there is no way through. Never less than 1. */
    fun costAt(x: Int, y: Int): Float

    companion object {
        const val FREE = 1f
        const val IMPASSABLE = Float.POSITIVE_INFINITY

        /** Free everywhere. */
        val Open = PathGround { _, _ -> FREE }
    }
}

/**
 * [land] with bodies standing on it. They can be pushed aside, so their tiles are only [cost] times harder to walk:
 * a path goes around a few characters, but still leads through a crowd that has no gaps.
 */
class CrowdedGround(
    private val land: PathGround = PathGround.Open,
    private val cost: Float = 5f
) : PathGround {
    init {
        require(cost >= 1f)
    }

    private val crowded = HashSet<Long>()

    /** @param radius how close the center of the walker may come, usually the sum of both radii */
    fun add(center: WorldPosition, radius: Float) {
        for (y in ceil(center.y - radius - .5f).toInt()..floor(center.y + radius - .5f).toInt()) {
            for (x in ceil(center.x - radius - .5f).toInt()..floor(center.x + radius - .5f).toInt()) {
                val dx = x + .5f - center.x
                val dy = y + .5f - center.y
                if (dx * dx + dy * dy < radius * radius) crowded.add(tileKey(x, y))
            }
        }
    }

    override fun costAt(x: Int, y: Int): Float {
        val own = land.costAt(x, y)
        return if (tileKey(x, y) in crowded) own * cost else own
    }
}

internal fun tileKey(x: Int, y: Int): Long = (x.toLong() shl 32) or (y.toLong() and 0xFFFFFFFFL)
