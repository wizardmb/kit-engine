package com.witerius.kit.engine.world.meadow

import androidx.compose.ui.graphics.Color
import com.witerius.kit.engine.movement.MovementType
import com.witerius.kit.engine.world.BiomeGroup
import com.witerius.kit.engine.world.ObstacleRules
import com.witerius.kit.engine.world.PlanetMap
import com.witerius.kit.engine.world.WorldBiome
import com.witerius.kit.engine.world.WorldSettings
import com.witerius.kit.engine.world.WorldView

/** Kinds of ground. `world.json` refers to them by name, so the names must not change. */
enum class MeadowGround(internal val color: Color, internal val isGreen: Boolean = false) {
    WATER(Color(0xFF79CAD2)),
    SAND(Color(0xFFFFE0A6)),
    GRASS(Color(0xFFB1DFAC), isGreen = true),
    LUSH_GRASS(Color(0xFF8DCEAB), isGreen = true)
}

/**
 * What grows, lies and stands on the ground. `world.json` refers to these by name, so the names must not change.
 *
 * @param radius of the circle on the ground that it takes, in tiles
 * @param mass the heavier, the slower it is pushed. Only for things that the author has made movable
 */
enum class MeadowThing(
    internal val radius: Float, internal val mass: Float, internal val isPlant: Boolean = true, internal val group: BiomeGroup = BiomeGroup.NATURE
) {
    FLOWERS(.15f, .3f),
    TALL_GRASS(.25f, .3f),
    BUSH(.42f, 2f),
    STONE(.4f, 3f, isPlant = false),
    STUMP(.34f, 6f, isPlant = false, BiomeGroup.DECOR),
    LOG(.42f, 5f, isPlant = false, BiomeGroup.DECOR),
    FENCE(.45f, 4f, isPlant = false, BiomeGroup.DECOR),
    SIGNPOST(.16f, 3f, isPlant = false, BiomeGroup.DECOR),
    YARN_BALL(.26f, .5f, isPlant = false, BiomeGroup.DECOR)
}

/**
 * The land where KiT the cat walks, ready for any game: a few biomes that the author can change in the editor.
 * [MeadowLand] turns the settings into a world, and [meadowWorldTools] shows them in the editor.
 */
object MeadowWorld {
    /** The world until the author changes it. The game begins on the meadow. */
    val standard = WorldSettings(
        view = WorldView.TOP_DOWN,
        biomes = listOf(
            // Neighbours in the list of ground lie next to each other, so there is always sand between water and grass.
            WorldBiome(
                "meadow", mapOf("en" to "Meadow", "ru" to "Луг"),
                ground = ground(water = 15, sand = 10, grass = 46, lushGrass = 29),
                nature = mapOf("FLOWERS" to 100), natureDensity = 11, decorDensity = 0
            ),
            WorldBiome(
                "lake", mapOf("en" to "Lake", "ru" to "Озеро"),
                ground = ground(water = 78, sand = 12, grass = 10),
                nature = mapOf("FLOWERS" to 100), natureDensity = 11, decorDensity = 0
            ),
            WorldBiome(
                "beach", mapOf("en" to "Sandy shore", "ru" to "Песчаный берег"),
                ground = ground(water = 20, sand = 70, grass = 10),
                nature = mapOf("FLOWERS" to 100), natureDensity = 11, decorDensity = 0
            ),
            WorldBiome(
                "thicket", mapOf("en" to "Lush meadow", "ru" to "Густая трава"),
                ground = ground(grass = 20, lushGrass = 80),
                nature = mapOf("FLOWERS" to 100), natureDensity = 11, decorDensity = 0
            )
        ),
        map = PlanetMap(
            listOf(
                listOf("thicket", "meadow", "lake"),
                listOf("meadow", "meadow", "beach"),
                listOf("beach", "thicket", "meadow")
            )
        ),
        // Everything else is in nobody's way.
        obstacles = setOf("STONE", "STUMP", "LOG", "FENCE", "SIGNPOST", "YARN_BALL").associateWith {
            ObstacleRules(setOf(MovementType.FLY, MovementType.BURROW), isMovable = it == "STONE" || it == "YARN_BALL")
        }
    )

    private fun ground(water: Int = 0, sand: Int = 0, grass: Int = 0, lushGrass: Int = 0): Map<String, Int> =
        linkedMapOf("WATER" to water, "SAND" to sand, "GRASS" to grass, "LUSH_GRASS" to lushGrass).filterValues { it > 0 }
}
