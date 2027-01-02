@file:OptIn(ExperimentalLayoutApi::class)

package com.witerius.kit.engine.narrative

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.witerius.kit.engine.hud.HudAnchor
import com.witerius.kit.engine.hud.HudMinimap
import com.witerius.kit.engine.hud.HudPlace
import com.witerius.kit.engine.hud.HudStrings
import com.witerius.kit.engine.hud.HudTheme
import com.witerius.kit.engine.hud.HudWorldMap
import com.witerius.kit.engine.hud.MapSource
import com.witerius.kit.engine.hud.MapCharacters
import com.witerius.kit.engine.hud.MinimapSettings
import com.witerius.kit.engine.hud.MinimapState
import com.witerius.kit.engine.hud.hudColorOf
import com.witerius.kit.engine.hud.PlanetSource
import com.witerius.kit.engine.hud.WorldMapSettings
import com.witerius.kit.engine.hud.WorldMapState
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.rendering.terrain.TerrainCache
import com.witerius.kit.engine.rendering.terrain.terrainResolution
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers

/** Zooms that the author can choose from. */
private val ZOOMS = listOf(192, 96, 48, 24, 12)

/** They are seen on any ground and differ from the dots of the player and of the others. */
private val UNIQUE_COLORS = listOf("#FF4FD8", "#FF4B4B", "#FF8A1F", "#B06CFF", "#3D8BFF", "#21E6E6", "#7CFF3D")

/** The picture shows a screen of this size in dp. */
private const val SCREEN_WIDTH = 1920f
private const val SCREEN_HEIGHT = 1080f

@Composable
internal fun MinimapPage(
    tools: HudTools, minimap: MinimapSettings, uniqueColor: String?, strings: NarrativeStrings, onUniqueColor: (String?) -> Unit, onChange: (MinimapSettings) -> Unit
) {
    Label(strings.minimapHint, color = EditorColors.muted, size = 13)
    VisibilityRow(strings.isShown, minimap.isVisible, { onChange(minimap.copy(isVisible = it)) }, strings, minimap != tools.standard.minimap) { onChange(tools.standard.minimap) }

    val map = remember(tools) { MinimapState(tools.map, minimap) }.also {
        it.change(minimap)
        it.uniqueColor = uniqueColor
    }
    HudPreview(tools.map, minimap.place, Size(minimap.size.toFloat(), minimap.size.toFloat()), { onChange(minimap.copy(place = it)) }) { HudMinimap(map, tools.skins.themeOf(minimap.skin)) }

    SkinPicker(tools, minimap.skin, strings) { onChange(minimap.copy(skin = it)) }
    PlaceFields(minimap.place, strings) { onChange(minimap.copy(place = it)) }
    NumberSlider(strings.sizeOfMap, minimap.size, MinimapSettings.SIZES) { onChange(minimap.copy(size = it)) }

    FieldGroup(strings.zoomsOfMap) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for (zoom in (ZOOMS + minimap.zooms).distinct().sortedDescending()) Checkbox("$zoom", zoom in minimap.zooms) { isOn ->
                val zooms = if (isOn) (minimap.zooms + zoom).sortedDescending() else minimap.zooms - zoom
                // The map needs at least one zoom.
                if (zooms.isNotEmpty()) {
                    val start = zooms.indexOf(minimap.zooms[minimap.startZoom]).takeIf { it >= 0 } ?: minimap.startZoom.coerceAtMost(zooms.lastIndex)
                    onChange(minimap.copy(zooms = zooms, startZoom = start))
                }
            }
        }
    }
    FieldGroup(strings.firstZoom) {
        SegmentSwitch(minimap.zooms.indices.toList(), minimap.startZoom, { "${minimap.zooms[it]}" }, { selectedColor }, { onChange(minimap.copy(startZoom = it)) }, Modifier.fillMaxWidth())
    }
    CharactersPicker(minimap.characters, strings) { onChange(minimap.copy(characters = it)) }
    if (minimap.characters != MapCharacters.NONE) UniqueColorPicker(uniqueColor, tools.skins.themeOf(minimap.skin), strings, onUniqueColor)
}

/** The map of the planet, in the preview with everybody from the preview. */
@Composable
internal fun WorldMapPage(
    tools: HudTools, source: PlanetSource, settings: WorldMapSettings, uniqueColor: String?, isCameraFree: Boolean, strings: NarrativeStrings,
    onUniqueColor: (String?) -> Unit, onChange: (WorldMapSettings) -> Unit
) {
    Label(strings.worldMapHint, color = EditorColors.muted, size = 13)
    if (isCameraFree) Label(strings.worldMapNeedsCharacter, color = EditorColors.danger, size = 13)
    VisibilityRow(strings.canBeOpened, settings.isVisible, { onChange(settings.copy(isVisible = it)) }, strings, settings != tools.standard.map) { onChange(tools.standard.map) }

    val map = remember(source) { WorldMapState(source, settings) }.also {
        it.change(settings)
        it.uniqueColor = uniqueColor
    }
    HudPreview(source) { if (settings.isVisible) HudWorldMap(map, tools.skins.themeOf(settings.skin), HudStrings.of(strings.code)) {} }

    SkinPicker(tools, settings.skin, strings) { onChange(settings.copy(skin = it)) }
    NumberSlider(strings.sizeOfWindow, settings.size, WorldMapSettings.SIZES) { onChange(settings.copy(size = it)) }
    CharactersPicker(settings.characters, strings) { onChange(settings.copy(characters = it)) }
    if (settings.characters != MapCharacters.NONE) UniqueColorPicker(uniqueColor, tools.skins.themeOf(settings.skin), strings, onUniqueColor)
}

@Composable
internal fun VisibilityRow(
    name: String, isVisible: Boolean, onVisible: (Boolean) -> Unit, strings: NarrativeStrings, isChanged: Boolean, onReset: () -> Unit
) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    Checkbox(name, isVisible, onChange = onVisible)
    TextButton(strings.standardSettings, onReset, enabled = isChanged)
}

private val selectedColor = EditorColors.of(NarrativeCardType.DIALOGUE)

@Composable
internal fun FieldGroup(title: String, content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Label(title, color = EditorColors.muted, size = 12)
    content()
}

@Composable
internal fun CharactersPicker(selected: MapCharacters, strings: NarrativeStrings, onChange: (MapCharacters) -> Unit) = FieldGroup(strings.charactersOnMap) {
    SegmentSwitch(MapCharacters.entries, selected, {
        when (it) {
            MapCharacters.NONE -> strings.charactersNone
            MapCharacters.GROUPS -> strings.charactersGroups
            MapCharacters.EVERYONE -> strings.charactersEveryone
        }
    }, { selectedColor }, onChange, Modifier.fillMaxWidth())
}

/** The first one is the color of the skin. */
@Composable
private fun UniqueColorPicker(selected: String?, theme: HudTheme, strings: NarrativeStrings, onChange: (String?) -> Unit) {
    val texts = HudPageStrings.of(strings.code)
    FieldGroup(texts.uniqueColor) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            for (color in listOf(null) + (UNIQUE_COLORS + listOfNotNull(selected)).distinct()) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).clickable { onChange(color) }
                        .border(2.dp, if (color == selected) EditorColors.accent else EditorColors.line, CircleShape)
                        .semantics { contentDescription = color ?: texts.uniqueColorOfSkin },
                    contentAlignment = Alignment.Center
                ) { Box(Modifier.size(20.dp).background(color?.let(::hudColorOf) ?: theme.colors.unique, CircleShape)) }
                if (color == null) Label(texts.uniqueColorOfSkin, size = 13)
            }
        }
        Label(texts.uniqueColorHint, color = EditorColors.muted, size = 12)
    }
}

@Composable
internal fun SkinPicker(tools: HudTools, skin: String, strings: NarrativeStrings, onChange: (String) -> Unit) = FieldGroup(strings.skin) {
    val selected = tools.skins.find { it.id == skin } ?: tools.skins.first()
    // A button that changes nothing looks broken.
    if (tools.skins.size > 1) SegmentSwitch(tools.skins, selected, { it.name }, { selectedColor }, { onChange(it.id) }, Modifier.fillMaxWidth())
    else {
        Label(selected.name)
        Label(HudPageStrings.of(strings.code).oneSkin, color = EditorColors.muted, size = 12)
    }
}

/** Nine places of the screen and distances from its edges. */
@Composable
internal fun PlaceFields(place: HudPlace, strings: NarrativeStrings, onChange: (HudPlace) -> Unit) = FieldGroup(strings.place) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (row in HudAnchor.entries.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (anchor in row) {
                    val isSelected = anchor == place.anchor
                    val shape = RoundedCornerShape(5.dp)
                    Box(
                        Modifier.size(36.dp, 24.dp).clip(shape).background(if (isSelected) EditorColors.accent else EditorColors.field)
                            .border(1.dp, EditorColors.line, shape)
                            .semantics {
                                contentDescription = anchor.name
                                selected = isSelected
                            }
                            .clickable { onChange(place.copy(anchor = anchor)) }
                    )
                }
            }
        }
        Column(Modifier.weight(1f)) {
            NumberSlider(strings.distanceX, place.x, HudPlace.OFFSETS, place.anchor.isLeft || place.anchor.isRight) { onChange(place.copy(x = it)) }
            NumberSlider(strings.distanceY, place.y, HudPlace.OFFSETS, place.anchor.isTop || place.anchor.isBottom) { onChange(place.copy(y = it)) }
        }
    }
}

@Composable
internal fun NumberSlider(name: String, value: Int, range: IntRange, enabled: Boolean = true, onChange: (Int) -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Label(name, Modifier.width(190.dp), if (enabled) EditorColors.text else EditorColors.muted, size = 13, maxLines = 2)
        Slider(name, value - range.first, range.last - range.first, {}, { onChange(it + range.first) }, Modifier.weight(1f), enabled)
        Label("$value", Modifier.width(44.dp), size = 13)
    }

/**
 * A screen of the game made smaller, with [content] on it exactly as the game shows it.
 * A drag moves the content, and it stays at the nearest edge or corner of the screen.
 *
 * @param place null if the content cannot be moved
 * @param contentSize in dp
 */
@Composable
internal fun HudPreview(
    source: MapSource, place: HudPlace? = null, contentSize: Size = Size.Zero, onMove: (HudPlace) -> Unit = {}, content: @Composable BoxScope.() -> Unit
) {
    val terrain = remember(source) { TerrainCache(dispatcher = Dispatchers.Default) }
    var width by remember { mutableIntStateOf(0) }
    /** How far the content has been dragged, in pixels. */
    var drag by remember { mutableStateOf(Offset.Zero) }
    val currentPlace by rememberUpdatedState(place)
    val move by rememberUpdatedState(onMove)
    val currentSize by rememberUpdatedState(contentSize)
    Box(
        Modifier.fillMaxWidth().aspectRatio(SCREEN_WIDTH / SCREEN_HEIGHT).clip(RoundedCornerShape(8.dp)).background(EditorColors.field)
            .onSizeChanged { width = it.width }.clipToBounds()
    ) {
        if (width == 0) return@Box
        val scale = width / SCREEN_WIDTH
        Canvas(Modifier.fillMaxSize()) {
            val middle = source.player.position
            val viewport = Viewport(size, Offset(middle.x, middle.y), 64f * scale, source.projection)
            terrain.draw(this, viewport, terrainResolution(viewport.cellSize).coerceIn(8, 64)) { part -> with(source) { drawGround(part) } }
            drawRect(Color.Black.copy(alpha = .25f))
        }
        Box(Modifier.fillMaxSize().graphicsLayer {
            translationX = drag.x
            translationY = drag.y
        }) {
            CompositionLocalProvider(LocalDensity provides Density(scale)) { content() }
        }
        // Over the content, because its own buttons would do nothing useful here.
        Box(if (place == null) Modifier.fillMaxSize().pointerInput(Unit) { } else Modifier.fillMaxSize().pointerInput(Unit) {
            detectDragGestures(
                onDragEnd = {
                    currentPlace?.let { move(it.movedBy(drag * (SCREEN_WIDTH / size.width), currentSize)) }
                    drag = Offset.Zero
                },
                onDragCancel = { drag = Offset.Zero }
            ) { change, amount ->
                change.consume()
                drag += amount
            }
        })
    }
}

/** The content of the [size] is dragged along the [way], both in dp. It gets the anchor of that third of the screen where its middle is now. */
internal fun HudPlace.movedBy(way: Offset, size: Size): HudPlace {
    /** Returns the third and the distance from its edge. */
    fun along(third: Int, offset: Int, way: Float, length: Float, screen: Float): Pair<Int, Int> {
        val start = way + when (third) {
            0 -> offset.toFloat()
            1 -> (screen - length) / 2
            else -> screen - length - offset
        }
        val next = ((start + length / 2) / screen * 3).toInt().coerceIn(0, 2)
        val distance = when (next) {
            0 -> start.roundToInt()
            1 -> offset
            else -> (screen - length - start).roundToInt()
        }
        return next to distance.coerceIn(HudPlace.OFFSETS)
    }
    val [column, newX] = along(anchor.ordinal % 3, x, way.x, size.width, SCREEN_WIDTH)
    val [row, newY] = along(anchor.ordinal / 3, y, way.y, size.height, SCREEN_HEIGHT)
    return HudPlace(HudAnchor.entries[row * 3 + column], newX, newY)
}
