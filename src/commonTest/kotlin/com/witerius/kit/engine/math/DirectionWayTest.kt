package com.witerius.kit.engine.math

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.math.DirectionWay.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals

class DirectionWayTest {
    // Every 45 degrees clockwise from the right, because y points down.
    private val circle = listOf(RIGHT, DOWN_RIGHT, DOWN, DOWN_LEFT, LEFT, TOP_LEFT, TOP, TOP_RIGHT)

    @Test
    fun eachDirectionCoversItsSector() {
        circle.forEachIndexed { i, expected ->
            for (shift in listOf(-22, 0, 22)) for (length in listOf(.01f, 1f, 50f)) {
                val angle = (i * 45 + shift) * PI.toFloat() / 180f
                assertEquals(expected, DirectionWay.of(Offset(cos(angle), sin(angle)) * length), "$expected $shift°")
            }
        }
    }

    @Test
    fun mirroringSwapsLeftAndRight() {
        for (direction in DirectionWay.entries) assertEquals(direction, direction.mirrored.mirrored)
        assertEquals(DOWN_RIGHT, DOWN_LEFT.mirrored)
        assertEquals(TOP, TOP.mirrored)
    }
}
