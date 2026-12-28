package com.witerius.kit.engine.ai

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
}
