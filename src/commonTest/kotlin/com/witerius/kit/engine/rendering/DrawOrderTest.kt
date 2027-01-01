package com.witerius.kit.engine.rendering

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class DrawOrderTest {
    @Test
    fun nearItemsComeLastAndEqualOnesKeepTheirOrder() {
        val random = Random(1)
        val items = List(2000) { it to random.nextInt(-50, 50) / 4f } + listOf(-1 to -0f, -2 to 0f, -3 to -1e9f, -4 to 1e9f)
        assertEquals(items.sortedBy { it.second + 0f }, items.sortedByDepth { it.second })
    }
}
