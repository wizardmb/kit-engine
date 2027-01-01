package com.witerius.kit.engine.rendering

import com.witerius.kit.engine.core.mapChunks
import com.witerius.kit.engine.core.runParallel

/**
 * Sorts a scene from far to near, so that near things are drawn over far ones. Items of equal depth keep their order.
 * Calls [depthOf] once per item and compares plain numbers, which is fast enough to do for thousands of items every frame.
 *
 * @param depthOf larger is nearer. Usually the y coordinate of the point where the item touches the ground.
 * For thousands of items it is called from several threads at once
 */
inline fun <T> List<T>.sortedByDepth(crossinline depthOf: (T) -> Float): List<T> {
    if (size < 2) return this
    // Depth in the high half, index in the low one.
    val keys = LongArray(size)
    val ends = mapChunks(size, SORT_CHUNK) { from, until ->
        for (i in from until until) keys[i] = (sortableBits(depthOf(this[i])).toLong() shl 32) or i.toLong()
        keys.sort(from, until)
        until
    }
    return mergeSorted(keys, ends).map { this[it.toInt()] }
}

/** Merges neighbouring sorted parts of [keys] until one is left. [ends] are the ends of the parts. */
@PublishedApi
internal fun mergeSorted(keys: LongArray, ends: List<Int>): LongArray {
    var source = keys
    var bounds = ends
    var target = if (ends.size > 1) LongArray(keys.size) else keys
    while (bounds.size > 1) {
        val from = source
        val to = target
        val parts = bounds
        runParallel((parts.size + 1) / 2) { pair ->
            val start = if (pair == 0) 0 else parts[pair * 2 - 1]
            val middle = parts[pair * 2]
            merge(from, to, start, middle, parts.getOrElse(pair * 2 + 1) { middle })
        }
        bounds = List((parts.size + 1) / 2) { parts[minOf(it * 2 + 1, parts.lastIndex)] }
        source = to
        target = from
    }
    return source
}

private fun merge(from: LongArray, to: LongArray, start: Int, middle: Int, end: Int) {
    var left = start
    var right = middle
    for (i in start until end) {
        to[i] = if (right >= end || left < middle && from[left] <= from[right]) from[left++] else from[right++]
    }
}

/** Sorting this many takes about a tenth of a millisecond. */
@PublishedApi
internal const val SORT_CHUNK = 2048

/** Integers in the same order as the numbers themselves. Raw bits of negative numbers go backwards. */
@PublishedApi
internal fun sortableBits(value: Float): Int {
    // Adding zero turns -0 into 0.
    val bits = (value + 0f).toRawBits()
    return if (bits < 0) bits xor Int.MAX_VALUE else bits
}
