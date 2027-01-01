package com.witerius.kit.engine.rendering

/**
 * Sorts a scene from far to near, so that near things are drawn over far ones. Items of equal depth keep their order.
 * Calls [depthOf] once per item and compares plain numbers, which is fast enough to do for thousands of items every frame.
 *
 * @param depthOf larger is nearer. Usually the y coordinate of the point where the item touches the ground
 */
inline fun <T> List<T>.sortedByDepth(depthOf: (T) -> Float): List<T> {
    if (size < 2) return this
    // Depth in the high half, index in the low one.
    val keys = LongArray(size) { (sortableBits(depthOf(this[it])).toLong() shl 32) or it.toLong() }
    keys.sort()
    return keys.map { this[it.toInt()] }
}

/** Integers in the same order as the numbers themselves. Raw bits of negative numbers go backwards. */
@PublishedApi
internal fun sortableBits(value: Float): Int {
    // Adding zero turns -0 into 0.
    val bits = (value + 0f).toRawBits()
    return if (bits < 0) bits xor Int.MAX_VALUE else bits
}
