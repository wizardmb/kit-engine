package com.witerius.kit.engine.pathfinding

import com.witerius.kit.engine.math.WorldPosition
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PathFinderTest {
    private val finder = PathFinder()

    /** '#' is impassable, '~' costs 5, everything outside the map is free. */
    private fun map(vararg rows: String) = PathGround { x, y ->
        when (rows.getOrNull(y)?.getOrNull(x)) {
            '#' -> PathGround.IMPASSABLE
            '~' -> 5f
            else -> PathGround.FREE
        }
    }

    private fun tilesOf(from: WorldPosition, path: List<WorldPosition>): Set<Pair<Int, Int>> {
        val points = listOf(from) + path
        return (1..points.lastIndex).flatMap { i ->
            val a = points[i - 1]
            val b = points[i]
            (0..1000).map { step ->
                val t = step / 1000f
                floor(a.x + (b.x - a.x) * t).toInt() to floor(a.y + (b.y - a.y) * t).toInt()
            }
        }.toSet()
    }

    private fun PathGround.assertOpen(tiles: Set<Pair<Int, Int>>) =
        tiles.forEach { assertTrue(costAt(it.first, it.second) < PathGround.IMPASSABLE, "walks through $it") }

    @Test
    fun goesStraightOnFreeGround() {
        for (to in listOf(WorldPosition(300.2f, -70.9f), WorldPosition(.5f, 9f), WorldPosition(-4f, .5f), WorldPosition(5.5f, 5.5f))) {
            assertEquals(listOf(to), finder.find(WorldPosition(.5f, .5f), to))
        }
    }

    @Test
    fun leavesCornerDiagonally() {
        val ground = map(
            "####",
            "####",
            "###."
        )
        // Nothing but the map is open, so there is no other way out.
        val closed = PathGround { x, y -> if (x < 0 || y < 0) PathGround.IMPASSABLE else ground.costAt(x, y) }
        val to = WorldPosition(3.5f, 6.5f)
        assertEquals(to, finder.find(WorldPosition(2.5f, 1.5f), to, closed).last())
        assertEquals(emptyList(), finder.find(WorldPosition(1.5f, .5f), to, closed), "closed on all sides")
    }

    @Test
    fun walksAroundWall() {
        val ground = map(
            "....#....",
            "....#....",
            "....#....",
            "....#....",
            "........."
        )
        // Nothing is closed above the map, so close it to leave only the way below.
        val closed = PathGround { x, y -> if (y < 0) PathGround.IMPASSABLE else ground.costAt(x, y) }
        val from = WorldPosition(1.3f, .5f)
        val to = WorldPosition(7.6f, .4f)
        val path = finder.find(from, to, closed)
        assertEquals(to, path.last())
        assertTrue(path.size in 2..4, "$path")
        closed.assertOpen(tilesOf(from, path))
    }

    /** Diagonal neighbours touch only at a corner, so this is a closed wall. */
    @Test
    fun doesNotSqueezeBetweenDiagonalTiles() {
        val ground = map(
            ".#..",
            "#...",
            "....",
            "...."
        )
        val inside = PathGround { x, y -> if (x < 0 || y < 0) PathGround.IMPASSABLE else ground.costAt(x, y) }
        assertEquals(emptyList(), finder.find(WorldPosition(.5f, .5f), WorldPosition(3.5f, 3.5f), inside))
    }

    @Test
    fun endsAtTheClosestTileIfTheTargetIsClosed() {
        val ground = map(
            ".......",
            "....###",
            "....#.#",
            "....###",
            "......."
        )
        val path = finder.find(WorldPosition(.5f, 2.5f), WorldPosition(5.5f, 2.5f), ground)
        val end = path.last()
        ground.assertOpen(tilesOf(WorldPosition(.5f, 2.5f), path))
        assertEquals(2f, hypot(end.x - 5.5f, end.y - 2.5f), .01f)
        // Already there: there is nothing better to offer.
        assertEquals(emptyList(), finder.find(end, WorldPosition(5.5f, 2.5f), ground))
    }

    @Test
    fun avoidsHardTilesButCrossesThemWhenThereIsNoOtherWay() {
        val from = WorldPosition(.5f, 1.5f)
        val to = WorldPosition(6.5f, 1.5f)
        val puddle = map("...~...", "...~...", "...~...")
        assertTrue(tilesOf(from, finder.find(from, to, puddle)).none { puddle.costAt(it.first, it.second) > 1f })
        val river = PathGround { x, _ -> if (x == 3) 5f else 1f }
        assertEquals(to, finder.find(from, to, river).last())
    }

    @Test
    fun crowdedGroundCoversBodies() {
        val ground = CrowdedGround(cost = 4f)
        ground.add(WorldPosition(-2.5f, 3.5f), 1.1f)
        val crowded = (-6..2).flatMap { x -> (0..7).map { x to it } }.filter { ground.costAt(it.first, it.second) == 4f }
        assertEquals(setOf(-3 to 3, -4 to 3, -2 to 3, -3 to 2, -3 to 4), crowded.toSet())
    }
}
