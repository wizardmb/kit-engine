package com.witerius.kit.engine.hud

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.witerius.kit.engine.controls.blocksField

/** Large parts of the interface. Only one of them is open at a time. */
enum class HudWindow { MAP, INVENTORY, JOURNAL }

/**
 * The interface of an open field. Create it together with the field and show it with [Hud].
 *
 * @param themeOf finds the theme of a skin by its id from the [settings]
 * @param isMapAllowed false if the map of the planet must not open now. It is of no use when the player can move the camera anywhere, see [com.witerius.kit.engine.controls.ControlModes]
 */
class HudState(
    val source: MapSource, val settings: HudSettings, val themeOf: (skin: String) -> HudTheme, private val isMapAllowed: () -> Boolean = { true }
) {
    /** Can be changed while the game runs. */
    var strings by mutableStateOf(HudStrings())

    /** Null if nothing is open. */
    var window by mutableStateOf<HudWindow?>(null)
        private set

    val minimap = MinimapState(source, settings.minimap, settings.uniqueColor)

    /** Null if the world has no edges or the author has turned the map off. */
    val map: WorldMapState? = (source as? PlanetSource)?.takeIf { settings.map.isVisible }?.let { WorldMapState(it, settings.map, settings.uniqueColor) }

    val inventory = InventoryState(settings.inventory)

    val journal = JournalState(settings.journal)

    val notices = NoticesState(settings.notices)

    /** The author and the game let the player open this window now. */
    fun isAllowed(window: HudWindow): Boolean = when (window) {
        HudWindow.MAP -> map != null && isMapAllowed()
        HudWindow.INVENTORY -> settings.inventory.isVisible
        HudWindow.JOURNAL -> settings.journal.isVisible
    }

    /** Opens the window instead of the one that is open now, or closes it. */
    fun toggle(window: HudWindow) {
        if (this.window == window) this.window = null
        else if (isAllowed(window)) {
            this.window = window
            if (window == HudWindow.MAP) map?.lookAtEverything()
        }
    }

    /** Returns false if nothing was open. */
    fun close(): Boolean {
        val wasOpen = window != null
        window = null
        return wasOpen
    }
}

/** All parts of the interface in their places. Call it in BaseGameField.Hud. */
@Composable
fun BoxScope.Hud(hud: HudState) {
    HudMinimap(hud.minimap, hud.themeOf(hud.settings.minimap.skin))
    HudTaskList(hud.journal.tasks, hud.settings.tasks, hud.themeOf(hud.settings.tasks.skin), hud.strings)
    val close: () -> Unit = { hud.close() }
    when (hud.window) {
        null -> Unit
        HudWindow.MAP -> hud.map?.let { HudWorldMap(it, hud.themeOf(hud.settings.map.skin), hud.strings, close) }
        HudWindow.INVENTORY -> HudInventory(hud.inventory, hud.themeOf(hud.settings.inventory.skin), hud.strings, close)
        HudWindow.JOURNAL -> HudJournal(hud.journal, hud.themeOf(hud.settings.journal.skin), hud.strings, close)
    }
    HudNotices(hud.notices, hud.themeOf(hud.settings.notices.skin))
}

/** The map of the planet in the middle of the screen. */
@Composable
fun BoxScope.HudWorldMap(map: WorldMapState, theme: HudTheme, strings: HudStrings, onClose: () -> Unit) = Box(
    Modifier.fillMaxSize().blocksField(), Alignment.Center
) {
    Box(Modifier.fillMaxWidth(map.settings.size / 100f).fillMaxHeight(map.settings.size / 100f)) { theme.WorldMap(map, strings, onClose) }
}

/** A window of its own size. Clicks beside it do not reach the field. */
@Composable
internal fun BoxScope.HudWindowPlace(place: HudPlace, content: @Composable () -> Unit) = Box(Modifier.matchParentSize().blocksField()) {
    Box(Modifier.align(place.anchor.alignment).hudPadding(place)) { content() }
}
