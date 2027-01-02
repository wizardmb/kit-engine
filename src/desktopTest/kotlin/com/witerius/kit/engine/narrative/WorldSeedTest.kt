package com.witerius.kit.engine.narrative

import com.witerius.kit.engine.generation.saltOf
import com.witerius.kit.engine.world.meadow.MeadowLand
import com.witerius.kit.engine.world.meadow.MeadowWorld
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorldSeedTest {
    private val folder = createTempDirectory("kit-seed").toFile()
    private val store = NarrativeStore(NarrativeFolder(folder))
    private val standard = MeadowWorld.standard

    @AfterTest
    fun cleanUp() {
        folder.deleteRecursively()
    }

    @Test
    fun seedIsMadeOnce() {
        assertNull(store.loadSeed())
        val before = System.currentTimeMillis()
        val world = store.openWorld(standard)
        assertTrue(world.seed in before..System.currentTimeMillis())
        assertEquals(world.seed, store.loadSeed())
        assertEquals(world, store.openWorld(standard))
        assertNull(store.loadWorld(), "the standard world is not written down, so its later versions reach the game")

        store.saveSeed(42)
        store.saveWorld(standard.copy(seed = 7))
        assertEquals(standard.copy(seed = 42), store.openWorld(standard), "the seed has a file of its own")
    }

    @Test
    fun worldIsTheSameWithoutAPlaceForTheSeed() {
        val files = object : NarrativeFiles by NarrativeFolder(folder) {
            override fun write(path: String, bytes: ByteArray) = throw UnsupportedOperationException()
        }
        assertEquals(standard, NarrativeStore(files).openWorld(standard))
    }

    @Test
    fun brokenSeedIsNotOverwritten() {
        val file = File(folder, "seed.json").apply { writeText("{\"seed\": \"?\"}") }
        assertFailsWith<NarrativeFormatException> { store.openWorld(standard) }
        assertEquals("{\"seed\": \"?\"}", file.readText())
    }

    @Test
    fun landGrowsFromTheSeed() {
        fun look(seed: Long) = MeadowLand(standard.copy(seed = seed)).let { land ->
            (0..<land.side * land.side).map { land.groundAt(it % land.side, it / land.side) to land.biomeAt(it % land.side + .5f, it / land.side + .5f).id }
        }
        val land = look(1_767_333_600_000)
        assertEquals(land, look(1_767_333_600_000))
        // A millisecond later everything is already different.
        val next = look(1_767_333_600_001)
        assertTrue(land.indices.count { land[it] != next[it] } > land.size / 20)
        for (seed in 0L..200L) assertEquals("meadow", MeadowLand(standard.copy(seed = seed)).biomeAt(0f, 0f).id, "seed $seed")
    }

    @Test
    fun closeSeedsAreFarApart() {
        assertEquals(0, saltOf(0))
        val salts = (1L..10_000L).map { saltOf(1_767_333_600_000 + it) }
        assertTrue(salts.toSet().size > 9_990)
        assertTrue(salts.zipWithNext().none { [a, b] -> b - a in -50..50 })
    }

    @Test
    fun shuffledMapKeepsTheStart() {
        val world = standard.copy(map = standard.map.resized(7))
        for (i in 0..20) {
            val shuffled = world.shuffled(Random(i))
            assertNull(shuffled.problem())
            assertEquals(world.map.areas[3][3], shuffled.map.areas[3][3])
        }
        assertNotEquals(world.map, world.shuffled(Random(1)).map)
    }
}
