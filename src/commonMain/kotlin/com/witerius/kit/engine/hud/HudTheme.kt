package com.witerius.kit.engine.hud

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Colors of the interface. A theme changes only those it needs. */
data class HudColors(
    /** The player on maps. */
    val player: Color = Color.White,
    /** Other characters on maps. */
    val character: Color = Color(0xFFFFC857),
    /** Around dots on maps, so that they are seen on any ground. */
    val outline: Color = Color(0xFF15161C),
    /** Covers the ground on maps, usually half-transparent, so that dots stand out. */
    val mapShade: Color = Color.Transparent
)

/**
 * How the interface looks. This one is plain: it shows what is needed and adds no decorations.
 *
 * A game extends it and overrides only what has to look different, for example the frame of the minimap:
 * ```
 * object WoodenTheme : HudTheme() {
 *     override val colors = HudColors(player = Color.Red)
 *
 *     @Composable
 *     override fun Minimap(map: MinimapState) = Box(Modifier.background(Color(0xFF6B4A2B)).padding(8.dp)) {
 *         MinimapView(map, colors, Modifier.size(map.settings.size.dp))
 *     }
 * }
 * ```
 * Then it gives the theme a name in a [HudSkin], and the author can choose it in the editor.
 */
open class HudTheme {
    open val colors: HudColors = HudColors()

    /** The map, see [MinimapView], with everything around it. It is put in its place by [HudMinimap]. */
    @Composable
    open fun Minimap(map: MinimapState) = MinimapView(map, colors, Modifier.size(map.settings.size.dp))
}

/**
 * A theme that the author can choose in the editor.
 *
 * @param id must not change later, because `hud.json` refers to it
 * @param name shown in the editor
 */
class HudSkin(val id: String, val name: String, val theme: HudTheme) {
    companion object {
        /** Id of the look without decorations. */
        const val PLAIN = "plain"
    }
}
