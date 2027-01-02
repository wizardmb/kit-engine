package com.witerius.kit.engine.fog

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.witerius.kit.engine.math.WorldPosition
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * What the player has seen of a closed world that repeats every [side] tiles, and what the player sees now.
 * Places never seen are black. Those seen before are dimmed, and characters there are hidden.
 *
 * Return it from GameWorld.fog, and BaseGameField does the rest. Use it only on the thread of the interface.
 * Reading it while drawing makes the canvas redraw when something changes.
 *
 * @param sight how far every eye sees, in tiles
 */
class FogOfWar(val side: Int, val sight: Float) {
    init {
        require(side > 0) { "The world needs at least one tile" }
        require(sight.isFinite() && sight > 0f) { "Sight must be above 0, not $sight" }
    }

    /** From 0, never seen, to 255. Values between them are only at edges, so that the edges are soft. */
    private val explored = ByteArray(side * side)

    /** Coordinates x and y of every eye in turn. */
    private var eyes = FloatArray(0)

    /** Changes together with anything that is drawn. */
    internal var revision by mutableIntStateOf(0)
        private set

    /** Moves the eyes to [from] and remembers what they see there. Cheap if nobody has moved. */
    fun look(from: List<WorldPosition>) {
        if (from.size * 2 == eyes.size && from.indices.all { eyes[it * 2] == from[it].x && eyes[it * 2 + 1] == from[it].y }) return
        eyes = FloatArray(from.size * 2) { if (it % 2 == 0) from[it / 2].x else from[it / 2].y }
        for (at in from) explore(at)
        revision++
    }

    /** The player sees this place now. */
    fun isVisible(at: WorldPosition): Boolean {
        revision
        for (i in eyes.indices step 2) {
            val dx = shortest(at.x - eyes[i])
            val dy = shortest(at.y - eyes[i + 1])
            if (dx * dx + dy * dy <= sight * sight) return true
        }
        return false
    }

    /** The player sees this place now or has seen it before. */
    fun isExplored(at: WorldPosition): Boolean = amountAt(at) >= HALF

    /** Not completely black. */
    internal fun isNoticed(at: WorldPosition): Boolean = amountAt(at) > 0

    private fun amountAt(at: WorldPosition): Int {
        revision
        return explored[floor(at.y).toInt().mod(side) * side + floor(at.x).toInt().mod(side)].toInt() and 0xFF
    }

    /** Everything explored in a compact form, for saves. */
    fun toBytes(): ByteArray {
        val bytes = ArrayList<Byte>()
        fun write(number: Int) {
            var rest = number
            while (rest >= 0x80) {
                bytes.add((rest and 0x7F or 0x80).toByte())
                rest = rest ushr 7
            }
            bytes.add(rest.toByte())
        }
        write(side)
        // Lengths of unexplored and explored runs in turn.
        var isOn = false
        var length = 0
        for (amount in explored) {
            if ((amount.toInt() and 0xFF >= HALF) != isOn) {
                write(length)
                isOn = !isOn
                length = 0
            }
            length++
        }
        write(length)
        return bytes.toByteArray()
    }

    /**
     * Brings back what [toBytes] has given, instead of everything explored now.
     * Returns false and changes nothing if the bytes are damaged or the world had another size.
     */
    fun restore(bytes: ByteArray): Boolean {
        var at = 0
        fun read(): Int? {
            var number = 0
            for (shift in 0..28 step 7) {
                val byte = bytes.getOrNull(at++)?.toInt() ?: return null
                number = number or (byte and 0x7F shl shift)
                if (byte and 0x80 == 0) return number
            }
            return null
        }
        if (read() != side) return false
        val restored = ByteArray(explored.size)
        var filled = 0
        var isOn = false
        while (at < bytes.size) {
            val length = read() ?: return false
            if (length < 0 || length > restored.size - filled) return false
            if (isOn) restored.fill(SEEN, filled, filled + length)
            filled += length
            isOn = !isOn
        }
        if (filled != restored.size) return false
        restored.copyInto(explored)
        for (i in eyes.indices step 2) explore(WorldPosition(eyes[i], eyes[i + 1]))
        revision++
        return true
    }

    private fun explore(at: WorldPosition) {
        // In a world smaller than the sight every tile is counted once.
        val reach = minOf(sight + EDGE, side / 2f)
        for (y in floor(at.y - reach).toInt()..floor(at.y + reach).toInt()) {
            val row = y.mod(side) * side
            for (x in floor(at.x - reach).toInt()..floor(at.x + reach).toInt()) {
                val seen = (255 * clarity(x + .5f - at.x, y + .5f - at.y)).roundToInt()
                val index = row + x.mod(side)
                if (seen > explored[index].toInt() and 0xFF) explored[index] = seen.toByte()
            }
        }
    }

    /** From 1, in full sight, to 0. It is a half exactly at the distance of the sight. */
    private fun clarity(dx: Float, dy: Float): Float {
        val distance = dx * dx + dy * dy
        if (distance >= (sight + EDGE) * (sight + EDGE)) return 0f
        val share = ((sight + EDGE - sqrt(distance)) / (2 * EDGE)).coerceAtMost(1f)
        return share * share * (3 - 2 * share)
    }

    /** The way to the nearest copy of a place. */
    private fun shortest(way: Float): Float = way - side * floor(way / side + .5f)

    /**
     * Writes how dark the fog is, from 0 to 1, into [into] in rows of [width]. Every value is for a square of [step] tiles,
     * and the first one has its corner in [left], [top].
     */
    internal fun darkness(into: FloatArray, left: Int, top: Int, width: Int, height: Int, step: Int) {
        val columns = IntArray(width) { (left + it * step + step / 2).mod(side) }
        for (j in 0..<height) {
            val row = (top + j * step + step / 2).mod(side) * side
            for (i in 0..<width) into[j * width + i] = 1f - (explored[row + columns[i]].toInt() and 0xFF) * (CLEARED / 255f)
        }
        val reach = sight + EDGE
        for (e in eyes.indices step 2) copies(eyes[e + 1], top, height * step, reach) { eyeY ->
            copies(eyes[e], left, width * step, reach) { eyeX ->
                val firstColumn = floor((eyeX - reach - left) / step).toInt().coerceAtLeast(0)
                val lastColumn = floor((eyeX + reach - left) / step).toInt().coerceAtMost(width - 1)
                val firstRow = floor((eyeY - reach - top) / step).toInt().coerceAtLeast(0)
                val lastRow = floor((eyeY + reach - top) / step).toInt().coerceAtMost(height - 1)
                for (j in firstRow..lastRow) for (i in firstColumn..lastColumn) {
                    into[j * width + i] *= 1f - clarity(left + (i + .5f) * step - eyeX, top + (j + .5f) * step - eyeY)
                }
            }
        }
    }

    /** All copies of [at] in the closed world that are not farther than [reach] from the stretch of [length] tiles. */
    private inline fun copies(at: Float, start: Int, length: Int, reach: Float, visit: (Float) -> Unit) {
        val first = ceil((start - reach - at) / side).toInt()
        val last = floor((start + length + reach - at) / side).toInt()
        for (k in first..last) visit(at + k * side)
    }

    private companion object {
        /** Tiles on each side of the edge of the sight where the fog gets thicker. */
        const val EDGE = 1.5f

        /** How much of the fog goes away for good. The rest comes back when nobody looks. */
        const val CLEARED = .5f
        const val HALF = 128
        const val SEEN: Byte = -1
    }
}
