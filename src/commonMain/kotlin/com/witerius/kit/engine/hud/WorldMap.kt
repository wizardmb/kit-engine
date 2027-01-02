package com.witerius.kit.engine.hud

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import com.witerius.kit.engine.core.mapChunks
import com.witerius.kit.engine.fog.FogPainter
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.rendering.freezeBitmap
import kotlin.math.pow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A closed world: everything repeats every [side] tiles, and its map has (0, 0) in the middle. */
interface PlanetSource : MapSource {
    /** Length of the planet in tiles. */
    val side: Int

    /** What the map writes about a place, such as the name of the biome. Empty if there is nothing to write. */
    fun nameOf(place: WorldPosition, language: String): String = ""
}

/** The map of the whole planet. */
class WorldMapState(val source: PlanetSource, settings: WorldMapSettings) {
    var settings by mutableStateOf(settings)
        private set

    /** The place in the middle of the map. */
    private var middle by mutableStateOf(Offset.Zero)

    /** With 1 the whole planet fits into the map. */
    private var zoom by mutableFloatStateOf(1f)

    /** The place under the pointer, null if the pointer is not over the planet. */
    var pointed by mutableStateOf<WorldPosition?>(null)
        internal set

    internal val groups = MarkerGroups()
    internal val fogPainter = FogPainter()

    /** Null until it is painted. Then it is kept while the field is open. */
    internal var ground by mutableStateOf<ImageBitmap?>(null)
        private set

    val player: WorldPosition get() = source.player.position.let { onPlanet(it.x, it.y) }

    fun change(settings: WorldMapSettings) {
        this.settings = settings
    }

    fun lookAtEverything() {
        middle = Offset.Zero
        zoom = 1f
        pointed = null
    }

    /** The copy of the place that the map shows. */
    internal fun onPlanet(x: Float, y: Float): WorldPosition {
        val half = source.side / 2f
        return WorldPosition((x + half).mod(source.side.toFloat()) - half, (y + half).mod(source.side.toFloat()) - half)
    }

    internal fun viewport(size: Size): Viewport {
        val half = source.side / 2f
        val corners = listOf(Offset(-half, -half), Offset(half, -half), Offset(-half, half), Offset(half, half)).map(source.projection::toScreen)
        val width = corners.maxOf { it.x } - corners.minOf { it.x }
        val height = corners.maxOf { it.y } - corners.minOf { it.y }
        return Viewport(size, middle, minOf(size.width / width, size.height / height) * zoom, source.projection)
    }

    private fun lookAt(place: WorldPosition) {
        val half = source.side / 2f
        middle = Offset(place.x.coerceIn(-half, half), place.y.coerceIn(-half, half))
    }

    internal fun drag(way: Offset, size: Size) {
        val viewport = viewport(size)
        lookAt(viewport.screenToWorld(Offset(size.width / 2, size.height / 2) - way))
    }

    /** The place under the pointer stays there. */
    internal fun zoom(steps: Float, at: Offset, size: Size) {
        val place = viewport(size).screenToWorld(at)
        zoom = (zoom * ZOOM_STEP.pow(steps)).coerceIn(1f, MAX_ZOOM)
        if (zoom == 1f) return lookAt(WorldPosition(0f, 0f))
        val moved = viewport(size).screenToWorld(at)
        lookAt(WorldPosition(middle.x + place.x - moved.x, middle.y + place.y - moved.y))
    }

    internal fun point(at: Offset?, size: Size) {
        val half = source.side / 2f
        pointed = at?.let { viewport(size).screenToWorld(it) }?.takeIf { it.x >= -half && it.x < half && it.y >= -half && it.y < half }
    }

    /** Paints the whole planet from above. The map turns the picture as it needs. */
    internal suspend fun paint() {
        if (ground != null) return
        ground = withContext(Dispatchers.Default) {
            val side = source.side
            val pixels = minOf(side, MAX_PIXELS)
            val scale = pixels / side.toFloat()
            // Parts are painted on several cores, each into a picture of its own.
            val count = (side + PART - 1) / PART
            val parts = mapChunks(count * count, 1) { from, until ->
                (from..<until).map { index ->
                    val picture = ImageBitmap(PART, PART)
                    val size = Size(PART.toFloat(), PART.toFloat())
                    val center = Offset((index % count + .5f) * PART - side / 2f, (index / count + .5f) * PART - side / 2f)
                    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(picture), size) {
                        with(source) { drawGround(Viewport(size, center, 1f)) }
                    }
                    picture
                }
            }.flatten()
            ImageBitmap(pixels, pixels).also { whole ->
                CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(whole), Size(pixels.toFloat(), pixels.toFloat())) {
                    withTransform({ scale(scale, scale, Offset.Zero) }) {
                        parts.forEachIndexed { i, part -> drawImage(part, Offset(i % count * PART.toFloat(), i / count * PART.toFloat())) }
                    }
                }
                whole.freezeBitmap()
            }
        }
    }

    private companion object {
        const val MAX_ZOOM = 6f
        const val ZOOM_STEP = 1.2f
        const val MAX_PIXELS = 2048

        /** Side of a part in tiles and in pixels. */
        const val PART = 128
    }
}

/** Only the map itself: the planet, the characters and the player. The wheel changes the zoom, and a drag moves the map. */
@Composable
fun WorldMapView(map: WorldMapState, colors: HudColors, modifier: Modifier = Modifier) {
    LaunchedEffect(map) { map.paint() }
    Box(
        modifier.clipToBounds().pointerInput(map) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    val at = event.changes.first().position
                    when (event.type) {
                        PointerEventType.Scroll -> {
                            map.zoom(-event.changes.first().scrollDelta.y, at, size.toSize())
                            event.changes.forEach { it.consume() }
                        }
                        PointerEventType.Move, PointerEventType.Enter -> map.point(at, size.toSize())
                        PointerEventType.Exit -> map.point(null, size.toSize())
                    }
                }
            }
        }.pointerInput(map) {
            detectDragGestures { change, way ->
                change.consume()
                map.drag(way, size.toSize())
            }
        }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            if (size.minDimension <= 0f) return@Canvas
            val viewport = map.viewport(size)
            map.ground?.let { drawPlanet(it, map.source.side, viewport) }
            map.source.fog?.let { fog -> clipPath(planetShape(map.source.side, viewport)) { map.fogPainter.draw(this, fog, viewport) } }
            val characters = map.settings.characters
            if (characters != MapCharacters.NONE) {
                val visit: ((Offset) -> Unit) -> Unit = { mark ->
                    // All of them are not farther than half of the planet from the player.
                    val side = map.source.side.toFloat()
                    val around = map.source.player.position
                    map.source.forEachVisibleIn(Viewport(Size(side, side), Offset(around.x, around.y), 1f)) {
                        val at = viewport.worldToScreen(map.onPlanet(it.x, it.y))
                        if (at.x >= 0f && at.y >= 0f && at.x < size.width && at.y < size.height) mark(at)
                    }
                }
                if (characters == MapCharacters.GROUPS) map.groups.draw(this, colors, visit) else visit { drawMapDot(it, colors.character, colors.outline, 3f) }
            }
            drawMapDot(viewport.worldToScreen(map.player), colors.player, colors.outline, 6f)
        }
    }
}

/** The fog repeats around the planet, and the map must not show that. */
private fun planetShape(side: Int, viewport: Viewport) = Path().apply {
    val half = side / 2f
    for ([i, corner] in listOf(WorldPosition(-half, -half), WorldPosition(half, -half), WorldPosition(half, half), WorldPosition(-half, half)).withIndex()) {
        val at = viewport.worldToScreen(corner)
        if (i == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y)
    }
    close()
}

private fun DrawScope.drawPlanet(ground: ImageBitmap, side: Int, viewport: Viewport) {
    val corner = WorldPosition(-side / 2f, -side / 2f)
    withTransform({ transform(viewport.groundMatrix(corner, side / ground.width.toFloat())) }) {
        drawImage(ground, IntOffset.Zero, IntSize(ground.width, ground.height), filterQuality = FilterQuality.Medium)
    }
}
