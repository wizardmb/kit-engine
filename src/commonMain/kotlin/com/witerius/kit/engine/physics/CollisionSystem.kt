package com.witerius.kit.engine.physics

import com.witerius.kit.engine.core.mapChunks
import com.witerius.kit.engine.core.runParallel
import com.witerius.kit.engine.entities.Positionable
import com.witerius.kit.engine.movement.MovementType
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A circle on the ground taking part in collisions. Create it once per item and keep it.
 *
 * @param movement how the item usually moves: [PhysicalObject.passability] of others decides if it can pass them
 */
class CollisionBody<T : Positionable>(
    val item: T,
    val radius: Float,
    physical: PhysicalObject,
    movement: MovementType
) {
    init {
        require(radius.isFinite() && radius > 0f)
        require(physical.mass > 0f)
    }

    internal val inverseMass = if (physical.isMovable) 1f / physical.mass else 0f
    internal val moves = movement.bit
    internal val passableFor = physical.passability.types.fold(0) { bits, type -> bits or type.bit }

    /** True if the two never push each other, like a flyer and a walker. */
    fun passes(other: CollisionBody<*>): Boolean =
        moves and other.passableFor != 0 || other.moves and passableFor != 0

    private val MovementType.bit get() = 1 shl ordinal
}

/**
 * Softly pushes overlapping bodies apart. Call [update] after everything has moved.
 *
 * Overlap is not forbidden: it shrinks over several frames, so bodies squeeze past each other without jerks.
 * The lighter body of a pair yields more. Bodies pass through each other if the movement type of either one
 * is allowed by the passability of the other, so flyers do not touch walkers.
 *
 * Built for tens of thousands of moving bodies: the work arrays are reused, and a pair is found by its larger body,
 * so one giant does not slow down the search for everybody else.
 *
 * Call it from one thread. Big crowds are shared among several threads inside, and the result does not depend on
 * how many there are. Positions are read on those threads, but [Push] is always called on the calling one.
 *
 * @param stiffness how quickly overlap disappears, per second
 * @param maxSpeed the fastest a body can be pushed, in tiles per second
 */
class CollisionSystem<T : Positionable>(
    private val stiffness: Float = 20f,
    private val maxSpeed: Float = 3f
) {
    /** Must move the item by the given offset in tiles. A plain lambda type would box both numbers on every call. */
    fun interface Push<T> {
        fun push(item: T, dx: Float, dy: Float)
    }

    init {
        require(stiffness > 0f && maxSpeed > 0f)
    }

    // Bodies of the current step. A slot is a place in the order of grid buckets.
    private var slotOf = IntArray(0)
    private var startX = FloatArray(0)
    private var startY = FloatArray(0)

    /** X, y, radius and inverse mass of every slot. Kept together because checking a pair needs most of them. */
    private var state = FloatArray(0)
    private var cellY = IntArray(0)
    private var moves = IntArray(0)
    private var passableFor = IntArray(0)

    /** Bucket b holds the slots from bucketStart[b] until bucketStart[b + 1]. */
    private var bucketStart = IntArray(0)

    /**
     * How far apart the buckets of neighbouring rows are. The golden section of the table spreads rows evenly:
     * with a fixed step, rows of some table sizes fall on top of each other and the search slows down fivefold.
     */
    private var rowStep = 1

    /** Slots sorted by bands of rows, to handle bands far from each other at the same time. Same layout as the buckets. */
    private var bandSlots = IntArray(0)
    private val bandStart = IntArray(MAX_BANDS + 1)

    /** Parts [bodies], each listed once. For a huge crowd pass only those on the screen and somewhat around it. */
    fun update(deltaTime: Float, bodies: List<CollisionBody<T>>, push: Push<T>) {
        if (bodies.size < 2 || deltaTime <= 0f) return
        // Cells fit an average body. Smaller ones would mean more lookups, larger ones more candidates.
        var radiusSum = 0.0
        for (body in bodies) radiusSum += body.radius
        val cellSize = (radiusSum / bodies.size * 2).toFloat()
        fillGrid(bodies, cellSize)
        val maxShift = maxSpeed * deltaTime
        val strength = 1f - exp(-stiffness * deltaTime)
        if (bodies.size < PARALLEL_FROM || !separateInBands(bodies, cellSize, strength, maxShift)) {
            for (slot in bodies.indices) separate(slot, bodies.size, cellSize, strength, maxShift, Int.MIN_VALUE, Int.MAX_VALUE)
        }
        report(bodies, maxShift, push)
    }

    private fun fillGrid(bodies: List<CollisionBody<T>>, cellSize: Float) {
        val count = bodies.size
        if (slotOf.size < count) allocate(count)
        bucketStart.fill(0)
        // Objects are scattered over memory, so reading them takes longer than all the counting.
        mapChunks(count, BODIES_PER_CHUNK) { from, until ->
            for (i in from until until) {
                val position = bodies[i].item.position
                startX[i] = position.x
                startY[i] = position.y
                slotOf[i] = bucket(cell(position.x, cellSize), cell(position.y, cellSize))
            }
        }
        for (i in 0 until count) bucketStart[slotOf[i]]++
        // Counting sort: each start is first the end of its bucket, then moves back to the start.
        var end = 0
        for (bucket in bucketStart.indices) {
            end += bucketStart[bucket]
            bucketStart[bucket] = end
        }
        for (i in count - 1 downTo 0) slotOf[i] = --bucketStart[slotOf[i]]
        mapChunks(count, BODIES_PER_CHUNK) { from, until ->
            for (i in from until until) {
                val body = bodies[i]
                val slot = slotOf[i]
                val at = slot * STRIDE
                state[at] = startX[i]
                state[at + 1] = startY[i]
                state[at + 2] = body.radius
                state[at + 3] = body.inverseMass
                cellY[slot] = cell(startY[i], cellSize)
                moves[slot] = body.moves
                passableFor[slot] = body.passableFor
            }
        }
    }

    /**
     * Cuts the ground into bands of rows and handles every other band at the same time, then the rest.
     * A band is at least twice as high as anybody in it can reach, so two threads never touch the same body.
     * Returns false if there are too few bands for that, for example because of a giant.
     */
    private fun separateInBands(
        bodies: List<CollisionBody<T>>, cellSize: Float, strength: Float, maxShift: Float
    ): Boolean {
        val count = bodies.size
        var firstRow = Int.MAX_VALUE
        var lastRow = Int.MIN_VALUE
        var maxRadius = 0f
        for (slot in 0 until count) {
            val row = cellY[slot]
            if (row < firstRow) firstRow = row
            if (row > lastRow) lastRow = row
            maxRadius = maxOf(maxRadius, state[slot * STRIDE + 2])
        }
        val rows = lastRow.toLong() - firstRow + 1
        // One more row, because earlier partners may have pushed a body out of its own.
        val reach = ceil(maxRadius * 2f / cellSize).toLong() + 1
        val height = maxOf(reach * 2, (rows + MAX_BANDS - 1) / MAX_BANDS)
        val bands = ((rows + height - 1) / height).toInt()
        if (bands < MIN_BANDS) return false

        bandStart.fill(0)
        fun bandOf(slot: Int) = ((cellY[slot].toLong() - firstRow) / height).toInt()
        for (slot in 0 until count) bandStart[bandOf(slot)]++
        var end = 0
        for (band in bandStart.indices) {
            end += bandStart[band]
            bandStart[band] = end
        }
        for (slot in count - 1 downTo 0) bandSlots[--bandStart[bandOf(slot)]] = slot

        for (parity in 0..1) runParallel((bands + 1 - parity) / 2) { pair ->
            val band = pair * 2 + parity
            val top = firstRow + band * height
            val minRow = (top - reach).coerceAtLeast(Int.MIN_VALUE.toLong()).toInt()
            val maxRow = (top + height - 1 + reach).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            for (i in bandStart[band] until bandStart[band + 1]) {
                separate(bandSlots[i], count, cellSize, strength, maxShift, minRow, maxRow)
            }
        }
        return true
    }

    /** Parts [a] from its partners in the rows from [minRow] to [maxRow]. */
    private fun separate(
        a: Int, count: Int, cellSize: Float, strength: Float, maxShift: Float, minRow: Int, maxRow: Int
    ) {
        val mask = bucketStart.size - 2
        val x = state[a * STRIDE]
        val y = state[a * STRIDE + 1]
        // Partners are not larger, so this reaches all of them.
        val reach = state[a * STRIDE + 2] * 2f
        val x0 = cell(x - reach, cellSize)
        val columns = cell(x + reach, cellSize) - x0
        val y0 = maxOf(cell(y - reach, cellSize), minRow)
        val y1 = minOf(cell(y + reach, cellSize), maxRow)
        if ((columns + 1.0) * (y1.toDouble() - y0 + 1) >= count) {
            for (b in 0 until count) {
                val row = cellY[b]
                if (row in minRow..maxRow) separateFrom(a, b, b + 1, row, strength, maxShift)
            }
            return
        }
        for (row in y0..y1) {
            // Cells of a row are in consecutive buckets, so the whole row is one or two ranges of slots.
            val first = bucket(x0, row)
            val last = first + columns
            separateFrom(a, bucketStart[first], bucketStart[minOf(last, mask) + 1], row, strength, maxShift)
            if (last > mask) separateFrom(a, 0, bucketStart[last - mask], row, strength, maxShift)
        }
    }

    /**
     * Parts [a] from its partners in the slots [from] until [to]. A bucket may also hold cells of other rows:
     * only those of [row] count, otherwise a pair could be handled twice. Another thread may be moving the others
     * right now, which does no harm: whatever is read about them is thrown away.
     */
    private fun separateFrom(a: Int, from: Int, to: Int, row: Int, strength: Float, maxShift: Float) {
        val state = state
        val x = state[a * STRIDE]
        val y = state[a * STRIDE + 1]
        val radius = state[a * STRIDE + 2]
        for (b in from until to) {
            val dx = state[b * STRIDE] - x
            val dy = state[b * STRIDE + 1] - y
            val touching = radius + state[b * STRIDE + 2]
            if (dx * dx + dy * dy < touching * touching && cellY[b] == row) {
                separatePair(a, b, strength, maxShift)
            }
        }
    }

    /** Does nothing unless [a] is the larger of the two, otherwise every pair would be handled twice. */
    private fun separatePair(a: Int, b: Int, strength: Float, maxShift: Float) {
        val atA = a * STRIDE
        val atB = b * STRIDE
        val radiusA = state[atA + 2]
        val radiusB = state[atB + 2]
        if (radiusB > radiusA || (radiusB == radiusA && b <= a)) return
        if (moves[a] and passableFor[b] != 0 || moves[b] and passableFor[a] != 0) return
        val inverseA = state[atA + 3]
        val inverseB = state[atB + 3]
        if (inverseA + inverseB == 0f) return
        // Read again: earlier partners may have moved a.
        var dx = state[atB] - state[atA]
        var dy = state[atB + 1] - state[atA + 1]
        val distance = sqrt(dx * dx + dy * dy)
        val overlap = radiusA + radiusB - distance
        if (overlap <= 0f) return
        if (distance > MIN_DISTANCE) {
            dx /= distance
            dy /= distance
        } else {
            // Same place: any direction will do, but a crowd spawned at one point must not part along one line.
            val angle = (a + b) * GOLDEN_ANGLE
            dx = cos(angle)
            dy = sin(angle)
        }
        // Limited here as well as in report, otherwise only the lighter body would hit the limit
        // and the heavier one would yield too much.
        val shift = minOf(overlap * strength, maxShift) / (inverseA + inverseB)
        // Later pairs see the new places at once. This settles a dense crowd without shaking.
        state[atA] -= dx * shift * inverseA
        state[atA + 1] -= dy * shift * inverseA
        state[atB] += dx * shift * inverseB
        state[atB + 1] += dy * shift * inverseB
    }

    private fun report(bodies: List<CollisionBody<T>>, maxShift: Float, push: Push<T>) {
        for (i in bodies.indices) {
            val at = slotOf[i] * STRIDE
            val dx = state[at] - startX[i]
            val dy = state[at + 1] - startY[i]
            val squared = dx * dx + dy * dy
            if (squared < MIN_SHIFT * MIN_SHIFT) continue
            val scale = if (squared > maxShift * maxShift) maxShift / sqrt(squared) else 1f
            push.push(bodies[i].item, dx * scale, dy * scale)
        }
    }

    private fun allocate(count: Int) {
        val capacity = maxOf(count, slotOf.size * 2, 16)
        slotOf = IntArray(capacity)
        startX = FloatArray(capacity)
        startY = FloatArray(capacity)
        state = FloatArray(capacity * STRIDE)
        cellY = IntArray(capacity)
        moves = IntArray(capacity)
        passableFor = IntArray(capacity)
        bandSlots = IntArray(capacity)
        // A power of two, so that the bucket is a mask, and one more element for the end of the last bucket.
        val buckets = (capacity * 2 - 1).takeHighestOneBit() * 2
        bucketStart = IntArray(buckets + 1)
        rowStep = (buckets * 0.618034).toInt() or 1
    }

    private fun cell(value: Float, cellSize: Float) = floor(value / cellSize).toInt()

    /** Cells of a row get consecutive buckets, wrapping around at the end. */
    private fun bucket(cellX: Int, cellY: Int) = (cellX + cellY * rowStep) and (bucketStart.size - 2)

    private companion object {
        const val STRIDE = 4

        /** Smaller crowds are parted on one thread: sharing the work would take as long as the work. */
        const val PARALLEL_FROM = 1000
        const val BODIES_PER_CHUNK = 512
        const val MIN_BANDS = 4
        const val MAX_BANDS = 32

        const val MIN_DISTANCE = 1e-4f

        /** Smaller shifts are invisible. Skipping them lets a resting crowd settle. */
        const val MIN_SHIFT = 1e-4f
        val GOLDEN_ANGLE = (PI * (3 - sqrt(5.0))).toFloat()
    }
}
