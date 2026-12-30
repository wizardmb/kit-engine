package com.witerius.kit.engine.animation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.witerius.kit.engine.rendering.characters.CharacterArt

/**
 * Switches one character between IDLE and WALK. Call [update] on every world step and return the properties from
 * animationOf, animationProgressOf and animationWeightOf of the game field.
 *
 * The switch takes [CharacterArt.transitionSeconds] and only changes the picture, movement never waits for it.
 * It can turn back halfway. While the character stops, its legs keep the phase they stopped in.
 */
class AnimationController {
    var animation by mutableStateOf(CharacterAnimation.IDLE)
        private set

    /** Phase from 0 to 1. */
    var progress by mutableFloatStateOf(0f)
        private set

    /** 0 is the idle pose, 1 is [animation] alone. */
    var weight by mutableFloatStateOf(1f)
        private set

    private var seconds = 0f

    // From 0, idle, to 1, walking.
    private var walk = 0f

    /** @param progressAt phase from 0 to 1 after the given number of seconds of an animation */
    fun update(
        art: CharacterArt,
        isMoving: Boolean,
        deltaTime: Float,
        progressAt: (CharacterAnimation, seconds: Float) -> Float
    ) {
        val change = if (art.transitionSeconds > 0f) deltaTime / art.transitionSeconds else 1f
        walk = (if (isMoving) walk + change else walk - change).coerceIn(0f, 1f)
        val current = if (walk > 0f) CharacterAnimation.WALK else CharacterAnimation.IDLE
        val stopping = current == CharacterAnimation.WALK && !isMoving
        seconds = when {
            current != animation -> deltaTime
            stopping -> seconds
            else -> seconds + deltaTime
        }
        animation = current
        progress = progressAt(current, seconds)
        weight = if (current == CharacterAnimation.WALK) walk else 1f
    }
}
