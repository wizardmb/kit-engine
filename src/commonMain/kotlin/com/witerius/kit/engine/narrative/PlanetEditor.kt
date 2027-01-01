package com.witerius.kit.engine.narrative

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.witerius.kit.engine.world.PlanetMap
import com.witerius.kit.engine.world.WorldView

/** The map of the planet, painted with biomes. Nothing changes until Save. */
@Composable
internal fun PlanetEditor(state: NarrativeEditorState, tools: WorldTools, strings: NarrativeStrings, onClose: () -> Unit) {
    val world = state.world ?: tools.standard
    val codes = state.codes(state.language.code)
    var map by remember { mutableStateOf(world.map) }
    /** What was cut off when the planet became smaller, by the distance from the middle. */
    val cut = remember { HashMap<IntOffset, String>() }
    var brush by remember { mutableStateOf(world.biomes.first().id) }
    val pictures = world.biomes.associate {
        it.id to key(it.id) { biomePicture(tools, it, WorldView.TOP_DOWN, IntSize(BIOME_PICTURE, BIOME_PICTURE), 8f) }
    }

    fun resize(size: Int) {
        val old = map
        for (y in 0 until old.size) for (x in 0 until old.size) cut[IntOffset(x - old.size / 2, y - old.size / 2)] = old.areas[y][x]
        val grown = old.resized(size)
        map = PlanetMap.of(size) { x, y -> cut[IntOffset(x - size / 2, y - size / 2)] ?: grown.areas[y][x] }
    }

    val shape = RoundedCornerShape(14.dp)
    Modal({ if (map == world.map) onClose() }) {
        Row(
            Modifier.fillMaxSize().padding(24.dp).clip(shape).background(EditorColors.panel).border(1.dp, EditorColors.line, shape)
        ) {
            Column(Modifier.width(320.dp).fillMaxHeight().background(EditorColors.board).padding(16.dp), Arrangement.spacedBy(12.dp)) {
                Label(strings.planet, size = 17, bold = true)
                Label(strings.planetHint, color = EditorColors.muted, size = 13)
                Label(strings.planetSize, color = EditorColors.muted, size = 12)
                SegmentSwitch(
                    PlanetMap.SIZES, map.size, { "$it×$it" }, { EditorColors.of(NarrativeCardType.DIALOGUE) }, ::resize, Modifier.fillMaxWidth()
                )
                TextButton(strings.fillRandomly, {
                    cut.clear()
                    map = PlanetMap.random(map.size, world.biomes.map { it.id })
                })
                Label(strings.biomes, color = EditorColors.muted, size = 12)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
                    for (biome in world.biomes) key(biome.id) {
                        Chip(
                            { Thumbnail(pictures[biome.id], 28.dp) }, "${biome.name(codes)} (${map.count(biome.id)})", biome.id == brush, Modifier.fillMaxWidth()
                        ) { brush = biome.id }
                    }
                }
                state.errorText(strings)?.let { Label(it, color = EditorColors.danger) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(strings.save, { if (state.saveWorld(world.copy(map = map))) onClose() }, primary = true)
                    TextButton(strings.cancel, onClose)
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight().padding(20.dp), Alignment.Center) {
                val paint by rememberUpdatedState { at: Offset, side: Int ->
                    val x = (at.x / side * map.size).toInt()
                    val y = (at.y / side * map.size).toInt()
                    if (at.x >= 0f && at.y >= 0f && x < map.size && y < map.size) map = map.with(x, y, brush)
                }
                Canvas(
                    Modifier.aspectRatio(1f).fillMaxSize().semantics { contentDescription = strings.planet }.pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            paint(down.position, size.width)
                            drag(down.id) {
                                it.consume()
                                paint(it.position, size.width)
                            }
                        }
                    }
                ) {
                    val side = size.width / map.size
                    val gap = 1.dp.toPx()
                    for (y in 0 until map.size) for (x in 0 until map.size) {
                        val image = pictures[map.areas[y][x]] ?: continue
                        drawImage(
                            image, dstOffset = IntOffset((x * side + gap).toInt(), (y * side + gap).toInt()),
                            dstSize = IntSize((side - 2 * gap).toInt(), (side - 2 * gap).toInt())
                        )
                    }
                    val radius = (side * .16f).coerceAtMost(14.dp.toPx())
                    drawCircle(EditorColors.board, radius, center)
                    drawCircle(Color.White, radius, center, style = Stroke(2.dp.toPx()))
                    drawCircle(EditorColors.start, radius * .5f, center)
                }
            }
        }
    }
}
