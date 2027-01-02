package com.witerius.kit.engine.hud

import androidx.compose.ui.Alignment
import kotlinx.serialization.Serializable

/** The edge or the corner of the screen that a part of the interface stays at, whatever the size of the screen is. */
@Serializable
enum class HudAnchor(val alignment: Alignment) {
    TOP_LEFT(Alignment.TopStart), TOP(Alignment.TopCenter), TOP_RIGHT(Alignment.TopEnd),
    LEFT(Alignment.CenterStart), CENTER(Alignment.Center), RIGHT(Alignment.CenterEnd),
    BOTTOM_LEFT(Alignment.BottomStart), BOTTOM(Alignment.BottomCenter), BOTTOM_RIGHT(Alignment.BottomEnd);

    val isLeft: Boolean get() = this == TOP_LEFT || this == LEFT || this == BOTTOM_LEFT
    val isRight: Boolean get() = this == TOP_RIGHT || this == RIGHT || this == BOTTOM_RIGHT
    val isTop: Boolean get() = this == TOP_LEFT || this == TOP || this == TOP_RIGHT
    val isBottom: Boolean get() = this == BOTTOM_LEFT || this == BOTTOM || this == BOTTOM_RIGHT
}

/**
 * Where a part of the interface is.
 *
 * @param x distance from the left or the right edge in dp. In the middle it is not used
 * @param y the same from the top or the bottom edge
 */
@Serializable
data class HudPlace(val anchor: HudAnchor, val x: Int = 0, val y: Int = 0) {
    internal fun problem(): String? = if (x in OFFSETS && y in OFFSETS) null else "has a distance that is not from ${OFFSETS.first} to ${OFFSETS.last}"

    companion object {
        val OFFSETS = 0..400
    }
}

/** How maps show characters other than the player. */
@Serializable
enum class MapCharacters {
    NONE,
    /** One dot for those who are close to each other. It is fast even for a huge crowd. */
    GROUPS,
    EVERYONE
}

/**
 * @param size side of the map in dp, without what the skin adds around it
 * @param skin id of a [HudSkin]. The first skin of the game is used if there is no such skin
 * @param zooms how many tiles fit across the map, from the farthest zoom to the nearest
 * @param startZoom index in [zooms]
 */
@Serializable
data class MinimapSettings(
    val isVisible: Boolean = true,
    val place: HudPlace = HudPlace(HudAnchor.BOTTOM_LEFT, 16, 16),
    val size: Int = 184,
    val skin: String = HudSkin.PLAIN,
    val zooms: List<Int> = listOf(96, 48, 24),
    val startZoom: Int = 1,
    val characters: MapCharacters = MapCharacters.GROUPS
) {
    internal fun problem(): String? = place.problem() ?: when {
        size !in SIZES -> "has a size that is not from ${SIZES.first} to ${SIZES.last}"
        zooms.isEmpty() || zooms.any { it !in TILES } || zooms != zooms.distinct().sortedDescending() ->
            "has to have zooms from ${TILES.last} to ${TILES.first} tiles, the larger ones first"
        startZoom !in zooms.indices -> "starts with a zoom that it does not have"
        else -> null
    }

    companion object {
        val SIZES = 96..480
        val TILES = 8..256
    }
}

/**
 * The map of the whole planet.
 *
 * @param isVisible the player can open it
 * @param size how much of the screen it takes, in percent
 * @param skin id of a [HudSkin], the same as in [MinimapSettings]
 */
@Serializable
data class WorldMapSettings(
    val isVisible: Boolean = true,
    val size: Int = 85,
    val skin: String = HudSkin.PLAIN,
    val characters: MapCharacters = MapCharacters.GROUPS
) {
    internal fun problem(): String? = if (size in SIZES) null else "has a size that is not from ${SIZES.first} to ${SIZES.last}"

    companion object {
        val SIZES = 40..100
    }
}

/** How the interface of the game looks, `hud.json` of the narrative folder. The author sets it up in the editor. */
@Serializable
data class HudSettings(val minimap: MinimapSettings = MinimapSettings(), val map: WorldMapSettings = WorldMapSettings()) {
    /** What is wrong with the settings, or null. */
    fun problem(): String? = minimap.problem()?.let { "the minimap $it" } ?: map.problem()?.let { "the map $it" }
}
