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
enum class HudWindow { MAP }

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

    val minimap = MinimapState(source, settings.minimap)

    /** Null if the world has no edges or the author has turned the map off. */
    val map: WorldMapState? = (source as? PlanetSource)?.takeIf { settings.map.isVisible }?.let { WorldMapState(it, settings.map) }

    /** Opens the window instead of the one that is open now, or closes it. */
    fun toggle(window: HudWindow) {
        if (this.window == window) this.window = null
        else if (window != HudWindow.MAP || map != null && isMapAllowed()) {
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
    when (hud.window) {
        null -> Unit
        HudWindow.MAP -> hud.map?.let { HudWorldMap(it, hud.themeOf(hud.settings.map.skin), hud.strings) { hud.close() } }
    }
}

/** The map of the planet in the middle of the screen. */
@Composable
fun BoxScope.HudWorldMap(map: WorldMapState, theme: HudTheme, strings: HudStrings, onClose: () -> Unit) = Box(
    Modifier.fillMaxSize().blocksField(), Alignment.Center
) {
    Box(Modifier.fillMaxWidth(map.settings.size / 100f).fillMaxHeight(map.settings.size / 100f)) { theme.WorldMap(map, strings, onClose) }
}
