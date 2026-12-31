package com.witerius.kit.engine.ai

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.rendering.characters.BaseCharacter
import com.witerius.kit.engine.rendering.characters.BaseCharacterSkin
import com.witerius.kit.engine.rendering.characters.BaseCharacterType
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WandererTest {
    private class Walker : BaseCharacter(WorldPosition(0f, 0f), DirectionWay.DOWN, 2f) {
        override val type = object : BaseCharacterType {}
        override val skin = object : BaseCharacterSkin {}
        override val level = 1
        override val scale = 1f
    }

    @Test
    fun walksTurnsPausesAndReportsMovement() {
        val walker = Walker()
        val wanderer = Wanderer(walker, Random(1))
        val directions = mutableSetOf<DirectionWay>()
        var pausedFrames = 0
        repeat(60 * 60) {
            val before = walker.position
            val moved = wanderer.update(1f / 60f)
            assertEquals(before != walker.position, moved)
            assertEquals(moved, walker.isMoving)
            if (moved) directions += walker.directionWay else pausedFrames++
        }
        assertTrue(directions.size > 1)
        assertTrue(pausedFrames in 1..<60 * 60)
    }

    /** Can change its course only every 40 frames, like a character in a leap. */
    private class Leaper : BaseCharacter(WorldPosition(0f, 0f), DirectionWay.DOWN, 2f) {
        override val type = object : BaseCharacterType {}
        override val skin = object : BaseCharacterSkin {}
        override val level = 1
        override val scale = 1f
        private var frame = 0
        private var course = Offset.Zero
        val courses = mutableSetOf<Offset>()
        override val isBusy get() = frame > 0

        override fun move(direction: Offset, deltaTime: Float) {
            if (isBusy) assertEquals(course, direction)
            course = direction
            courses += direction
            frame = (frame + 1) % 40
            super.move(direction, deltaTime)
        }

        override fun stop() {
            assertEquals(0, frame)
            super.stop()
        }
    }

    @Test
    fun waitsUntilTheLeapIsFinished() {
        val leaper = Leaper()
        val wanderer = Wanderer(leaper, Random(2))
        var stops = 0
        repeat(60 * 60) { if (!wanderer.update(1f / 60f)) stops++ }
        assertTrue(leaper.courses.size > 3 && stops > 0)
    }
}
