package com.witerius.kit.engine.physics

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.core.mapChunks
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.movement.Mobility
import com.witerius.kit.engine.movement.MovementType
import com.witerius.kit.engine.movement.bits
import com.witerius.kit.engine.pathfinding.PathGround
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Land that not everybody can enter, for example a sea. It covers the whole world and repeats every [side] tiles.
 * For single things on the ground use [ObstacleMap].
 *
 * Nobody can walk in, but whoever is already inside can move freely and leave.
 * It never changes, so many threads may use it at once.
 *
 * @param passableFor who can be at this point: a character passes if at least one of its [Mobility.lasting] ways is here.
 * Called from several threads, for a start once for every tile
 */
class LandMap(private val side: Int, private val passableFor: (x: Float, y: Float) -> Set<MovementType>) {

    /** Ways that are open at all corners of a tile. [MIXED] if the corners differ, so a border goes through it. */
    private val tiles = ByteArray(side * side)

    init {
        require(side > 0)
        val corners = ByteArray(side * side)
        mapChunks(side, 8) { from, until ->
            for (y in from..<until) for (x in 0..<side) corners[y * side + x] = passableFor(x.toFloat(), y.toFloat()).bits.toByte()
        }
        for (y in 0..<side) for (x in 0..<side) {
            val right = if (x + 1 == side) 0 else x + 1
            val below = if (y + 1 == side) 0 else y + 1
            val a = corners[y * side + x].toInt()
            val b = corners[y * side + right].toInt()
            val c = corners[below * side + x].toInt()
            val d = corners[below * side + right].toInt()
            tiles[y * side + x] = (a and b and c and d or if (a == b && a == c && a == d) 0 else MIXED).toByte()
        }
    }

    private fun tileAt(x: Int, y: Int) = tiles[y.mod(side) * side + x.mod(side)].toInt()

    fun isOpen(x: Float, y: Float, mobility: Mobility): Boolean {
        val tile = tileAt(floor(x).toInt(), floor(y).toInt())
        return tile and mobility.lastingBits != 0 || tile and MIXED != 0 && passableFor(x, y).bits and mobility.lastingBits != 0
    }

    /**
     * Where a character gets that tried to go [from] one point [to] another. At a border it slides along it or stays.
     * Returns null if nothing stops it.
     */
    fun stop(from: WorldPosition, to: WorldPosition, mobility: Mobility): WorldPosition? {
        if (isOpen(to.x, to.y, mobility) || !isOpen(from.x, from.y, mobility)) return null
        val way = Offset(to.x - from.x, to.y - from.y)
        for (turn in TURNS) {
            val x = from.x + (way.x * turn.x - way.y * turn.y) * turn.x
            val y = from.y + (way.x * turn.y + way.y * turn.x) * turn.x
            if (isOpen(x, y, mobility)) return WorldPosition(x, y)
        }
        return from
    }

    /**
     * For a search for a path that starts at [from]. Closes every tile that is not completely open.
     * From the inside the closed land is only hard to walk, otherwise there would be no way out.
     */
    fun groundFor(from: WorldPosition, mobility: Mobility): PathGround {
        val closed = if (isOpen(from.x, from.y, mobility)) PathGround.IMPASSABLE else INSIDE_COST
        return PathGround { x, y -> if (tileAt(x, y) and mobility.lastingBits != 0) PathGround.FREE else closed }
    }

    private companion object {
        const val MIXED = 1 shl 6
        const val INSIDE_COST = 5f

        /** Cosine and sine of the angles to slide at, from the smallest. */
        val TURNS = (1..8).flatMap { step ->
            val angle = (step * PI / 18).toFloat()
            listOf(Offset(cos(angle), sin(angle)), Offset(cos(angle), -sin(angle)))
        }
    }
}
