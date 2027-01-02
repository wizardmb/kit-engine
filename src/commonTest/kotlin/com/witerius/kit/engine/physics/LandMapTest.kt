package com.witerius.kit.engine.physics

import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.movement.Mobility
import com.witerius.kit.engine.movement.MovementType
import com.witerius.kit.engine.pathfinding.PathFinder
import com.witerius.kit.engine.pathfinding.PathGround
import com.witerius.kit.engine.world.ObstacleRules
import com.witerius.kit.engine.world.WorldBiome
import kotlinx.serialization.json.Json
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LandMapTest {
    private val water = setOf(MovementType.SWIM, MovementType.FLY)
    private val everybody = MovementType.entries.toSet()

    /** A round lake in the middle of a world of 64 tiles. */
    private val lake = LandMap(64) { x, y -> if (hypot(x.mod(64f) - 32f, y.mod(64f) - 32f) < 10f) water else everybody }

    private fun fromCenter(at: WorldPosition) = hypot(at.x - 32f, at.y - 32f)

    @Test
    fun onlySwimmersAndFlyersEnter() {
        val shore = WorldPosition(21.95f, 32f)
        val inside = WorldPosition(22.05f, 32f)
        for (mobility in listOf(Mobility.FLYER, Mobility.AMPHIBIAN, Mobility.SWIMMER)) assertNull(lake.stop(shore, inside, mobility))
        // A leap ends in the water, and this lake cannot be dug under.
        for (mobility in listOf(Mobility.WALKER, Mobility.JUMPER, Mobility.DIGGER)) assertNotNull(lake.stop(shore, inside, mobility))
        // The world is closed.
        assertNotNull(lake.stop(WorldPosition(21.95f - 64f, 32f + 128f), WorldPosition(22.05f - 64f, 32f + 128f), Mobility.WALKER))
    }

    @Test
    fun walkerSlidesAlongTheShore() {
        var at = WorldPosition(20f, 30f)
        repeat(1500) {
            val next = WorldPosition(at.x + .03f, at.y)
            at = lake.stop(at, next, Mobility.WALKER) ?: next
            assertTrue(fromCenter(at) >= 10f)
        }
        assertTrue(at.x > 42f, "$at")
    }

    @Test
    fun whoIsInsideCanLeave() {
        assertNull(lake.stop(WorldPosition(30f, 32f), WorldPosition(29.9f, 32f), Mobility.WALKER))
        val from = WorldPosition(30.5f, 32.5f)
        val to = WorldPosition(10.5f, 32.5f)
        assertEquals(to, PathFinder().find(from, to, lake.groundFor(from, Mobility.WALKER)).last())
    }

    @Test
    fun pathGoesAroundAndEndsAtTheShore() {
        val from = WorldPosition(15.5f, 32.5f)
        val ground = lake.groundFor(from, Mobility.WALKER)
        val across = WorldPosition(50.5f, 32.5f)
        val path = PathFinder().find(from, across, ground)
        assertEquals(across, path.last())
        for (i in path.indices) {
            val a = if (i == 0) from else path[i - 1]
            for (step in 0..50) {
                val t = step / 50f
                assertTrue(fromCenter(WorldPosition(a.x + (path[i].x - a.x) * t, a.y + (path[i].y - a.y) * t)) >= 9.99f)
            }
        }
        assertEquals(listOf(across), PathFinder().find(from, across, lake.groundFor(from, Mobility.FLYER)))

        val end = PathFinder().find(from, WorldPosition(30.5f, 32.5f), ground).last()
        assertTrue(fromCenter(end) in 10f..12f, "$end")
    }

    /** The middle of a large closed land is found at once, not by looking through thousands of tiles around it. */
    @Test
    fun closedTargetIsCheap() {
        var asked = 0
        val sea = PathGround { x, _ -> asked++; if (x > 20) PathGround.IMPASSABLE else PathGround.FREE }
        val end = PathFinder().find(WorldPosition(.5f, .5f), WorldPosition(150.5f, 40.5f), sea).last()
        assertTrue(end.x in 19f..21f, "$end")
        assertTrue(asked < 1500, "$asked")
    }

    /** Worlds saved before this setting are open to everybody. */
    @Test
    fun biomesAreOpenByDefault() {
        val old = Json.decodeFromString<WorldBiome>("""{"id":"field","ground":{"GRASS":100}}""")
        assertEquals(ObstacleRules.WAYS, old.passableFor)
        assertTrue(old.isOpen && !old.copy(passableFor = water).isOpen)
    }
}
