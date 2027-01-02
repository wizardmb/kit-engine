package com.witerius.kit.engine.fog

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.witerius.kit.engine.math.WorldPosition
import kotlin.math.abs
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
 * @param allies allied units lift the fog, see [FogRevealer]
 * @param buildings allied buildings lift the fog
 */
class FogOfWar(val side: Int, val sight: Float, val allies: Boolean = true, val buildings: Boolean = true) {
    constructor(side: Int, settings: FogSettings) : this(side, settings.sight.toFloat(), settings.allies, settings.buildings)

    init {
        require(side > 0) { "The world needs at least one tile" }
        require(sight.isFinite() && sight > 0f) { "Sight must be above 0, not $sight" }
    }

    /** From 0, never seen, to 255. Values between them are only at edges, so that the edges are soft. */
    private val explored = ByteArray(side * side)

    /** Coordinates x and y of every eye in turn. */
    private var eyes = FloatArray(0)

    // Eyes sorted into square cells not smaller than the sight, so that a place is compared only with the eyes around it.
    private val cells = (side / sight).toInt().coerceIn(1, 64)
    private val firstInCell = IntArray(cells * cells) { -1 }
    private var nextInCell = IntArray(0)

    // Much smaller squares, for which the answer is mostly the same everywhere inside: OUT, IN or, at the edge of the sight, PARTLY.
    private val patches = ceil(side / maxOf(3f, sight / 4)).toInt()
    private val patchSide = side.toFloat() / patches
    private val patchStates = ByteArray(patches * patches)

    /** Changes together with anything that is drawn. */
    internal var revision by mutableIntStateOf(0)
        private set

    /** Whether [revealer] lifts the fog now. */
    fun isLiftedBy(revealer: FogRevealer): Boolean = when (revealer.revealsAs) {
        FogRevealer.Kind.HERO -> true
        FogRevealer.Kind.ALLY -> allies
        FogRevealer.Kind.BUILDING -> buildings
        null -> false
    }

    /** Moves the eyes to [from] and remembers what they see there. Cheap for those who have not moved. */
    fun look(from: List<WorldPosition>) {
        val old = eyes
        fun isSame(i: Int) = i * 2 < old.size && old[i * 2] == from[i].x && old[i * 2 + 1] == from[i].y
        if (from.size * 2 == old.size && from.indices.all(::isSame)) return
        eyes = FloatArray(from.size * 2) { if (it % 2 == 0) from[it / 2].x else from[it / 2].y }
        for (i in from.indices) if (!isSame(i)) explore(from[i])
        sortEyes()
        revision++
    }

    private fun cellOf(at: Float, count: Int = cells) = (at.mod(side.toFloat()) * count / side).toInt().coerceAtMost(count - 1)

    private fun sortEyes() {
        firstInCell.fill(-1)
        if (nextInCell.size < eyes.size / 2) nextInCell = IntArray(eyes.size)
        for (i in 0..<eyes.size / 2) {
            val cell = cellOf(eyes[i * 2 + 1]) * cells + cellOf(eyes[i * 2])
            nextInCell[i] = firstInCell[cell]
            firstInCell[cell] = i
        }
        patchStates.fill(OUT)
        for (i in eyes.indices step 2) markPatches(eyes[i], eyes[i + 1])
    }

    private fun markPatches(eyeX: Float, eyeY: Float) {
        // Whoever is exactly at the edge is left to the exact check.
        val inner = (sight - .01f).coerceAtLeast(0f)
        val outer = sight + .01f
        fun patchesAround(eye: Float) = floor((eye - outer) / patchSide).toInt()..floor((eye + outer) / patchSide).toInt()
        for (row in patchesAround(eyeY)) {
            val top = row * patchSide - eyeY
            val nearY = maxOf(top, -top - patchSide, 0f)
            val farY = maxOf(abs(top), abs(top + patchSide))
            for (column in patchesAround(eyeX)) {
                val index = row.mod(patches) * patches + column.mod(patches)
                if (patchStates[index] == IN) continue
                val left = column * patchSide - eyeX
                val nearX = maxOf(left, -left - patchSide, 0f)
                val farX = maxOf(abs(left), abs(left + patchSide))
                if (farX * farX + farY * farY <= inner * inner) patchStates[index] = IN
                else if (nearX * nearX + nearY * nearY <= outer * outer) patchStates[index] = PARTLY
            }
        }
    }

    /** The player sees this place now. */
    fun isVisible(at: WorldPosition): Boolean {
        revision
        when (patchStates[cellOf(at.y, patches) * patches + cellOf(at.x, patches)]) {
            IN -> return true
            OUT -> return false
        }
        // With fewer than three cells in a row the neighbours on both sides are the same.
        val around = if (cells < 3) 0..<cells else -1..1
        val column = if (cells < 3) 0 else cellOf(at.x)
        val row = if (cells < 3) 0 else cellOf(at.y)
        for (j in around) for (i in around) {
            var eye = firstInCell[(row + j).mod(cells) * cells + (column + i).mod(cells)]
            while (eye >= 0) {
                val dx = shortest(at.x - eyes[eye * 2])
                val dy = shortest(at.y - eyes[eye * 2 + 1])
                if (dx * dx + dy * dy <= sight * sight) return true
                eye = nextInCell[eye]
            }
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
            val dy = y + .5f - at.y
            visitRow(at.x, dy, 1, floor(at.x - reach).toInt(), floor(at.x + reach).toInt(), full = { first, last ->
                val start = first.mod(side)
                val end = start + minOf(last - first + 1, side)
                explored.fill(SEEN, row + start, row + minOf(end, side))
                // The rest is over the edge of the world.
                if (end > side) explored.fill(SEEN, row, row + end - side)
            }) { x ->
                val index = row + x.mod(side)
                if (explored[index] != SEEN) {
                    val seen = (255 * clarity(x + .5f - at.x, dy)).roundToInt()
                    if (seen > explored[index].toInt() and 0xFF) explored[index] = seen.toByte()
                }
            }
        }
    }

    /**
     * Visits the squares of one row that an eye sees, [dy] tiles away from it. The row has squares from [first] to [last], [step] tiles each,
     * and the eye is at [center] of these squares. The ones in full sight come all at once: with hundreds of eyes that is many times faster.
     */
    private inline fun visitRow(center: Float, dy: Float, step: Int, first: Int, last: Int, full: (Int, Int) -> Unit, soft: (Int) -> Unit) {
        val outer = sight + EDGE
        if (abs(dy) >= outer) return
        val half = sqrt(outer * outer - dy * dy) / step
        val from = maxOf(first, ceil(center - half - .5f).toInt())
        val until = minOf(last, floor(center + half - .5f).toInt()) + 1
        var fullFrom = until
        var fullUntil = until
        val inner = sight - EDGE
        if (abs(dy) < inner) {
            val halfInner = sqrt(inner * inner - dy * dy) / step
            val start = maxOf(from, ceil(center - halfInner - .5f).toInt())
            val end = minOf(until, floor(center + halfInner - .5f).toInt() + 1)
            if (start < end) {
                fullFrom = start
                fullUntil = end
                full(start, end - 1)
            }
        }
        for (i in from..<fullFrom) soft(i)
        for (i in fullUntil..<until) soft(i)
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
                val firstRow = floor((eyeY - reach - top) / step).toInt().coerceAtLeast(0)
                val lastRow = floor((eyeY + reach - top) / step).toInt().coerceAtMost(height - 1)
                for (j in firstRow..lastRow) {
                    val row = j * width
                    val dy = top + (j + .5f) * step - eyeY
                    visitRow((eyeX - left) / step, dy, step, 0, width - 1, full = { first, last -> into.fill(0f, row + first, row + last + 1) }) { i ->
                        // Otherwise somebody else already sees it well.
                        if (into[row + i] != 0f) into[row + i] *= 1f - clarity(left + (i + .5f) * step - eyeX, dy)
                    }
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

        const val OUT: Byte = 0
        const val PARTLY: Byte = 1
        const val IN: Byte = 2
        const val SEEN: Byte = -1
    }
}
