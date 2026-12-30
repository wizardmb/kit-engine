package com.witerius.kit.engine.animation

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.animation.CharacterAnimation.IDLE
import com.witerius.kit.engine.animation.CharacterAnimation.WALK
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.rendering.KitDrawScope
import com.witerius.kit.engine.rendering.characters.CharacterArt
import kotlin.test.Test
import kotlin.test.assertEquals

class AnimationControllerTest {
    private class Art(override val transitionSeconds: Float) : CharacterArt {
        override fun draw(
            scope: KitDrawScope, center: Offset, sidePx: Float, direction: DirectionWay,
            frameIndex: Int, animation: CharacterAnimation, progress: Float
        ) = Unit
    }

    private val controller = AnimationController()

    private fun step(art: Art, isMoving: Boolean) = controller.update(art, isMoving, .1f) { _, seconds -> seconds }

    private fun check(animation: CharacterAnimation, weight: Float, progress: Float) {
        assertEquals(animation, controller.animation)
        assertEquals(weight, controller.weight, 1e-4f)
        assertEquals(progress, controller.progress, 1e-4f)
    }

    @Test
    fun artWithoutTransitionsSwitchesAtOnce() {
        val art = Art(0f)
        step(art, false)
        check(IDLE, 1f, .1f)
        step(art, true)
        check(WALK, 1f, .1f)
        step(art, true)
        check(WALK, 1f, .2f)
        step(art, false)
        check(IDLE, 1f, .1f)
    }

    @Test
    fun transitionTurnsBackAndKeepsThePhaseWhileStopping() {
        val art = Art(.4f)
        step(art, true)
        check(WALK, .25f, .1f)
        step(art, true)
        check(WALK, .5f, .2f)
        step(art, false)
        check(WALK, .25f, .2f)
        step(art, true)
        check(WALK, .5f, .3f)
        repeat(4) { step(art, true) }
        check(WALK, 1f, .7f)
        repeat(3) { step(art, false) }
        check(WALK, .25f, .7f)
        step(art, false)
        check(IDLE, 1f, .1f)
    }
}
