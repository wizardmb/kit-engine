package com.witerius.kit.engine.spatial

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.witerius.kit.engine.math.Projection
import com.witerius.kit.engine.math.Viewport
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
    fun viewportFindsWhatIsOnScreen() {
        val random = Random(7)
        fun point() = WorldPosition(random.nextFloat() * 400f - 200f, random.nextFloat() * 400f - 200f)
        val bodies = MutableList(3000) { Body(point()).also { body -> grid.upsert(body) } }
        for (projection in listOf(Projection.TOP_DOWN, Projection(squash = .5f), Projection.ISOMETRIC)) repeat(30) {
            repeat(50) {
                bodies.random(random).let { body -> body.point = point(); grid.upsert(body) }
                bodies.removeAt(random.nextInt(bodies.size)).let(grid::remove)
                bodies += Body(point()).also { body -> grid.upsert(body) }
            }
            val center = point()
            val viewport = Viewport(Size(900f, 500f), Offset(center.x, center.y), 10f, projection)
            val margin = it % 3 * 2f
            val found = mutableListOf<Body>()
            grid.forEachIn(viewport, margin) { body, _ -> found += body }
            assertEquals(found.size, found.toSet().size)
            assertEquals(bodies.filter { viewport.isVisible(it.point, margin) }.toSet(), found.toSet())
        }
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

    /** A crowd moved on several threads must end up in the same places of the index as one moved one by one. */
    @Test
    fun crowdUpdateMatchesSingleUpdates() {
        class Walker(var position: WorldPosition)
        val random = Random(8)
        fun place() = WorldPosition(random.nextFloat() * 400 - 200, random.nextFloat() * 400 - 200)
        val crowd = List(20_000) { Walker(place()) }
        val shared = SpatialGrid<Walker>(8f) { it.position }
        val single = SpatialGrid<Walker>(8f) { it.position }
        crowd.forEach { shared.upsert(it); single.upsert(it) }
        val entries = crowd.map { shared.entryOf(it)!! }
        val viewport = Viewport(Size(1600f, 900f), Offset(10f, -20f), 12f, Projection.ISOMETRIC)
        repeat(30) { step ->
            val targets = crowd.map { if (random.nextInt(3) == 0) place() else it.position }
            val changed = shared.updateAll(crowd.size) { i ->
                // Every seventh stands still and says so.
                if (i % 7 == step % 7) null else entries[i].also { crowd[i].position = targets[i] }
            }
            assertTrue(changed)
            crowd.forEach(single::upsert)
            val expected = ArrayList<Walker>()
            single.forEachIn(viewport, 2f) { item, _ -> expected += item }
            val found = shared.mapIn(viewport, 2f) { item, _ -> item }
            assertTrue(expected.size > 1000)
            assertEquals(expected.size, found.size)
            assertEquals(expected.toSet(), found.toSet())
            val order = ArrayList<Walker>()
            shared.forEachIn(viewport, 2f) { item, _ -> order += item }
            assertEquals<List<Walker>>(order, found)
        }
        assertFalse(shared.updateAll(crowd.size) { entries[it] })
        assertEquals(crowd.size, shared.query(-300f, -300f, 300f, 300f).size)
    }
}
