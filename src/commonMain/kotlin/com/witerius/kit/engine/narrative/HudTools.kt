package com.witerius.kit.engine.narrative

import com.witerius.kit.engine.hud.HudSettings
import com.witerius.kit.engine.hud.HudSkin
import com.witerius.kit.engine.hud.HudTheme
import com.witerius.kit.engine.hud.MapSource

/**
 * Pass it to the editor, and its settings get pages for the interface of the game.
 * They are saved to `hud.json`, see [NarrativeStore.loadHud].
 *
 * @param standard the interface until the author changes it
 * @param skins what the author can choose from. The first one replaces a skin that the game no longer has
 * @param map shown in previews of maps, usually a piece of the standard world
 */
class HudTools(val standard: HudSettings, val skins: List<HudSkin>, val map: MapSource) {
    init {
        require(skins.isNotEmpty()) { "The interface needs at least one skin" }
    }
}

/** The theme of the skin [id], or of the first one if there is no such skin. */
fun List<HudSkin>.themeOf(id: String): HudTheme = (find { it.id == id } ?: first()).theme
