package com.witerius.kit.engine.hud

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Colors of the interface. A theme changes only those it needs. */
data class HudColors(
    /** Of windows. */
    val background: Color = Color(0xF01B1C22),
    /** Borders of windows and of their parts. */
    val line: Color = Color(0xFF5A5D6B),
    val title: Color = Color.White,
    val text: Color = Color(0xFFE6E7EC),
    /** Less important text. */
    val muted: Color = Color(0xFFA3A8BA),
    /** The player on maps. */
    val player: Color = Color.White,
    /** Other characters on maps. */
    val character: Color = Color(0xFFFFC857),
    /** Around dots on maps, so that they are seen on any ground. */
    val outline: Color = Color(0xFF15161C),
    /** Covers the ground on the minimap, usually half-transparent, so that dots stand out. */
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
    open val titleStyle: TextStyle = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    open val textStyle: TextStyle = TextStyle(fontSize = 15.sp)

    /** The frame of every large window: the map and so on. The size of the window is set by [modifier]. */
    @Composable
    open fun Window(title: String, strings: HudStrings, onClose: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) = Column(
        modifier.background(colors.background).border(1.dp, colors.line).padding(16.dp), Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText(title, Modifier.weight(1f), titleStyle.copy(colors.title))
            CloseButton(strings, onClose)
        }
        content()
    }

    @Composable
    open fun CloseButton(strings: HudStrings, onClose: () -> Unit) = Canvas(
        // The keyboard has to stay with the field.
        Modifier.size(28.dp).focusProperties { canFocus = false }.clickable(onClick = onClose).semantics { contentDescription = strings.close }
    ) {
        val arm = 7.dp.toPx()
        for (side in listOf(-1f, 1f)) drawLine(colors.text, center - Offset(arm, side * arm), center + Offset(arm, side * arm), 2.dp.toPx())
    }

    /** The map, see [MinimapView], with everything around it. It is put in its place by [HudMinimap]. */
    @Composable
    open fun Minimap(map: MinimapState) = MinimapView(map, colors, Modifier.size(map.settings.size.dp))

    /** The map of the planet, see [WorldMapView]. It has to fill all the room it gets. */
    @Composable
    open fun WorldMap(map: WorldMapState, strings: HudStrings, onClose: () -> Unit) = Window(strings.map, strings, onClose, Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { WorldMapView(map, colors, Modifier.fillMaxSize()) }
            val pointed = map.pointed?.takeIf { map.source.fog?.isExplored(it) != false }?.let { map.source.nameOf(it, strings.code) }.orEmpty()
            val here = map.source.nameOf(map.player, strings.code)
            BasicText(
                pointed.ifEmpty { if (here.isEmpty()) "" else strings.youAreHere(here) }, style = textStyle.copy(colors.muted),
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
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
