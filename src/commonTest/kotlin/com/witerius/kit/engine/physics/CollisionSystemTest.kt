package com.witerius.kit.engine.physics

import com.witerius.kit.engine.entities.Positionable
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.movement.MovementType
import com.witerius.kit.engine.movement.Passability
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CollisionSystemTest {
    private class Thing(x: Float, y: Float) : Positionable {
        override var position = WorldPosition(x, y)

        fun distanceTo(other: Thing): Float {
            val dx = position.x - other.position.x
            val dy = position.y - other.position.y
            return sqrt(dx * dx + dy * dy)
        }
    }

    private val system = CollisionSystem<Thing>()
    private val bodies = ArrayList<CollisionBody<Thing>>()

    private fun add(
        x: Float, y: Float = 0f, radius: Float = 1f,
        physical: PhysicalProperties = PhysicalProperties(), movement: MovementType = MovementType.WALK
    ) = Thing(x, y).also { bodies.add(CollisionBody(it, radius, physical, movement)) }

    private fun run(frames: Int) = repeat(frames) {
        system.update(1f / 60f, bodies) { item, dx, dy ->
            item.position = WorldPosition(item.position.x + dx, item.position.y + dy)
        }
    }

    @Test
    fun partsOverlappingBodiesGraduallyAndEqually() {
        val a = add(0f)
        val b = add(1f)
        run(1)
        assertTrue(a.distanceTo(b) in 1.01f..1.5f, "Parted in one jerk or not at all: ${a.distanceTo(b)}")
        run(60)
        assertEquals(2f, a.distanceTo(b), .01f)
        assertEquals(.5f, (a.position.x + b.position.x) / 2, .001f)
    }

    @Test
    fun leavesBodiesThatDoNotOverlap() {
        val a = add(0f)
        val b = add(2f)
        run(10)
        assertEquals(0f, a.position.x)
        assertEquals(2f, b.position.x)
    }

    @Test
    fun lighterBodyYieldsMoreAndImmovableOneStays() {
        val light = add(0f)
        val heavy = add(1f, physical = PhysicalProperties(mass = 4f))
        run(60)
        assertEquals(4f, abs(light.position.x) / (heavy.position.x - 1f), .05f)

        val wall = add(100f, physical = PhysicalProperties(isMovable = false))
        val other = add(101f)
        run(60)
        assertEquals(100f, wall.position.x)
        assertEquals(102f, other.position.x, .01f)
    }

    @Test
    fun flyersPassOverWalkersButNotOverEachOther() {
        val air = PhysicalProperties(passability = Passability.AIR_UNIT)
        val walker = add(0f)
        val flyer = add(.5f, physical = air, movement = MovementType.FLY)
        run(30)
        assertEquals(.5f, walker.distanceTo(flyer))
        val second = add(1f, physical = air, movement = MovementType.FLY)
        run(60)
        assertEquals(2f, second.distanceTo(flyer), .01f)
        assertEquals(0f, walker.position.x)
    }

    @Test
    fun crowdSpawnedAtOnePointSpreadsInAllDirections() {
        val things = List(50) { add(-5f, 7f) }
        run(60 * 20)
        for (i in things.indices) for (j in 0 until i) assertTrue(things[i].distanceTo(things[j]) > 1.8f)
        val width = things.maxOf { it.position.x } - things.minOf { it.position.x }
        val height = things.maxOf { it.position.y } - things.minOf { it.position.y }
        assertTrue(width / height in .5f..2f, "$width x $height")
    }

    /** The grid must find the same pairs as a check of everybody with everybody, for any mix of sizes. */
    @Test
    fun findsEveryPair() {
        val random = Random(3)
        repeat(20) {
            val system = CollisionSystem<Thing>(maxSpeed = 1000f)
            val bodies = ArrayList<CollisionBody<Thing>>()
            val radii = List(300) { if (random.nextInt(30) == 0) 6f else .2f + random.nextFloat() }
            val things = radii.map { radius ->
                Thing(random.nextFloat() * 60 - 30, random.nextFloat() * 60 - 30).also {
                    bodies.add(CollisionBody(it, radius, PhysicalProperties(), MovementType.WALK))
                }
            }
            val touched = things.indices.filter { i ->
                things.indices.any { j -> i != j && things[i].distanceTo(things[j]) < radii[i] + radii[j] - .01f }
            }.map { things[it] }
            val pushed = ArrayList<Thing>()
            system.update(1e-3f, bodies) { item, _, _ -> pushed += item }
            // Opposite pushes may cancel out, but that is rare.
            assertTrue(touched.count { it !in pushed } <= 2, "${touched.count { it !in pushed }} of ${touched.size} missed")
        }
    }

    private fun crowd(seed: Int, count: Int, side: Float): List<Thing> {
        val random = Random(seed)
        return List(count) { i ->
            add(
                random.nextFloat() * side, random.nextFloat() * side, radius = .5f + random.nextInt(3) * .3f,
                physical = PhysicalProperties(mass = 1f + i % 3)
            )
        }
    }

    /** Threads must never decide the outcome: every run gives the same places down to the last bit. */
    @Test
    fun bigCrowdAlwaysPartsTheSameWay() {
        val outcomes = List(8) {
            bodies.clear()
            val things = crowd(4, 6000, 90f)
            run(20)
            things.map { it.position }
        }
        for (outcome in outcomes) assertEquals(outcomes[0], outcome)
    }

    @Test
    fun bigCrowdPartsCompletely() {
        val things = crowd(6, 5000, 160f)
        fun overlaps() = things.indices.sumOf { i ->
            (0 until i).count { j -> things[i].distanceTo(things[j]) < bodies[i].radius + bodies[j].radius - .05f }
        }
        val before = overlaps()
        run(60 * 10)
        assertTrue(before > 1000 && overlaps() < before / 100, "$before overlaps before, ${overlaps()} after")
    }

    /** Same as [findsEveryPair] for a crowd big enough to be shared among threads, with and without a giant. */
    @Test
    fun threadsMissNobody() {
        for (giant in listOf(1f, 3f, 40f)) {
            bodies.clear()
            val things = crowd(7, 3000, 130f) + add(65f, 65f, radius = giant)
            val touched = things.indices.filter { i ->
                things.indices.any { j -> i != j && things[i].distanceTo(things[j]) < bodies[i].radius + bodies[j].radius - .01f }
            }
            val pushed = HashSet<Thing>()
            CollisionSystem<Thing>(maxSpeed = 1000f).update(1e-3f, bodies) { item, _, _ -> pushed += item }
            val missed = touched.count { things[it] !in pushed }
            assertTrue(touched.size > 1000 && missed <= touched.size / 100, "$missed of ${touched.size} missed, giant $giant")
        }
    }
}
