package com.witerius.kit.engine.fog

import com.witerius.kit.engine.controls.PlaySettings
import com.witerius.kit.engine.math.WorldPosition
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FogOfWarTest {
    private fun FogOfWar.lookFrom(vararg eyes: Pair<Float, Float>) = look(eyes.map { WorldPosition(it.first, it.second) })
    private fun at(x: Float, y: Float) = WorldPosition(x, y)
    private fun FogOfWar.darkness(left: Int, top: Int, side: Int, step: Int = 1) =
        FloatArray(side * side).also { darkness(it, left, top, side, side, step) }

    @Test
    fun whatWasSeenStaysExploredButNotVisible() {
        val fog = FogOfWar(100, 8f)
        assertFalse(fog.isExplored(at(0f, 0f)))
        fog.lookFrom(0f to 0f)
        assertTrue(fog.isVisible(at(7.9f, 0f)))
        assertFalse(fog.isVisible(at(8.1f, 0f)))
        assertTrue(fog.isExplored(at(5f, 5f)))
        assertFalse(fog.isExplored(at(10f, 0f)))
        fog.lookFrom(30f to 0f)
        assertFalse(fog.isVisible(at(0f, 0f)))
        assertTrue(fog.isExplored(at(0f, 0f)))
        assertTrue(fog.isVisible(at(30f, 0f)))
    }

    @Test
    fun severalEyesSeeTogether() {
        val fog = FogOfWar(100, 8f)
        fog.lookFrom(0f to 0f, 30f to 30f)
        assertTrue(fog.isVisible(at(0f, 0f)) && fog.isVisible(at(30f, 30f)))
        assertFalse(fog.isVisible(at(15f, 15f)))
        fog.look(emptyList())
        assertFalse(fog.isVisible(at(0f, 0f)))
    }

    private class Revealer(override var revealsAs: FogRevealer.Kind?) : FogRevealer {
        override val position = WorldPosition(0f, 0f)
    }

    @Test
    fun settingsChooseWhoLiftsFog() {
        fun liftedBy(allies: Boolean, buildings: Boolean) = FogOfWar(100, FogSettings(allies = allies, buildings = buildings)).let { fog ->
            (FogRevealer.Kind.entries + null).filter { fog.isLiftedBy(Revealer(it)) }
        }
        assertEquals(FogRevealer.Kind.entries, liftedBy(allies = true, buildings = true).toList())
        assertEquals(listOf<FogRevealer.Kind?>(FogRevealer.Kind.HERO, FogRevealer.Kind.ALLY), liftedBy(allies = true, buildings = false))
        assertEquals(listOf<FogRevealer.Kind?>(FogRevealer.Kind.HERO, FogRevealer.Kind.BUILDING), liftedBy(allies = false, buildings = true))
    }

    /** The eyes are looked up by cells, and the answer must be the same as from a check of every eye, also at the edge of the world. */
    @Test
    fun manyEyesSeeTheSameAsEachOfThem() {
        val random = Random(1)
        for (side in listOf(5, 20, 30, 100)) {
            val fog = FogOfWar(side, 8f)
            val eyes = List(6) { at(random.nextFloat() * 300 - 150, random.nextFloat() * 300 - 150) }
            fog.look(eyes)
            // Somebody moves, and somebody disappears.
            fog.look(eyes.drop(1).mapIndexed { i, eye -> if (i == 0) at(-.001f, 0f) else eye })
            val left = listOf(at(-.001f, 0f)) + eyes.drop(2)
            fun way(way: Float) = way.mod(side.toFloat()).let { minOf(it, side - it) }
            repeat(3000) {
                val place = at(random.nextFloat() * 300 - 150, random.nextFloat() * 300 - 150)
                val distance = left.minOf { hypot(way(place.x - it.x), way(place.y - it.y)) }
                if (abs(distance - 8f) > .01f) assertEquals(distance < 8f, fog.isVisible(place), "$side, $place")
            }
        }
    }

    /** The world is closed, so the same place has many coordinates, and the sight goes over the edge. */
    @Test
    fun worldIsClosed() {
        val fog = FogOfWar(100, 8f)
        fog.lookFrom(349f to -1f)
        for (x in listOf(-51f, 49f, 149f, -53f)) {
            assertTrue(fog.isVisible(at(x, 99f)), "$x")
            assertTrue(fog.isVisible(at(x, 3f)), "$x")
            assertTrue(fog.isExplored(at(x, -1f)), "$x")
        }
        assertFalse(fog.isExplored(at(0f, 0f)))
        // Both copies are in a picture larger than the world.
        val side = 160
        val darkness = fog.darkness(40, -10, side)
        assertEquals(0f, darkness[9 * side + 9], .01f)
        assertEquals(0f, darkness[9 * side + 109], .01f)
        assertEquals(1f, darkness[9 * side + 60])
    }

    @Test
    fun darknessHasThreeLevelsAndSoftEdges() {
        val fog = FogOfWar(100, 8f)
        fog.lookFrom(0f to 0f)
        fog.lookFrom(20f to 0f)
        val row = fog.darkness(-20, -20, 64).copyOfRange(20 * 64, 21 * 64)
        assertEquals(.5f, row[20], .01f)
        assertEquals(0f, row[40], .01f)
        assertEquals(1f, row[63])
        for (i in 41..<60) assertTrue(row[i] >= row[i - 1], "$i")
        assertTrue(row.toList().zipWithNext { a, b -> kotlin.math.abs(a - b) }.max() < .6f)
        // A distant view looks at every fourth tile.
        val far = fog.darkness(-32, -32, 16, step = 4)
        assertEquals(.5f, far[8 * 16 + 8], .05f)
        assertEquals(0f, far[8 * 16 + 13], .05f)
    }

    @Test
    fun savedAndRestored() {
        val fog = FogOfWar(504, 12f)
        for (x in 0..300) fog.lookFrom(x.toFloat() to x / 2f)
        val bytes = fog.toBytes()
        assertTrue(bytes.size < 5000, "${bytes.size} bytes")
        val other = FogOfWar(504, 12f)
        other.lookFrom(-100f to -100f)
        assertTrue(other.restore(bytes))
        for (x in -252..<252 step 3) for (y in -252..<252 step 3) {
            val place = at(x + .5f, y + .5f)
            if (!other.isVisible(place)) assertEquals(fog.isExplored(place), other.isExplored(place), "$x, $y")
        }
        assertTrue(other.isExplored(at(-100f, -100f)), "what is in sight now stays open")

        val before = other.toBytes()
        for (broken in listOf(byteArrayOf(), bytes.copyOf(bytes.size - 1), bytes + 5, ByteArray(20) { -1 }, FogOfWar(100, 8f).toBytes())) {
            assertFalse(other.restore(broken))
        }
        assertContentEquals(before, other.toBytes())
    }

    @Test
    fun sightHasLimits() {
        assertNull(PlaySettings().problem())
        assertNotNull(PlaySettings(fog = FogSettings(sight = 1)).problem())
    }
}
