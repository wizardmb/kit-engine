package com.witerius.kit.engine.rendering.characters

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.entities.Positionable
import com.witerius.kit.engine.math.DirectionWay

interface CharacterInt : Positionable {
    fun stop()
    fun move(direction: Offset, deltaTime: Float)

    /** Shifts the character by an outside force, such as a collision. It keeps its direction and animation. */
    fun push(dx: Float, dy: Float)

    val level: Int
    val directionWay: DirectionWay
    val type: BaseCharacterType
    val skin: BaseCharacterSkin
    val scale: Float

    /** In the middle of a move that has to be finished, like a leap. Until then keep calling [move] with the same direction. */
    val isBusy: Boolean get() = false
}

