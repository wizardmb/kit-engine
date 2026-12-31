package com.witerius.kit.engine.narrative

import androidx.compose.ui.geometry.Rect
import kotlin.math.floor

/**
 * Finds objects with extent by area. The plane is split into square chunks, and an object is listed in every chunk it touches.
 * Single-threaded. Items need stable equals and hashCode.
 */
internal class ChunkIndex<T : Any>(private val chunkSize: Float) {

    private class Entry<T>(val item: T, val bounds: Rect, val chunks: LongArray?) {
        var visit = 0L
    }

    private val entries = HashMap<T, Entry<T>>()
    private val chunks = HashMap<Long, MutableList<Entry<T>>>()
    /** Objects that touch too many chunks, such as links across the whole board. They are checked one by one. */
    private val large = LinkedHashSet<Entry<T>>()
    private var visit = 0L

    fun put(item: T, bounds: Rect) {
        remove(item)
        val x0 = chunkOf(bounds.left)
        val x1 = chunkOf(bounds.right)
        val y0 = chunkOf(bounds.top)
        val y1 = chunkOf(bounds.bottom)
        val count = (x1 - x0 + 1L) * (y1 - y0 + 1L)
        val entry = if (count > MAX_CHUNKS) {
            Entry(item, bounds, null).also { large.add(it) }
        } else {
            val keys = LongArray(count.toInt())
            var i = 0
            for (y in y0..y1) for (x in x0..x1) keys[i++] = key(x, y)
            Entry(item, bounds, keys).also { entry ->
                for (key in keys) chunks.getOrPut(key) { mutableListOf() }.add(entry)
            }
        }
        entries[item] = entry
    }

    fun remove(item: T) {
        val entry = entries.remove(item) ?: return
        if (entry.chunks == null) {
            large.remove(entry)
            return
        }
        for (key in entry.chunks) {
            val chunk = chunks.getValue(key)
            chunk.remove(entry)
            if (chunk.isEmpty()) chunks.remove(key)
        }
    }

    /** Each object that touches the area once, in no particular order. */
    fun query(area: Rect): List<T> {
        val found = ArrayList<T>()
        fun check(entry: Entry<T>) {
            if (entry.visit == visit) return
            entry.visit = visit
            val b = entry.bounds
            if (b.left <= area.right && b.right >= area.left && b.top <= area.bottom && b.bottom >= area.top) found.add(entry.item)
        }
        visit++
        val x0 = chunkOf(area.left)
        val x1 = chunkOf(area.right)
        val y0 = chunkOf(area.top)
        val y1 = chunkOf(area.bottom)
        if ((x1 - x0 + 1L) * (y1 - y0 + 1L) >= chunks.size) {
            entries.values.forEach(::check)
            return found
        }
        for (y in y0..y1) for (x in x0..x1) chunks[key(x, y)]?.forEach(::check)
        large.forEach(::check)
        return found
    }

    private fun chunkOf(value: Float) = floor(value / chunkSize).toInt()
    private fun key(x: Int, y: Int) = (x.toLong() shl 32) or (y.toLong() and 0xFFFFFFFFL)

    private companion object {
        const val MAX_CHUNKS = 64
    }
}
