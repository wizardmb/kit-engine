package com.witerius.kit.engine.hud

import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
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

/**
 * What the player has.
 *
 * @param columns how many cells are in a row
 * @param rows how many rows are seen at once. The others are reached by scrolling
 * @param cellSize side of a cell in dp. The size of the window comes from the cells
 * @param skin id of a [HudSkin], the same as in [MinimapSettings]
 * @param hasAll there is a tab with all items
 * @param hiddenSections ids of top categories that have no tab. Their items are still among all items
 */
@Serializable
data class InventorySettings(
    val isVisible: Boolean = true,
    val place: HudPlace = HudPlace(HudAnchor.CENTER),
    val columns: Int = 8,
    val rows: Int = 4,
    val cellSize: Int = 72,
    val skin: String = HudSkin.PLAIN,
    val hasAll: Boolean = true,
    val hiddenSections: Set<String> = emptySet()
) {
    internal fun problem(): String? = place.problem() ?: when {
        columns !in COLUMNS -> "has a number of columns that is not from ${COLUMNS.first} to ${COLUMNS.last}"
        rows !in ROWS -> "has a number of rows that is not from ${ROWS.first} to ${ROWS.last}"
        cellSize !in CELLS -> "has cells of a size that is not from ${CELLS.first} to ${CELLS.last}"
        else -> null
    }

    companion object {
        val COLUMNS = 3..16
        val ROWS = 1..12
        val CELLS = 40..128
    }
}

/**
 * Tasks and events.
 *
 * @param width of the window in dp
 * @param height of the window in dp
 * @param skin id of a [HudSkin], the same as in [MinimapSettings]
 * @param pages in the order of their tabs
 */
@Serializable
data class JournalSettings(
    val isVisible: Boolean = true,
    val place: HudPlace = HudPlace(HudAnchor.CENTER),
    val width: Int = 640,
    val height: Int = 620,
    val skin: String = HudSkin.PLAIN,
    val pages: List<JournalPage> = JournalPage.entries
) {
    internal fun problem(): String? = place.problem() ?: when {
        width !in WIDTHS -> "has a width that is not from ${WIDTHS.first} to ${WIDTHS.last}"
        height !in HEIGHTS -> "has a height that is not from ${HEIGHTS.first} to ${HEIGHTS.last}"
        pages.isEmpty() || pages != pages.distinct() -> "needs at least one page, and every page only once"
        else -> null
    }

    companion object {
        val WIDTHS = 320..1400
        val HEIGHTS = 240..1000
    }
}

/**
 * Tasks that are always on the screen.
 *
 * @param width in dp
 * @param count how many of them fit, the first ones
 * @param skin id of a [HudSkin], the same as in [MinimapSettings]
 */
@Serializable
data class TaskListSettings(
    val isVisible: Boolean = true,
    val place: HudPlace = HudPlace(HudAnchor.TOP_RIGHT, 16, 16),
    val width: Int = 320,
    val count: Int = 5,
    val skin: String = HudSkin.PLAIN
) {
    internal fun problem(): String? = place.problem() ?: when {
        width !in WIDTHS -> "has a width that is not from ${WIDTHS.first} to ${WIDTHS.last}"
        count !in COUNTS -> "has a number of tasks that is not from ${COUNTS.first} to ${COUNTS.last}"
        else -> null
    }

    companion object {
        val WIDTHS = 160..640
        val COUNTS = 1..20
    }
}

/**
 * Short messages that go away by themselves, see [NoticesState].
 *
 * @param width of one message in dp
 * @param seconds how long it stays
 * @param skin id of a [HudSkin], the same as in [MinimapSettings]
 */
@Serializable
data class NoticeSettings(
    val isVisible: Boolean = true,
    val place: HudPlace = HudPlace(HudAnchor.TOP, y = 16),
    val width: Int = 300,
    val seconds: Int = 6,
    val skin: String = HudSkin.PLAIN
) {
    internal fun problem(): String? = place.problem() ?: when {
        width !in WIDTHS -> "have a width that is not from ${WIDTHS.first} to ${WIDTHS.last}"
        seconds !in SECONDS -> "stay for a time that is not from ${SECONDS.first} to ${SECONDS.last} seconds"
        else -> null
    }

    companion object {
        val WIDTHS = 160..640
        val SECONDS = 1..30
    }
}

/**
 * How the interface of the game looks, `hud.json` of the narrative folder. The author sets it up in the editor.
 *
 * @param uniqueColor of unique characters on both maps, as `#RRGGBB`. Null for the color of the skin, [HudColors.unique]
 */
@Serializable
data class HudSettings(
    val minimap: MinimapSettings = MinimapSettings(),
    val map: WorldMapSettings = WorldMapSettings(),
    val inventory: InventorySettings = InventorySettings(),
    val journal: JournalSettings = JournalSettings(),
    val tasks: TaskListSettings = TaskListSettings(),
    val notices: NoticeSettings = NoticeSettings(),
    val uniqueColor: String? = null
) {
    /** What is wrong with the settings, or null. */
    fun problem(): String? = minimap.problem()?.let { "the minimap $it" }
        ?: map.problem()?.let { "the map $it" }
        ?: inventory.problem()?.let { "the inventory $it" }
        ?: journal.problem()?.let { "the journal $it" }
        ?: tasks.problem()?.let { "the list of tasks $it" }
        ?: notices.problem()?.let { "the notices $it" }
        ?: uniqueColor?.takeIf { hudColorOf(it) == null }?.let { "the color of unique characters \"$it\" is not like #RRGGBB" }
}

/** Null if the text is not `#RRGGBB`. */
internal fun hudColorOf(text: String): Color? =
    if (COLOR.matches(text)) Color(0xFF000000 or text.drop(1).toLong(16)) else null

private val COLOR = Regex("#[0-9a-fA-F]{6}")
