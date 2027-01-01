package com.witerius.kit.engine.ai

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.rendering.characters.CharacterInt
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Makes one character wander: it walks in a random direction and, after a random time,
 * picks a new one or pauses.
 *
 * Lets a character finish its leap first, see [CharacterInt.isBusy]. Ignores obstacles:
 * to part characters that walk into each other, use CollisionSystem after moving them all.
 *
 * Different characters may be updated on different threads, see SpatialGrid.updateAll. Do not share [random] then,
 * unless it is the default one.
 */
class Wanderer(
    private val character: CharacterInt,
    private val random: Random = Random.Default
) {
    private var direction = Offset.Zero
    private var timeLeft = 0f

    init {
        chooseNext()
        // Start partway through the first leg so that characters do not all turn at about the same time.
        timeLeft *= random.nextFloat()
    }

    /** Returns true if the character was moving. Update any spatial index of positions in that case. */
    fun update(deltaTime: Float): Boolean {
        timeLeft -= deltaTime
        if (timeLeft <= 0f && !character.isBusy) {
            chooseNext()
            if (direction == Offset.Zero) character.stop()
        }
        if (direction == Offset.Zero) return false
        character.move(direction, deltaTime)
        return true
    }

    private fun chooseNext() {
        if (random.nextFloat() < PAUSE_CHANCE) {
            direction = Offset.Zero
            timeLeft = between(0.5f, 2.5f)
        } else {
            val angle = random.nextFloat() * 2f * PI.toFloat()
            direction = Offset(cos(angle), sin(angle))
            timeLeft = between(1f, 5f)
        }
    }

    private fun between(from: Float, to: Float) = from + random.nextFloat() * (to - from)

    private companion object {
        const val PAUSE_CHANCE = 0.25f
    }
}
