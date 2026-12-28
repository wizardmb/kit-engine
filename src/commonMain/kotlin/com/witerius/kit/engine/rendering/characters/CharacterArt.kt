package com.witerius.kit.engine.rendering.characters

import com.witerius.kit.engine.rendering.KitDrawScope
import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.math.DirectionWay

interface CharacterArt {
    /**
     * The view to draw for [direction]; [draw] receives the result. By default every direction has its own view.
     * Directions mapped to the same view share one cached idle frame and stay in one sprite batch.
     */
    fun viewFor(direction: DirectionWay): DirectionWay = direction

    fun draw(
        scope: KitDrawScope,
        center: Offset,
        sidePx: Float,
        direction: DirectionWay,
        frameIndex: Int,
        animation: CharacterAnimation,
        progress: Float
    )
}