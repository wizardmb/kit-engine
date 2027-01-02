package com.witerius.kit.engine.world

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.IntSize
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.movement.Mobility
import com.witerius.kit.engine.movement.MovementType
import com.witerius.kit.engine.pathfinding.PathGround
import com.witerius.kit.engine.rendering.characters.BaseCharacter
import com.witerius.kit.engine.rendering.characters.BaseCharacterSkin
import com.witerius.kit.engine.rendering.characters.BaseCharacterType
import com.witerius.kit.engine.world.meadow.MeadowGround
import com.witerius.kit.engine.world.meadow.MeadowLand
import com.witerius.kit.engine.world.meadow.MeadowThing
import com.witerius.kit.engine.world.meadow.MeadowWorld
import com.witerius.kit.engine.world.meadow.drawMeadowPreview
import com.witerius.kit.engine.world.meadow.meadowWorldTools
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MeadowLandTest {
    private class Walker(at: WorldPosition) : BaseCharacter(at, DirectionWay.DOWN, 4f) {
        override val type = object : BaseCharacterType {}
        override val skin = object : BaseCharacterSkin {}
        override val level = 1
        override val scale = 1f
    }

    private fun planetOf(biome: WorldBiome, obstacles: Map<String, ObstacleRules> = emptyMap()) =
        WorldSettings(WorldView.TOP_DOWN, listOf(biome), PlanetMap.of(3) { _, _ -> biome.id }, obstacles)

    private fun MeadowLand.share(ground: MeadowGround) =
        (0..<side).sumOf { y -> (0..<side).count { x -> groundAt(x, y) == ground } } * 100f / (side * side)

    private fun MeadowLand.things(projection: WorldView = WorldView.TOP_DOWN) =
        thingsIn(Viewport(Size(900f, 900f), Offset.Zero, 30f, projection.projection))

    @Test
    fun standardWorldIsValidAndTheEditorKnowsAllItsParts() {
        val world = MeadowWorld.standard
        assertNull(world.problem())
        for (language in listOf("en", "ru-RU")) {
            val parts = meadowWorldTools(language).parts
            assertEquals(MeadowGround.entries.size + MeadowThing.entries.size, parts.size)
            for (biome in world.biomes) for (group in BiomeGroup.entries) {
                assertTrue(biome.parts(group).keys.all { id -> parts.any { it.id == id && it.group == group } })
            }
        }
        assertEquals("meadow", MeadowLand().biomeAt(0f, 0f).id, "the game begins in the middle of the map")
        val land = MeadowLand()
        val met = (0..<land.side).flatMap { y -> (0..<land.side).map { x -> land.biomeAt(x + .5f, y + .5f).id } }.toSet()
        assertEquals(world.biomes.map { it.id }.toSet(), met)
    }

    @Test
    fun groundHasTheSharesOfTheAuthor() {
        val meadow = MeadowWorld.standard.biomes.first()
        val land = MeadowLand(planetOf(meadow))
        for ([id, share] in meadow.ground) assertTrue(abs(land.share(MeadowGround.valueOf(id)) - share) < 1f, id)
        assertEquals(100f, MeadowLand(planetOf(WorldBiome("old", ground = mapOf("LAVA" to 100)))).share(MeadowGround.GRASS), "unknown ground")
    }

    @Test
    fun planetIsClosed() {
        val land = MeadowLand()
        for (i in -20..20) for (ground in listOf(land.groundAt(i, 5) to land.groundAt(i + land.side, 5 - land.side))) assertEquals(ground.first, ground.second)
        val here = land.things().map { it.position }
        val lap = land.thingsIn(Viewport(Size(900f, 900f), Offset(land.side.toFloat(), 0f), 30f)).map { it.position }
        assertEquals(here.size, lap.size)
        assertTrue(here.zip(lap).all { [a, b] -> abs(b.x - a.x - land.side) < .01f && abs(b.y - a.y) < .01f })
    }

    @Test
    fun natureFollowsTheDensity() {
        fun count(density: Int, ground: Map<String, Int>) = MeadowLand(
            planetOf(WorldBiome("a", ground = ground, nature = mapOf("FLOWERS" to 50, "BUSH" to 50), natureDensity = density))
        ).things().size
        val grass = mapOf("GRASS" to 100)
        assertEquals(0, count(0, grass))
        assertTrue(count(40, grass) in 3 * count(10, grass)..5 * count(10, grass))
        assertTrue(count(20, mapOf("SAND" to 100)) > 0, "without grass plants grow on sand")
        assertTrue(count(20, mapOf("SAND" to 50, "GRASS" to 50)) < count(20, grass), "otherwise only on grass")
    }

    @Test
    fun decorationsStandAmongNature() {
        val nature = WorldBiome("a", ground = mapOf("GRASS" to 50, "WATER" to 50), nature = mapOf("FLOWERS" to 100), natureDensity = 10)
        val empty = MeadowLand(planetOf(nature)).things().map { it.position }
        val both = MeadowLand(planetOf(nature.copy(decor = mapOf("STUMP" to 50, "FENCE" to 50), decorDensity = 10)))
        val things = both.things()
        assertTrue(things.map { it.position }.containsAll(empty), "nature stays where it was")
        val added = things.filter { it.position !in empty }
        assertTrue(added.size > empty.size / 2)
        assertTrue(added.none { both.groundAt(floor(it.position.x).toInt(), floor(it.position.y).toInt()) == MeadowGround.WATER }, "not in water")
        val full = nature.copy(ground = mapOf("GRASS" to 100), natureDensity = 60, decor = mapOf("LOG" to 100), decorDensity = 60)
        assertEquals(20 * 20, MeadowLand(planetOf(full)).things().count { it.position.x in -10f..<10f && it.position.y in -10f..<10f }, "a thing in every tile")
    }

    private val stones = WorldBiome("a", ground = mapOf("GRASS" to 100), nature = mapOf("STONE" to 100), natureDensity = 3)

    @Test
    fun stonesStopWalkersButNotFlyers() {
        val land = MeadowLand(planetOf(stones))
        val stone = land.things().first().position
        for ([mobility, stops] in listOf(Mobility.WALKER to true, Mobility.FLYER to false)) {
            val cat = Walker(stone)
            land.keepOut(cat, stone, .4f, mobility)
            assertEquals(stops, hypot(cat.position.x - stone.x, cat.position.y - stone.y) > .7f)
            val cost = land.groundFor(WorldPosition(0f, 0f), .4f, mobility).costAt(floor(stone.x).toInt(), floor(stone.y).toInt())
            assertEquals(stops, cost == PathGround.IMPASSABLE)
        }
    }

    @Test
    fun catPushesAStoneAndItStaysThere() {
        val land = MeadowLand(planetOf(stones))
        // One that has free land to the right.
        val all = land.things()
        val stone = all.first { own -> all.none { it !== own && hypot(it.position.x - own.position.x, it.position.y - own.position.y) < 4f } }
        val start = stone.position
        val cat = Walker(WorldPosition(start.x - 1f, start.y))
        repeat(60) {
            val from = cat.position
            cat.move(Offset(1f, 0f), 1 / 60f)
            land.keepOut(cat, from, .4f, Mobility.WALKER, mass = 1.5f)
        }
        assertTrue(stone.position.x > start.x + .5f, "moved from ${start.x} to ${stone.position.x}")
        assertTrue(cat.position.x < stone.position.x)
        assertEquals(all.size, land.things().size)
        assertTrue(land.things().any { it === stone }, "it is the same stone in a new place")

        val fixed = MeadowLand(planetOf(stones, mapOf("STONE" to ObstacleRules(emptySet(), isMovable = false))))
        val other = fixed.things().first { it.position == start }
        val stopped = Walker(WorldPosition(start.x - .5f, start.y))
        fixed.keepOut(stopped, stopped.position, .4f, Mobility.WALKER, mass = 1.5f)
        assertEquals(start, other.position)
    }

    @Test
    fun nobodyEntersAClosedBiome() {
        val lake = MeadowWorld.standard.biome("lake")!!.copy(passableFor = setOf(MovementType.FLY))
        val land = MeadowLand(MeadowWorld.standard.with(lake))
        fun run(mobility: Mobility): Boolean {
            val cat = Walker(WorldPosition(0f, 0f))
            // The lake is in the top right corner of the map.
            repeat(60 * 20) {
                val from = cat.position
                cat.move(Offset(1f, -1f), 1 / 60f)
                land.keepOut(cat, from, .4f, mobility)
                if (land.biomeAt(cat.position.x, cat.position.y).id == "lake") return true
            }
            return false
        }
        assertEquals(false, run(Mobility.WALKER))
        assertEquals(true, run(Mobility.FLYER))
    }

    @Test
    fun previewShowsChangesInEveryView() {
        val biome = MeadowWorld.standard.biomes.first()
        for (view in WorldView.entries) {
            fun pixels(biome: WorldBiome) = drawMeadowPreview(biome, view, 0, IntSize(200, 120), 20f).toPixelMap().buffer.toList()
            assertNotEquals(pixels(biome), pixels(biome.copy(ground = mapOf("SAND" to 100))))
            assertTrue(pixels(biome).none { it ushr 24 != 255 }, "no holes in $view")
        }
    }
}
