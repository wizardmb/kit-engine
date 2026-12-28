package com.witerius.kit.engine.rendering.characters

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.math.DirectionWay

abstract class BaseCharacter(
    initialPosition: WorldPosition,
    initialDirection: DirectionWay,
    val moveSpeed: Float
) : CharacterInt {

    override var position by mutableStateOf(initialPosition)
        protected set

    override var directionWay by mutableStateOf(initialDirection)
        protected set

    var isMoving by mutableStateOf(false)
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

    override fun stop() {
        isMoving = false
    }
}
