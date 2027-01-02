package com.witerius.kit.engine.physics

import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.movement.Mobility
import com.witerius.kit.engine.movement.MovementType
import com.witerius.kit.engine.pathfinding.ObstacleGround
import com.witerius.kit.engine.pathfinding.PathFinder
import com.witerius.kit.engine.pathfinding.PathGround
import com.witerius.kit.engine.world.ObstacleRules
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class ObstacleMapTest {
    private val flyOnly = setOf(MovementType.FLY)

    /** The same answer as checking every obstacle, on both sides of zero. */
    @Test
    fun nobodyIsLeftInsideAndFreeOnesStay() {
        val random = Random(1)
        // Far enough from each other to always have room between them.
        val obstacles = (0..<400).map { Obstacle(it, it % 20 * 5f - 50f + random.nextFloat(), it / 20 * 5f - 50f + random.nextFloat(), .3f + random.nextFloat(), flyOnly) }
        val map = ObstacleMap(obstacles, 1f)
        var pushed = 0
        repeat(5000) {
            val radius = .2f + random.nextFloat() * .7f
            val at = WorldPosition(random.nextFloat() * 120f - 60f, random.nextFloat() * 120f - 60f)
            fun isFree(x: Float, y: Float) = obstacles.all { hypot(x - it.x, y - it.y) >= radius + it.radius }
            val push = map.pushOut(at, radius, Mobility.WALKER)
            if (isFree(at.x, at.y)) assertNull(push) else {
                pushed++
                assertNotNull(push)
                assertTrue(isFree(at.x + push.dx, at.y + push.dy))
            }
            assertNull(map.pushOut(at, radius, Mobility.FLYER))
        }
        assertTrue(pushed > 300)
    }

    @Test
    fun leapDoesNotLetThrough() {
        val stone = Obstacle("stone", 0f, 0f, 1f, setOf(MovementType.JUMP, MovementType.SWIM))
        assertTrue(stone.blocks(Mobility.JUMPER))
        assertFalse(stone.blocks(Mobility.AMPHIBIAN))
        val map = ObstacleMap(listOf(stone), 1f)
        assertNotNull(map.pushOut(WorldPosition(0f, 0f), 1f, Mobility.JUMPER))
        assertNull(map.pushOut(WorldPosition(0f, 0f), 1f, Mobility.JUMPER, except = "stone"))
        assertNull(ObstacleMap(emptyList<Obstacle<String>>(), 1f).pushOut(WorldPosition(0f, 0f), 1f, Mobility.JUMPER))
    }

    @Test
    fun pathGoesThroughTheGapInWall() {
        val wall = (-30..30).filter { it !in 9..12 }.map { Obstacle(it, 5.5f, it + .5f, .5f, flyOnly) }
        fun ground(mobility: Mobility) = ObstacleGround(.4f, mobility) { _, _, _, _ -> wall }
        val from = WorldPosition(.5f, .5f)
        val to = WorldPosition(10.5f, .5f)
        assertEquals(listOf(to), PathFinder().find(from, to, ground(Mobility.FLYER)))
        val path = PathFinder().find(from, to, ground(Mobility.WALKER))
        assertEquals(to, path.last())
        assertTrue(path.any { it.y > 9f })
        assertEquals(PathGround.IMPASSABLE, ground(Mobility.WALKER).costAt(5, -20))
    }

    @Test
    fun rulesAreKeptInJson() {
        assertEquals(ObstacleRules(), Json.decodeFromString("{}"))
        val rules = ObstacleRules(setOf(MovementType.FLY, MovementType.BURROW), isMovable = true)
        assertEquals(rules, Json.decodeFromString(Json.encodeToString(rules)))
        assertTrue(ObstacleRules().isOpen && !rules.isOpen)
    }
}
