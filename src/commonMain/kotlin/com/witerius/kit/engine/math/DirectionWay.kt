package com.witerius.kit.engine.math

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs

enum class DirectionWay {
    LEFT,
    RIGHT,
    TOP,
    DOWN,
    TOP_LEFT,
    TOP_RIGHT,
    DOWN_LEFT,
    DOWN_RIGHT;

    /** This direction with left and right swapped. TOP and DOWN stay the same. */
    val mirrored: DirectionWay
        get() = when (this) {
            LEFT -> RIGHT
            RIGHT -> LEFT
            TOP -> TOP
            DOWN -> DOWN
            TOP_LEFT -> TOP_RIGHT
            TOP_RIGHT -> TOP_LEFT
            DOWN_LEFT -> DOWN_RIGHT
            DOWN_RIGHT -> DOWN_LEFT
        }

    companion object {
        // tan(22.5°): each of the eight directions covers a 45° sector.
        private const val SECTOR = 0.41421357f

        /** The closest direction to a non-zero [vector] of any length. The y axis points down. */
        fun of(vector: Offset): DirectionWay {
            val x = abs(vector.x)
            val y = abs(vector.y)
            return when {
                y <= x * SECTOR -> if (vector.x > 0f) RIGHT else LEFT
                x <= y * SECTOR -> if (vector.y > 0f) DOWN else TOP
                vector.y > 0f -> if (vector.x > 0f) DOWN_RIGHT else DOWN_LEFT
                else -> if (vector.x > 0f) TOP_RIGHT else TOP_LEFT
            }
        }
    }
}
