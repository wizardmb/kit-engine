package com.witerius.kit.engine.spatial

import com.witerius.kit.engine.core.mapChunks
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.math.WorldPosition
import kotlin.math.floor

/**
 * Point index in world units. Items need stable equals/hashCode.
 * Use it from one thread: [updateAll] and [mapIn] share their work among several threads themselves.
 * Call upsert after moving an item. Results follow insertion order.
 * For objects with extent, expand the query and check the actual bounds afterwards.
 */
class SpatialGrid<T : Any>(
    val cellSize: Float,
    private val positionOf: (T) -> WorldPosition
) {
    init {
        require(cellSize.isFinite() && cellSize > 0f)
    }

    internal data class Cell(val x: Int, val y: Int)

    /** Place of one item in the index, see [entryOf]. */
    class Entry<T> internal constructor(
        val item: T,
        internal var point: WorldPosition,
        internal var cell: Cell,
        internal val order: Long
    ) {
        /** Index in the bucket. */
        internal var slot = 0
    }

    private val entries = mutableMapOf<T, Entry<T>>()
    // Lists, because walking through a set of tens of thousands of items takes several times longer.
    private val buckets = mutableMapOf<Cell, ArrayList<Entry<T>>>()
    private var nextOrder = 0L
    val size: Int get() = entries.size

    operator fun contains(item: T): Boolean = entries.containsKey(item)

    private fun index(value: Float) = floor(value.toDouble() / cellSize).toInt()

    /** Returns true if the index changed, including movement within one cell. */
    fun upsert(item: T): Boolean {
        entries[item]?.let { return update(it) }
        val point = positionOf(item)
        require(point.x.isFinite() && point.y.isFinite())
        val cell = Cell(index(point.x), index(point.y))
        val entry = Entry(item, point, cell, nextOrder++)
        entries[item] = entry
        attach(entry)
        return true
    }

    /** Valid until the item is removed. Keep it for items that move every frame, see [update]. */
    fun entryOf(item: T): Entry<T>? = entries[item]

    /** Same as [upsert] of an indexed item, but without looking it up. This matters for tens of thousands of items. */
    fun update(entry: Entry<T>): Boolean {
        val point = positionOf(entry.item)
        require(point.x.isFinite() && point.y.isFinite())
        val old = entry.point
        if (old.x == point.x && old.y == point.y) return false
        entry.point = point
        val x = index(point.x)
        val y = index(point.y)
        // Most moves stay within one cell, so no Cell is created for them.
        if (entry.cell.x == x && entry.cell.y == y) return true
        detach(entry)
        entry.cell = Cell(x, y)
        attach(entry)
        return true
    }

    /**
     * Moves a whole crowd on several threads and takes in its new positions. Returns true if the index changed.
     *
     * [move] gets every index from 0 until [count] once. It must change only the item with this index, and returns
     * its entry if the item may have moved, otherwise null. Every entry may be returned only once.
     */
    fun updateAll(count: Int, move: (Int) -> Entry<T>?): Boolean {
        val chunks = mapChunks(count, ITEMS_PER_CHUNK) { from, until ->
            var changed = false
            var crossing: ArrayList<Entry<T>>? = null
            for (i in from until until) {
                val entry = move(i) ?: continue
                val point = positionOf(entry.item)
                val old = entry.point
                if (old.x == point.x && old.y == point.y) continue
                changed = true
                // Few items change their cell in one step. Buckets are shared, so those wait for a single thread.
                if (entry.cell.x == index(point.x) && entry.cell.y == index(point.y)) entry.point = point
                else (crossing ?: ArrayList<Entry<T>>().also { crossing = it }).add(entry)
            }
            if (changed) crossing ?: emptyList<Entry<T>>() else null
        }
        for (crossing in chunks) crossing?.forEach(::update)
        return chunks.any { it != null }
    }

    private fun attach(entry: Entry<T>) {
        val bucket = buckets.getOrPut(entry.cell) { ArrayList() }
        entry.slot = bucket.size
        bucket.add(entry)
    }

    private fun detach(entry: Entry<T>) {
        val bucket = buckets.getValue(entry.cell)
        // The last entry takes the place of the removed one, so nothing else shifts.
        val last = bucket.removeAt(bucket.lastIndex)
        if (last !== entry) {
            bucket[entry.slot] = last
            last.slot = entry.slot
        }
        if (bucket.isEmpty()) buckets.remove(entry.cell)
    }

    fun remove(item: T): Boolean {
        val entry = entries.remove(item) ?: return false
        detach(entry)
        return true
    }

    fun clear() {
        entries.clear()
        buckets.clear()
        nextOrder = 0L
    }

    /** Closed rectangle, including both corners. */
    fun query(left: Float, top: Float, right: Float, bottom: Float): List<T> {
        require(left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite())
        require(left <= right && top <= bottom)
        return collect(left, top, right, bottom) {
            it.x in left..right && it.y in top..bottom
        }
    }

    fun queryRadius(center: WorldPosition, radius: Float): List<T> {
        require(center.x.isFinite() && center.y.isFinite() && radius.isFinite() && radius >= 0f)
        val squared = radius.toDouble() * radius
        return collect(center.x - radius, center.y - radius, center.x + radius, center.y + radius) {
            val dx = it.x.toDouble() - center.x
            val dy = it.y.toDouble() - center.y
            dx * dx + dy * dy <= squared
        }
    }

    /** Half-open bounds. Does not sort or build a result list. Do not mutate during traversal. */
    fun forEachIn(
        left: Float, top: Float, right: Float, bottom: Float,
        visit: (T, WorldPosition) -> Unit
    ) {
        require(left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite())
        require(left <= right && top <= bottom)
        fun checkPoint(entry: Entry<T>) {
            val p = entry.point
            if (p.x in left..<right && p.y >= top && p.y < bottom) visit(entry.item, p)
        }
        val x0 = index(left)
        val x1 = index(right)
        val y0 = index(top)
        val y1 = index(bottom)
        if ((x1.toDouble() - x0 + 1) * (y1.toDouble() - y0 + 1) >= entries.size) {
            for (entry in entries.values) checkPoint(entry)
            return
        }
        for (y in y0..y1) for (x in x0..x1) {
            val bucket = buckets[Cell(x, y)] ?: continue
            for (entry in bucket) checkPoint(entry)
        }
    }

    /**
     * Items whose points are on the screen or within [margin] tiles around it, see [Viewport.isVisible].
     * In a turned projection this is much faster than asking for the whole rectangle around the screen.
     */
    fun forEachIn(viewport: Viewport, margin: Float = 0f, visit: (T, WorldPosition) -> Unit) {
        val area = areaOf(viewport, margin)
        if (area == null) {
            for (entry in entries.values) if (viewport.isVisible(entry.point, margin)) visit(entry.item, entry.point)
            return
        }
        for (y in area.top..area.bottom) visitRow(y, area, viewport, margin, visit)
    }

    /**
     * What [transform] returns for the items of [forEachIn], without nulls and in the same order.
     * With thousands of items in the index it works on several threads at once, so it must change only its own item.
     */
    fun <R : Any> mapIn(viewport: Viewport, margin: Float = 0f, transform: (T, WorldPosition) -> R?): List<R> {
        val area = if (entries.size < ITEMS_PER_CHUNK * 2) null else areaOf(viewport, margin)
        if (area == null) {
            val all = ArrayList<R>()
            forEachIn(viewport, margin) { item, point -> transform(item, point)?.let(all::add) }
            return all
        }
        val parts = mapChunks(area.bottom - area.top + 1, 1) { from, until ->
            val part = ArrayList<R>()
            for (y in area.top + from until area.top + until) {
                visitRow(y, area, viewport, margin) { item, point -> transform(item, point)?.let(part::add) }
            }
            part
        }
        if (parts.size == 1) return parts[0]
        return ArrayList<R>(parts.sumOf { it.size }).apply { parts.forEach(::addAll) }
    }

    /** Cells that may hold what is visible. */
    private class Area(val left: Int, val top: Int, val right: Int, val bottom: Int)

    /** Null if checking every item is faster than checking the cells. */
    private fun areaOf(viewport: Viewport, margin: Float): Area? {
        require(margin.isFinite() && margin >= 0f)
        // Upwards a tile of margin covers more of a squashed ground.
        val reach = margin / viewport.projection.squash * if (viewport.projection.turn % 2 == 0) 1f else DIAGONAL
        val x0 = index(viewport.startX - reach)
        val x1 = index(viewport.endX + reach)
        val y0 = index(viewport.startY - reach)
        val y1 = index(viewport.endY + reach)
        if ((x1.toDouble() - x0 + 1) * (y1.toDouble() - y0 + 1) >= entries.size) return null
        return Area(x0, y0, x1, y1)
    }

    private inline fun visitRow(
        y: Int, area: Area, viewport: Viewport, margin: Float, visit: (T, WorldPosition) -> Unit
    ) {
        // Nothing in a bucket is farther than this from its middle, on the screen as well.
        val radius = cellSize * DIAGONAL / 2f
        for (x in area.left..area.right) {
            val middle = WorldPosition((x + .5f) * cellSize, (y + .5f) * cellSize)
            if (!viewport.isVisible(middle, margin + radius)) continue
            val bucket = buckets[Cell(x, y)] ?: continue
            val isInside = viewport.isVisible(middle, margin - radius)
            for (i in bucket.indices) {
                val entry = bucket[i]
                if (isInside || viewport.isVisible(entry.point, margin)) visit(entry.item, entry.point)
            }
        }
    }

    private inline fun collect(
        left: Float, top: Float, right: Float, bottom: Float,
        matches: (WorldPosition) -> Boolean
    ): List<T> {
        val x0 = index(left)
        val x1 = index(right)
        val y0 = index(top)
        val y1 = index(bottom)
        val area = (x1.toDouble() - x0 + 1) * (y1.toDouble() - y0 + 1)
        // Avoid iterating billions of empty cells for wide or sparse queries.
        if (area >= entries.size) {
            return entries.values.mapNotNull { if (matches(it.point)) it.item else null }
        }
        val hits = mutableListOf<Entry<T>>()
        for (y in y0..y1) for (x in x0..x1) {
            val bucket = buckets[Cell(x, y)] ?: continue
            for (entry in bucket) if (matches(entry.point)) hits.add(entry)
        }
        // Insertion order in the high half, index in hits in the low one: sorts without comparing objects.
        val keys = LongArray(hits.size) { (hits[it].order shl 32) or it.toLong() }
        keys.sort()
        return keys.map { hits[it.toInt()].item }
    }

    private companion object {
        /** Moving or checking this many items takes longer than handing them over to another thread. */
        const val ITEMS_PER_CHUNK = 1024

        /** Of a square with the side 1. */
        const val DIAGONAL = 1.4143f
    }
}
