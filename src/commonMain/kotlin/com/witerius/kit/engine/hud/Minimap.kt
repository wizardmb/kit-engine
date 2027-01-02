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

    /** Calls [visit] for every character in [viewport] except the player. It may also give those who are a little outside. */
    fun forEachCharacterIn(viewport: Viewport, visit: (WorldPosition) -> Unit)
}

/** The minimap of an open field. Create it together with the field, then the zoom stays when the interface is built again. */
class MinimapState(val source: MapSource, settings: MinimapSettings) {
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
    internal val groups = MarkerGroups()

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
            drawRect(colors.mapShade)
        }
        Canvas(Modifier.fillMaxSize()) {
            if (size.minDimension <= 0f) return@Canvas
            val viewport = map.viewport(size)
            when (map.characters) {
                MinimapCharacters.NONE -> Unit
                MinimapCharacters.GROUPS -> map.groups.draw(this, map.source, viewport, colors)
                MinimapCharacters.EVERYONE -> map.source.forEachCharacterIn(viewport) { drawMapDot(viewport.worldToScreen(it), colors.character, colors.outline, 3f) }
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

/** One dot in the average position of the characters of every cell of the screen. */
internal class MarkerGroups {
    private val counts = IntArray(SIDE * SIDE)
    private val xs = FloatArray(counts.size)
    private val ys = FloatArray(counts.size)
    private val points = ArrayList<Offset>(counts.size)

    fun draw(scope: DrawScope, source: MapSource, viewport: Viewport, colors: HudColors) = with(scope) {
        counts.fill(0)
        xs.fill(0f)
        ys.fill(0f)
        points.clear()
        source.forEachCharacterIn(viewport) { position ->
            val at = viewport.worldToScreen(position)
            if (at.x >= 0f && at.y >= 0f && at.x < size.width && at.y < size.height) {
                val column = (at.x / size.width * SIDE).toInt().coerceAtMost(SIDE - 1)
                val row = (at.y / size.height * SIDE).toInt().coerceAtMost(SIDE - 1)
                val index = row * SIDE + column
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
        const val SIDE = 24
    }
}
