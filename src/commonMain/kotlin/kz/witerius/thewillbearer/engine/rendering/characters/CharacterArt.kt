package kz.witerius.thewillbearer.engine.rendering.characters

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import kz.witerius.thewillbearer.engine.animation.CharacterAnimation
import kz.witerius.thewillbearer.engine.math.DirectionWay

interface CharacterArt {
    fun draw(
        scope: DrawScope,
        center: Offset,
        sidePx: Float,
        direction: DirectionWay,
        frameIndex: Int,
        animation: CharacterAnimation,
        progress: Float
    )
}