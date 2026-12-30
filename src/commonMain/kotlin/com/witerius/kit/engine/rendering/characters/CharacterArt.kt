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

    /** How long the change between IDLE and another animation takes. 0 for art that switches at once. */
    val transitionSeconds: Float get() = 0f

    /**
     * Draws a moment between the idle pose, [weight] 0, and [animation], [weight] 1.
     * Called instead of [draw] only while the weight is below 1. By default there is nothing in between.
     */
    fun drawTransition(
        scope: KitDrawScope,
        center: Offset,
        sidePx: Float,
        direction: DirectionWay,
        animation: CharacterAnimation,
        progress: Float,
        weight: Float
    ) = draw(scope, center, sidePx, direction, 0, animation, progress)
}
