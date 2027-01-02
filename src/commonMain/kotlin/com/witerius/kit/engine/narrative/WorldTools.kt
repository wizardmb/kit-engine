package com.witerius.kit.engine.narrative

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import com.witerius.kit.engine.world.BiomeGroup
import com.witerius.kit.engine.world.WorldBiome
import com.witerius.kit.engine.world.WorldSettings
import com.witerius.kit.engine.world.WorldView

/**
 * Something a biome can consist of: a kind of ground, a tree, a stone.
 *
 * @param id must not change later, because `world.json` refers to it
 * @param name shown in the editor
 * @param picture drawn in the background
 */
class WorldPart(val id: String, val group: BiomeGroup, val name: String, internal val picture: suspend () -> ImageBitmap)

/** Draws a piece of a biome the way the game does. */
fun interface BiomePreview {
    /**
     * Called in the background.
     *
     * @param variant different numbers show different places of the biome
     * @param tileSize in pixels
     */
    suspend fun draw(biome: WorldBiome, view: WorldView, variant: Int, size: IntSize, tileSize: Float): ImageBitmap
}

/** Draws the whole planet from above the way the game does. Only the ground, without what stands on it. */
fun interface PlanetPreview {
    /** Called in the background. */
    suspend fun draw(world: WorldSettings): ImageBitmap
}

/**
 * Pass it to the editor, and its settings get a page of the world and a map of the planet.
 * They are saved to `world.json`, see [NarrativeStore.loadWorld].
 *
 * @param standard the world until the author changes it. Its biomes can be brought back later
 * @param planet shows what the seed of the world has made. Without it the editor shows only the number
 */
class WorldTools(val standard: WorldSettings, val parts: List<WorldPart>, val preview: BiomePreview, val planet: PlanetPreview? = null)
