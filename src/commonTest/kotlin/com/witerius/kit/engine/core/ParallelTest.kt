package com.witerius.kit.engine.core

import com.witerius.kit.engine.rendering.sortedByDepth
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ParallelTest {

    @Test
    fun rangesCoverEverythingInOrder() {
        for (count in listOf(0, 1, 9, 10, 1000, 12_345)) {
            val ranges = mapChunks(count, 10) { from, until -> (from until until).toList() }
            assertEquals((0 until count).toList(), ranges.flatten())
        }
        assertEquals(1, mapChunks(19, 10) { _, _ -> }.size, "Small work must stay on one thread")
    }

    @Test
    fun failureReachesTheCaller() {
        assertFailsWith<IllegalStateException> {
            mapChunks(1000, 1) { from, until -> check(500 !in from until until) }
        }
        assertEquals(1000, mapChunks(1000, 1) { from, until -> until - from }.sum())
    }

    @Test
    fun hugeSceneIsSortedLikeSmallOne() {
        val random = Random(5)
        // Few different depths, so that many items are equally deep and must keep their order.
        for (count in listOf(2, 4096, 6144, 10_240, 50_001)) {
            val scene = List(count) { it to (random.nextInt(200) - 100) / 8f }
            assertEquals(scene.sortedBy { it.second }, scene.sortedByDepth { it.second })
        }
    }
}
