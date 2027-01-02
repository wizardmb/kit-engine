package com.witerius.kit.engine.generation

import kotlin.math.floor

/** A random number from 0 to 1, always the same one for the same arguments. */
internal fun hash(x: Int, y: Int, seed: Int): Float {
    var n = 374761393 * x + 668265263 * y + 1442695041 * seed
    n = (n xor (n ushr 13)) * 1274126177
    return ((n xor (n ushr 16)) ushr 8) / 16777216f
}

/**
 * Turns the seed of a world into a number to add to all seeds of its noise. Close seeds give numbers that are far apart,
 * so worlds made one after another have nothing in common. 0 stays 0.
 */
fun saltOf(seed: Long): Int {
    var n = seed
    n = (n xor (n ushr 33)) * -0xae502812aa7333L
    n = (n xor (n ushr 33)) * -0x3b314601e57a13adL
    return (n xor (n ushr 33)).toInt()
}

/**
 * Smooth noise from 0 to 1 that repeats every [period] tiles, for a planet without edges.
 * It never changes, so many threads may use it at once.
 *
 * @param cell size of the spots in tiles. It must divide [period], otherwise there would be a seam
 */
class PeriodicNoise(private val seed: Int, private val period: Int, private val cell: Int) {
    init {
        require(cell > 0 && period > 0 && period % cell == 0) { "Spots of $cell tiles do not fit into $period tiles" }
    }

    fun noise(x: Float, y: Float): Float {
        val count = period / cell
        val i = floor(x / cell).toInt()
        val j = floor(y / cell).toInt()
        val u = smooth(x / cell - i)
        val v = smooth(y / cell - j)
        fun corner(column: Int, row: Int) = hash(column.mod(count), row.mod(count), seed)
        val above = corner(i, j).let { it + (corner(i + 1, j) - it) * u }
        val below = corner(i, j + 1).let { it + (corner(i + 1, j + 1) - it) * u }
        return above + (below - above) * v
    }

    private fun smooth(t: Float) = t * t * (3 - 2 * t)
}
