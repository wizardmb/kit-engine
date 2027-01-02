package com.witerius.kit.engine.world.meadow

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.witerius.kit.engine.hud.paintPlanet
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.narrative.NarrativeArt
import com.witerius.kit.engine.narrative.WorldPart
import com.witerius.kit.engine.narrative.WorldTools
import com.witerius.kit.engine.rendering.SpriteBatch
import com.witerius.kit.engine.rendering.scenery.draw
import com.witerius.kit.engine.rendering.terrain.TerrainCache
import com.witerius.kit.engine.rendering.terrain.terrainResolution
import com.witerius.kit.engine.world.BiomeGroup
import com.witerius.kit.engine.world.PlanetMap
import com.witerius.kit.engine.world.WorldBiome
import com.witerius.kit.engine.world.WorldSettings
import com.witerius.kit.engine.world.WorldView

/**
 * Lets the author set up [MeadowWorld] in NarrativeEditor.
 *
 * @param language code of the language of the editor. Names of parts are in English for all languages other than Russian
 */
fun meadowWorldTools(language: String = "en"): WorldTools {
    val isRussian = language.substringBefore('-') == "ru"
    return WorldTools(
        MeadowWorld.standard,
        MeadowGround.entries.map { ground ->
            val name = when (ground) {
                MeadowGround.WATER -> if (isRussian) "Вода" else "Water"
                MeadowGround.SAND -> if (isRussian) "Песок" else "Sand"
                MeadowGround.GRASS -> if (isRussian) "Трава" else "Grass"
                MeadowGround.LUSH_GRASS -> if (isRussian) "Сочная трава" else "Lush grass"
            }
            WorldPart(ground.name, BiomeGroup.GROUND, name) { MeadowArt.picture(ground) }
        } + MeadowThing.entries.map { thing -> WorldPart(thing.name, thing.group, thing.nameIn(isRussian)) { MeadowArt.picture(thing) } },
        { world -> MeadowLand(world).let { land -> paintPlanet(land.side) { drawMeadow(land, it) } } },
        ::drawMeadowPreview
    )
}

private fun MeadowThing.nameIn(isRussian: Boolean) = when (this) {
    MeadowThing.FLOWERS -> if (isRussian) "Цветы" else "Flowers"
    MeadowThing.TALL_GRASS -> if (isRussian) "Высокая трава" else "Tall grass"
    MeadowThing.BUSH -> if (isRussian) "Куст" else "Bush"
    MeadowThing.STONE -> if (isRussian) "Камень" else "Stone"
    MeadowThing.STUMP -> if (isRussian) "Пень" else "Stump"
    MeadowThing.LOG -> if (isRussian) "Бревно" else "Log"
    MeadowThing.FENCE -> if (isRussian) "Забор" else "Fence"
    MeadowThing.SIGNPOST -> if (isRussian) "Указатель" else "Signpost"
    MeadowThing.YARN_BALL -> if (isRussian) "Клубок" else "Ball of yarn"
}

/** The things of the meadow as pictures for items and locations of the narrative. Their ids are the names of [MeadowThing]. */
fun meadowArts(language: String = "en"): List<NarrativeArt> = MeadowThing.entries.map { thing ->
    NarrativeArt(thing.name, thing.nameIn(language.substringBefore('-') == "ru")) { with(MeadowArt) { drawLarge(thing) } }
}

/** A piece of a planet that has no other biomes. */
internal fun drawMeadowPreview(biome: WorldBiome, view: WorldView, variant: Int, size: IntSize, tileSize: Float): ImageBitmap {
    val land = MeadowLand(WorldSettings(view, listOf(biome), PlanetMap.of(3) { _, _ -> biome.id }))
    val screen = Size(size.width.toFloat(), size.height.toFloat())
    val viewport = Viewport(screen, Offset(variant * 61f, variant * 47f), tileSize, view.projection)
    val image = ImageBitmap(size.width, size.height)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), screen) {
        TerrainCache().draw(this, viewport, terrainResolution(tileSize)) { drawMeadow(land, it) }
        val batch = SpriteBatch()
        batch.begin()
        for (thing in land.thingsIn(viewport)) batch.draw(this, thing, viewport)
        batch.flush(this)
    }
    return image
}
