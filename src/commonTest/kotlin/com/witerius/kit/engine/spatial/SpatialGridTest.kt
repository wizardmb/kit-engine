package com.witerius.kit.engine.spatial

import com.witerius.kit.engine.math.WorldPosition
import kotlin.random.Random
import kotlin.test.*

class SpatialGridTest {
    private class Body(var point: WorldPosition)
    private val grid = SpatialGrid<Body>(8f) { it.point }

    @Test
    fun moveRemoveAndClear() {
        val a = Body(WorldPosition(-8f, -1f))
        val b = Body(a.point)
        assertTrue(grid.upsert(a))
        assertFalse(grid.upsert(a))
        grid.upsert(b)
        assertEquals(listOf(a, b), grid.queryRadius(a.point, 0f))
        a.point = WorldPosition(-7f, -1f)
        grid.upsert(a)
        assertEquals(listOf(b), grid.queryRadius(b.point, 0f))
        a.point = WorldPosition(8f, 0f)
        grid.upsert(a)
        assertEquals(listOf(a), grid.query(8f, 0f, 8f, 0f))
        assertEquals(listOf(b), grid.query(-8f, -1f, -1f, -1f))
        assertTrue(grid.remove(b))
        assertFalse(grid.remove(b))
        grid.clear()
        assertEquals(0, grid.size)
        assertTrue(grid.query(-100f, -100f, 100f, 100f).isEmpty())
    }

    @Test
    fun radiusIncludesBoundary() {
        val a = Body(WorldPosition(3f, 4f))
        val b = Body(WorldPosition(4f, 4f))
        grid.upsert(a)
        grid.upsert(b)
        assertEquals(listOf(a), grid.queryRadius(WorldPosition(0f, 0f), 5f))
    }

    @Test
    fun agreesWithOrderedScan() {
        val random = Random(42)
        fun coordinate() = random.nextInt(-200, 201).toFloat()
        val bodies = List(2000) { Body(WorldPosition(coordinate(), coordinate())).also { grid.upsert(it) } }
        repeat(200) {
            val x = coordinate()
            val y = coordinate()
            val body = bodies.random(random)
            body.point = WorldPosition(x, y)
            grid.upsert(body)
            val r = if (it % 10 == 0) 500f else 20f
            assertEquals(bodies.filter { it.point.x in (x-r)..(x+r) && it.point.y in (y-r)..(y+r) },
                grid.query(x-r, y-r, x+r, y+r))
            assertEquals(bodies.filter {
                val dx = it.point.x - x
                val dy = it.point.y - y
                dx * dx + dy * dy <= r * r
            }, grid.queryRadius(body.point, r))
        }
    }

    @Test
    fun rejectsInvalidInputs() {
        assertFailsWith<IllegalArgumentException> { SpatialGrid<Body>(0f) { it.point } }
        assertFailsWith<IllegalArgumentException> { grid.upsert(Body(WorldPosition(Float.NaN, 0f))) }
        assertFailsWith<IllegalArgumentException> { grid.query(2f, 0f, 1f, 0f) }
        assertFailsWith<IllegalArgumentException> { grid.queryRadius(WorldPosition(0f, 0f), -1f) }
    }

    @Test
    fun entryUpdatesItsItemWithoutLookup() {
        val grid = SpatialGrid<Array<WorldPosition>>(8f) { it[0] }
        val item = arrayOf(WorldPosition(1f, 1f))
        assertEquals(null, grid.entryOf(item))
        grid.upsert(item)
        val entry = grid.entryOf(item)!!
        assertEquals(false, grid.update(entry))
        for (x in listOf(2f, 100f, -50f)) {
            item[0] = WorldPosition(x, 1f)
            assertEquals(true, grid.update(entry))
            assertEquals(listOf(item), grid.queryRadius(item[0], .1f))
        }
        assertEquals(1, grid.size)
    }
}
