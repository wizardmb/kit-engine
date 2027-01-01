package com.witerius.kit.engine.rendering.characters

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.math.DirectionWay

/**
 * A character that moves and faces one of eight directions.
 *
 * [position], [directionWay] and [isMoving] are Compose state, so any change redraws the field.
 * That is too slow for thousands of characters: override all three with plain properties there
 * and redraw the field yourself, for example with one state for the whole crowd.
 */
abstract class BaseCharacter(
    initialPosition: WorldPosition,
    initialDirection: DirectionWay,
    val moveSpeed: Float
) : CharacterInt {

    override var position by mutableStateOf(initialPosition)
        protected set

    override var directionWay by mutableStateOf(initialDirection)
        protected set

    open var isMoving by mutableStateOf(false)
        protected set

    override fun move(
        direction: Offset,
        deltaTime: Float
    ) {
        if (direction == Offset.Zero) {
            stop()
            return
        }

        val normalized = direction / direction.getDistance()
        val distance = moveSpeed * deltaTime

        position = WorldPosition(
            x = position.x + normalized.x * distance,
            y = position.y + normalized.y * distance
        )

        directionWay = DirectionWay.of(normalized)

        isMoving = true
    }

    override fun push(dx: Float, dy: Float) {
        position = WorldPosition(position.x + dx, position.y + dy)
    }

    override fun stop() {
        isMoving = false
    }
}
