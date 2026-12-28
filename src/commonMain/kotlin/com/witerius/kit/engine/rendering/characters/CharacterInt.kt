package com.witerius.kit.engine.rendering.characters

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.entities.Positionable
import com.witerius.kit.engine.math.DirectionWay

interface CharacterInt : Positionable {
    fun stop()
    fun move(direction: Offset, deltaTime: Float)

    val level: Int
    val directionWay: DirectionWay
    val type: BaseCharacterType
    val skin: BaseCharacterSkin
    val scale: Float
}

