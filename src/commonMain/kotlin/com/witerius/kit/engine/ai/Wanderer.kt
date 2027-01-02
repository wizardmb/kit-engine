package com.witerius.kit.engine.ai

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.rendering.characters.CharacterInt
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Makes one character wander: it walks in a random direction and, after a random time,
 * picks a new one or pauses.
 *
 * Lets a character finish its leap first, see [CharacterInt.isBusy]. Does not see
 * obstacles: tell it with [turnAlong] when it has walked into one. To part characters that walk into each other,
 * use CollisionSystem after moving them all.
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

    /**
     * Makes the character walk along an obstacle instead of into it.
     *
     * @param dx away from the obstacle together with [dy], as in ObstacleMap.Push
     */
    fun turnAlong(dx: Float, dy: Float) {
        val length = hypot(dx, dy)
        if (direction == Offset.Zero || character.isBusy || length == 0f) return
        val away = Offset(dx / length, dy / length)
        val towards = direction.x * away.x + direction.y * away.y
        if (towards >= 0f) return
        var along = direction - away * towards
        // Head-on both ways around are equally good.
        if (along.getDistance() < .05f) along = Offset(-away.y, away.x) * (if (random.nextBoolean()) 1f else -1f)
        val turned = along / along.getDistance() + away * .15f
        direction = turned / turned.getDistance()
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
