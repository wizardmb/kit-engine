package com.witerius.kit.engine.pathfinding

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.rendering.characters.BaseCharacter
import com.witerius.kit.engine.rendering.characters.BaseCharacterSkin
import com.witerius.kit.engine.rendering.characters.BaseCharacterType
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PathWalkerTest {
    private open class Walker : BaseCharacter(WorldPosition(.5f, .5f), DirectionWay.DOWN, 2f) {
        override val type = object : BaseCharacterType {}
        override val skin = object : BaseCharacterSkin {}
        override val level = 1
        override val scale = 1f
    }

    private val wall = PathGround { x, y -> if (x == 3 && y in -3..3) PathGround.IMPASSABLE else 1f }

    private fun distance(a: WorldPosition, b: WorldPosition) = hypot(a.x - b.x, a.y - b.y)

    @Test
    fun arrivesAroundWallAndStops() {
        val walker = Walker()
        val way = PathWalker(walker) { wall }
        val target = WorldPosition(6.2f, .7f)
        way.goTo(target)
        var frames = 0
        while (way.update(1f / 60f)) {
            assertTrue(walker.isMoving)
            assertEquals(1f, wall.costAt(floor(walker.position.x).toInt(), floor(walker.position.y).toInt()))
            assertTrue(++frames < 60 * 10)
        }
        assertTrue(distance(walker.position, target) < .06f)
        assertFalse(walker.isMoving)
        assertNull(way.target)
    }

    /** The obstacle appears when the character is already on its way. */
    @Test
    fun noticesNewObstacle() {
        val walker = Walker()
        var ground = PathGround.Open
        val way = PathWalker(walker) { ground }
        way.goTo(WorldPosition(8.5f, .5f))
        repeat(30) { way.update(1f / 60f) }
        ground = PathGround { x, y -> if (x == 5 && y in -2..2) PathGround.IMPASSABLE else 1f }
        while (way.update(1f / 60f)) {
            assertEquals(1f, ground.costAt(floor(walker.position.x).toInt(), floor(walker.position.y).toInt()))
        }
        assertTrue(distance(walker.position, WorldPosition(8.5f, .5f)) < .06f)
    }

    @Test
    fun givesUpWhenHeldOrClosed() {
        val held = object : Walker() {
            override fun move(direction: Offset, deltaTime: Float) = Unit
        }
        val stuck = PathWalker(held) { PathGround.Open }
        stuck.goTo(WorldPosition(9f, 9f))
        var frames = 0
        while (stuck.update(1f / 60f)) assertTrue(++frames < 120)

        val walker = Walker()
        val way = PathWalker(walker) { PathGround { x, _ -> if (x == 3) PathGround.IMPASSABLE else 1f } }
        way.goTo(WorldPosition(5.5f, .5f))
        frames = 0
        while (way.update(1f / 60f)) assertTrue(++frames < 600)
        assertTrue(distance(walker.position, WorldPosition(2.5f, .5f)) < .06f)
    }

    /** In a moving crowd the best way may change with every search, so the character walks there and back. It is not stuck. */
    @Test
    fun doesNotGiveUpWhenWayChanges() {
        val walker = Walker()
        var searches = 0
        val way = PathWalker(walker) {
            val isOpenBelow = ++searches % 2 == 0 || searches > 6
            PathGround { x, y -> if (x == 1 && (if (isOpenBelow) y > -4 else y < 4)) PathGround.IMPASSABLE else 1f }
        }
        val target = WorldPosition(4.5f, .5f)
        way.goTo(target)
        var frames = 0
        while (way.update(1f / 60f)) assertTrue(++frames < 60 * 20)
        assertTrue(searches > 6)
        assertTrue(distance(walker.position, target) < .06f)
    }

    /** Keeps its course for 20 frames, like a character in a leap. */
    private class Leaper : Walker() {
        private var frame = 0
        private var course = Offset.Zero
        override val isBusy get() = frame > 0

        override fun move(direction: Offset, deltaTime: Float) {
            if (isBusy) assertEquals(course, direction)
            course = direction
            frame = (frame + 1) % 20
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
        val way = PathWalker(leaper) { wall }
        way.goTo(WorldPosition(6.5f, .5f))
        var frames = 0
        while (way.update(1f / 60f)) assertTrue(++frames < 60 * 20)
        // One leap is 2/3 of a tile.
        assertTrue(distance(leaper.position, WorldPosition(6.5f, .5f)) < .7f)
    }

    /** The closest open tile changes on the way, but the character must not walk back and forth forever. */
    @Test
    fun alwaysStopsNearClosedTarget() {
        val target = WorldPosition(30.5f, 12.5f)
        for (seed in 0..<300) {
            val random = Random(seed)
            val closed = HashSet<Pair<Int, Int>>()
            repeat(40) {
                val left = random.nextInt(-5, 35)
                val top = random.nextInt(-10, 30)
                for (y in top..top + random.nextInt(6)) for (x in left..left + random.nextInt(6)) closed += x to y
            }
            closed += 30 to 12
            closed -= 0 to 0
            val walker = Walker()
            val way = PathWalker(walker) { PathGround { x, y -> if ((x to y) in closed) PathGround.IMPASSABLE else 1f } }
            way.goTo(target)
            var frames = 0
            while (way.update(1f / 30f)) assertTrue(++frames < 30 * 120, "seed $seed: ${walker.position}")
        }
    }
}
