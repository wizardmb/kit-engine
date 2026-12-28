package kz.witerius.thewillbearer.engine.rendering.characters

import androidx.compose.ui.geometry.Offset
import kz.witerius.thewillbearer.engine.entities.Positionable
import kz.witerius.thewillbearer.engine.math.DirectionWay

interface CharacterInt : Positionable {
    fun stop()
    fun move(direction: Offset, deltaTime: Float)

    val level: Int
    val directionWay: DirectionWay
    val type: BaseCharacterType
    val skin: BaseCharacterSkin
    val scale: Float
}

