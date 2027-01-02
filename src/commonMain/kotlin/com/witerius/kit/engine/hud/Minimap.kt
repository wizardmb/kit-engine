package com.witerius.kit.engine.hud

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.witerius.kit.engine.controls.blocksField
import com.witerius.kit.engine.entities.Positionable
import com.witerius.kit.engine.fog.FogOfWar
import com.witerius.kit.engine.fog.FogPainter
import com.witerius.kit.engine.math.Projection
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.rendering.terrain.TerrainCache
import com.witerius.kit.engine.rendering.terrain.terrainResolution
import kotlinx.coroutines.Dispatchers

/** What maps show. The game implements it for its world. */
interface MapSource {
    val player: Positionable

    /** Maps look at the ground from the same side as the field. */
    val projection: Projection

    /** Called in the background on several threads at once, so it must not read Compose state. The viewport looks straight from above. */
    fun DrawScope.drawGround(viewport: Viewport)

    /**
     * Calls [visit] for every character in [viewport] except the player. It may also give those who are a little outside.
     * Those who are unique have a color of their own and never become a part of a group.
     */
    fun forEachCharacterIn(viewport: Viewport, visit: (place: WorldPosition, isUnique: Boolean) -> Unit)

    /** Covers the ground that the player has not seen, and hides the characters that are not seen now. Null if there is no fog. */
    val fog: FogOfWar? get() = null
}

/**
 * The minimap of an open field. Create it together with the field, then the zoom stays when the interface is built again.
 *
 * @param uniqueColor see [HudSettings.uniqueColor]
 */
class MinimapState(val source: MapSource, settings: MinimapSettings, uniqueColor: String? = null) {
    internal var uniqueColor by mutableStateOf(uniqueColor)

    var settings by mutableStateOf(settings)
        private set

    /** Index in [MinimapSettings.zooms]. */
    var zoom by mutableIntStateOf(settings.startZoom)
        private set

    /** The player may change it while playing. */
    var characters by mutableStateOf(settings.characters)

    /** How many tiles fit across the map now. */
    val tiles: Int get() = settings.zooms[zoom]

    val canZoomIn: Boolean get() = zoom < settings.zooms.lastIndex
    val canZoomOut: Boolean get() = zoom > 0

    fun zoomIn() {
        if (canZoomIn) zoom++
    }

    fun zoomOut() {
        if (canZoomOut) zoom--
    }

    /** Shows the map with other settings, as in the preview of the editor. */
    fun change(settings: MinimapSettings) {
        val old = this.settings
        if (old == settings) return
        this.settings = settings
        if (old.zooms != settings.zooms || old.startZoom != settings.startZoom) zoom = settings.startZoom
        if (old.characters != settings.characters) characters = settings.characters
    }

    internal val terrain = TerrainCache(dispatcher = Dispatchers.Default)
    internal val characterDots = CharacterDots()
    internal val fogPainter = FogPainter()

    /** The player is always in the middle. */
    internal fun viewport(size: Size): Viewport {
        val middle = source.player.position
        return Viewport(size, Offset(middle.x, middle.y), size.width / tiles, source.projection)
    }
}

/** The minimap in the place from the settings. Call it in BaseGameField.Hud with the theme of the chosen skin. */
@Composable
fun BoxScope.HudMinimap(map: MinimapState, theme: HudTheme) {
    if (!map.settings.isVisible) return
    Box(Modifier.align(map.settings.place.anchor.alignment).hudPadding(map.settings.place).blocksField()) { theme.Minimap(map) }
}

internal fun Modifier.hudPadding(place: HudPlace): Modifier = padding(
    start = if (place.anchor.isLeft) place.x.dp else 0.dp, end = if (place.anchor.isRight) place.x.dp else 0.dp,
    top = if (place.anchor.isTop) place.y.dp else 0.dp, bottom = if (place.anchor.isBottom) place.y.dp else 0.dp
)

internal inline fun MapSource.forEachVisibleIn(viewport: Viewport, crossinline visit: (place: WorldPosition, isUnique: Boolean) -> Unit) {
    val fog = fog
    forEachCharacterIn(viewport) { place, isUnique -> if (fog == null || fog.isVisible(place)) visit(place, isUnique) }
}

/** Only the map itself: the ground, the characters and the player. Scrolling over it changes the zoom. */
@Composable
fun MinimapView(map: MinimapState, colors: HudColors, modifier: Modifier = Modifier) {
    Box(modifier.clipToBounds().pointerInput(map) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type != PointerEventType.Scroll) continue
                val delta = event.changes.first().scrollDelta.y
                if (delta < 0f) map.zoomIn() else if (delta > 0f) map.zoomOut()
                event.changes.forEach { it.consume() }
            }
        }
    }) {
        // The layers are apart, so that the ground is not drawn again when only characters move.
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            if (size.minDimension <= 0f) return@Canvas
            val viewport = map.viewport(size)
            // Edges of turned tiles would be blurred with fewer pixels.
            map.terrain.draw(this, viewport, terrainResolution(viewport.cellSize).coerceIn(8, 64)) { part ->
                with(map.source) { drawGround(part) }
            }
            map.source.fog?.let { map.fogPainter.draw(this, it, viewport) }
            drawRect(colors.mapShade)
        }
        Canvas(Modifier.fillMaxSize()) {
            if (size.minDimension <= 0f) return@Canvas
            val viewport = map.viewport(size)
            map.characterDots.draw(this, map.characters, colors, map.uniqueColor) { mark ->
                map.source.forEachVisibleIn(viewport) { place, isUnique -> mark(viewport.worldToScreen(place), isUnique) }
            }
            drawMapDot(viewport.worldToScreen(map.source.player.position), colors.player, colors.outline, 4f)
        }
    }
}

/** @param radius in dp */
internal fun DrawScope.drawMapDot(at: Offset, color: Color, outline: Color, radius: Float) {
    drawCircle(outline, (radius + 1).dp.toPx(), at)
    drawCircle(color, radius.dp.toPx(), at)
}

/** Draws characters as [MapCharacters] says. Unique ones are above the others. */
internal class CharacterDots {
    private val groups = MarkerGroups()
    private val unique = ArrayList<Offset>()

    /**
     * @param uniqueColor from the settings, null for the color of the theme
     * @param characters passes the places of all characters on the screen
     */
    fun draw(scope: DrawScope, kind: MapCharacters, colors: HudColors, uniqueColor: String?, characters: (mark: (Offset, isUnique: Boolean) -> Unit) -> Unit) = with(scope) {
        if (kind == MapCharacters.NONE) return@with
        unique.clear()
        if (kind == MapCharacters.GROUPS) groups.draw(this, colors) { mark -> characters { at, isUnique -> if (isUnique) unique += at else mark(at) } }
        else characters { at, isUnique -> if (isUnique) unique += at else drawMapDot(at, colors.character, colors.outline, 3f) }
        val color = uniqueColor?.let(::hudColorOf) ?: colors.unique
        for (at in unique) drawMapDot(at, color, colors.outline, 4f)
    }
}

/** The screen is divided into cells, and characters of one cell become one dot in the middle between them. */
internal class MarkerGroups {
    private var columns = 0
    private var counts = IntArray(0)
    private var xs = FloatArray(0)
    private var ys = FloatArray(0)
    private val points = ArrayList<Offset>()

    /** @param characters passes the places of all characters on the screen. Those outside of it are skipped */
    fun draw(scope: DrawScope, colors: HudColors, characters: (mark: (Offset) -> Unit) -> Unit) = with(scope) {
        val cell = CELL.dp.toPx()
        columns = (size.width / cell).toInt() + 1
        val count = columns * ((size.height / cell).toInt() + 1)
        if (counts.size != count) {
            counts = IntArray(count)
            xs = FloatArray(count)
            ys = FloatArray(count)
        } else {
            counts.fill(0)
            xs.fill(0f)
            ys.fill(0f)
        }
        points.clear()
        characters { at ->
            if (at.x >= 0f && at.y >= 0f && at.x < size.width && at.y < size.height) {
                val index = (at.y / cell).toInt() * columns + (at.x / cell).toInt()
                counts[index]++
                xs[index] += at.x
                ys[index] += at.y
            }
        }
        for (i in counts.indices) if (counts[i] > 0) points.add(Offset(xs[i] / counts[i], ys[i] / counts[i]))
        if (points.isNotEmpty()) {
            drawPoints(points, PointMode.Points, colors.outline, 8.dp.toPx(), StrokeCap.Round)
            drawPoints(points, PointMode.Points, colors.character, 6.dp.toPx(), StrokeCap.Round)
        }
    }

    private companion object {
        /** In dp, a little more than a dot. */
        const val CELL = 8
    }
}
