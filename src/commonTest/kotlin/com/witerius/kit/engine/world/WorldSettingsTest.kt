package com.witerius.kit.engine.world

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorldSettingsTest {
    private val biomes = listOf("a", "b", "c").map { WorldBiome(it, ground = mapOf("GRASS" to 100)) }
    private val world = WorldSettings(biomes = biomes, map = PlanetMap.of(3) { x, _ -> biomes[x].id })

    @Test
    fun sharesAlwaysAddUpTo100() {
        val random = Random(1)
        var shares = mapOf("a" to 50, "b" to 30, "c" to 20)
        repeat(2000) {
            val id = "abcdefg".random(random).toString()
            shares = if (shares.size > 1 && random.nextInt(4) == 0) shares.withoutPart(shares.keys.random(random)) else shares.withShare(id, random.nextInt(101))
            assertEquals(100, shares.values.sum())
            assertTrue(shares.values.all { it in 0..100 })
        }
        assertEquals(mapOf("a" to 20, "b" to 48, "c" to 32), mapOf("a" to 50, "b" to 30, "c" to 20).withShare("a", 20))
        assertEquals(mapOf("a" to 100), mapOf("a" to 40).withShare("a", 10), "the only part covers everything")
        assertEquals(emptyMap(), mapOf("a" to 100).withoutPart("a"))
    }

    @Test
    fun mapGrowsFromTheMiddle() {
        val grown = world.map.resized(7)
        assertEquals(7, grown.size)
        assertEquals(listOf("a", "a", "a", "b", "c", "c", "c"), grown.areas[3])
        assertEquals(world.map, grown.resized(3))
    }

    @Test
    fun randomMapHasAllBiomes() {
        for (size in PlanetMap.SIZES) {
            val map = PlanetMap.random(size, listOf("a", "b", "c", "d", "e"), Random(size))
            val counts = listOf("a", "b", "c", "d", "e").map(map::count)
            assertEquals(size * size, counts.sum())
            assertTrue(counts.max() - counts.min() <= 1)
        }
    }

    @Test
    fun deletedBiomeLeavesTheMap() {
        val changed = world.without("a", "c")
        assertEquals(6, changed.map.count("c"))
        assertNull(changed.problem())
        assertNotNull(world.copy(biomes = biomes.drop(1)).problem())
    }

    @Test
    fun brokenSettingsAreFound() {
        assertNull(world.problem())
        assertNotNull(world.copy(biomes = biomes + biomes[0]).problem())
        assertNotNull(world.copy(map = PlanetMap.of(4) { _, _ -> "a" }).problem())
        assertNotNull(world.with(biomes[0].copy(ground = emptyMap())).problem())
        assertNotNull(world.with(biomes[0].copy(natureDensity = 101)).problem())
    }
}
