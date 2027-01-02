@file:OptIn(ExperimentalLayoutApi::class)

package com.witerius.kit.engine.narrative

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.witerius.kit.engine.movement.MovementType
import com.witerius.kit.engine.world.BiomeGroup
import com.witerius.kit.engine.world.ObstacleRules
import com.witerius.kit.engine.world.WorldBiome
import com.witerius.kit.engine.world.WorldSettings
import com.witerius.kit.engine.world.WorldView
import com.witerius.kit.engine.world.withShare
import com.witerius.kit.engine.world.withoutPart
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Of a picture of a biome in lists and on the map, in pixels. */
internal const val BIOME_PICTURE = 128

private val PREVIEW_SIZE = IntSize(1360, 480)

/** A drag of a slider changes the biome many times a second. */
private val DRAWING_PAUSE = 60.milliseconds

private val PLANET_PAUSE = 200.milliseconds

/** Digits that always fit into a Long. */
private const val SEED_LENGTH = 18

/** Above this nature and decorations would leave no room to walk. */
private const val MAX_DENSITY = 60

/** Of a group that had nothing to show, so that the first added part can be seen at once. */
private const val FIRST_DENSITY = 5

/** Everything the biome shows, as the game draws it. While a new picture is being drawn, the last one stays. */
@Composable
internal fun biomePicture(tools: WorldTools, biome: WorldBiome, view: WorldView, size: IntSize, tileSize: Float, variant: Int = 0): ImageBitmap? {
    // Names and borders do not change the picture.
    val look = biome.copy(names = emptyMap(), passableFor = ObstacleRules.WAYS)
    val image by produceState<ImageBitmap?>(null, tools, look, view, variant) {
        delay(DRAWING_PAUSE)
        value = withContext(Dispatchers.Default) { tools.preview.draw(look, view, variant, size, tileSize) }
    }
    return image
}

@Composable
internal fun BiomeThumbnail(tools: WorldTools, biome: WorldBiome, side: Dp) = key(biome.id) {
    Thumbnail(biomePicture(tools, biome, WorldView.TOP_DOWN, IntSize(BIOME_PICTURE, BIOME_PICTURE), 8f), side)
}

@Composable
internal fun Thumbnail(image: ImageBitmap?, side: Dp) =
    Canvas(Modifier.size(side).clip(RoundedCornerShape(6.dp)).background(EditorColors.field)) {
        if (image != null) drawFitted(image, Offset.Zero, size)
    }

/** The view of the field and everything biomes consist of. */
@Composable
internal fun WorldPage(
    tools: WorldTools, world: WorldSettings, language: NarrativeLanguage, codes: List<String>, strings: NarrativeStrings,
    selectedId: String, onSelect: (String) -> Unit, onDelete: (WorldBiome) -> Unit, onPlanet: () -> Unit, seed: Long?, onSeed: (Long?) -> Unit,
    difficulty: @Composable () -> Unit, onChange: (WorldSettings) -> Unit
) {
    Label(strings.worldHint, color = EditorColors.muted, size = 13)
    TextButton(strings.openPlanet, onPlanet, primary = true)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Label(strings.worldView, color = EditorColors.muted, size = 12)
        SegmentSwitch(WorldView.entries, world.view, {
            when (it) {
                WorldView.ISOMETRIC -> strings.viewIsometric
                WorldView.SQUASHED -> strings.viewSquashed
                WorldView.TOP_DOWN -> strings.viewTopDown
            }
        }, { EditorColors.of(NarrativeCardType.DIALOGUE) }, { onChange(world.copy(view = it)) }, Modifier.fillMaxWidth())
    }

    difficulty()
    SeedFields(tools, world, seed, strings, onSeed, onChange)
    ObstacleFields(tools, world, strings, onChange)

    val biome = world.biome(selectedId) ?: world.biomes.first()
    var isAdding by remember { mutableStateOf(false) }
    Label(strings.biomes, size = 16, bold = true)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (option in world.biomes) key(option.id) {
            Chip({ BiomeThumbnail(tools, option, 28.dp) }, option.name(codes), option.id == biome.id) { onSelect(option.id) }
        }
        GlyphButton(if (isAdding) Glyph.CLOSE else Glyph.PLUS, { isAdding = !isAdding }, Modifier.padding(top = 5.dp))
    }
    val missing = tools.standard.biomes.filter { world.biome(it.id) == null }
    if (missing.isNotEmpty()) TextButton(strings.standardBiomes, { onChange(world.copy(biomes = world.biomes + missing)) })
    if (isAdding) NewEntry(strings.newBiome, strings.newBiomeHint, world.biomes.map { it.id }, language, strings) { id, names ->
        onChange(world.copy(biomes = world.biomes + biome.copy(id = id, names = names)))
        onSelect(id)
        isAdding = false
    }

    key(biome.id) { BiomeFields(tools, world, biome, language, codes, strings, onDelete) { onChange(world.with(it)) } }
}

/** The number that the world grows from, and what has grown. */
@Composable
private fun SeedFields(
    tools: WorldTools, world: WorldSettings, seed: Long?, strings: NarrativeStrings, onSeed: (Long?) -> Unit, onChange: (WorldSettings) -> Unit
) = Row(
    Modifier.fillMaxWidth().background(EditorColors.board, RoundedCornerShape(8.dp)).padding(12.dp), Arrangement.spacedBy(12.dp)
) {
    var isShuffled by remember { mutableStateOf(false) }
    Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
        Label(strings.seed, size = 16, bold = true)
        Label(strings.seedHint, color = EditorColors.muted, size = 12)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InputField(
                "", seed?.toString().orEmpty(), { text -> onSeed(text.filter { it in '0'..'9' }.take(SEED_LENGTH).toLongOrNull()) },
                Modifier.weight(1f), placeholder = strings.noSeed
            )
            TextButton(strings.newSeed, {
                onSeed(NarrativeStore.newSeed())
                if (isShuffled) onChange(world.shuffled())
            })
        }
        Checkbox(strings.shuffleAreas, isShuffled, small = true) { isShuffled = it }
    }
    val preview = tools.planet
    if (preview != null && seed != null) {
        // Nothing else changes the ground, and painting the planet takes a while.
        val look = WorldSettings(biomes = world.biomes.map { WorldBiome(it.id, ground = it.ground) }, map = world.map, seed = seed)
        val picture by produceState<ImageBitmap?>(null, preview, look) {
            delay(PLANET_PAUSE)
            value = withContext(Dispatchers.Default) { preview.draw(look) }
        }
        Thumbnail(picture, 220.dp)
    }
}

/** Whom each tree, stone and so on lets through. The list is long, so it is folded at first. */
@Composable
private fun ObstacleFields(tools: WorldTools, world: WorldSettings, strings: NarrativeStrings, onChange: (WorldSettings) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Label(strings.obstacles, size = 16, bold = true)
        TextButton(if (isOpen) strings.hideObstacles else strings.showObstacles, { isOpen = !isOpen })
    }
    if (!isOpen) return
    Column(
        Modifier.fillMaxWidth().background(EditorColors.board, RoundedCornerShape(8.dp)).padding(12.dp), Arrangement.spacedBy(8.dp)
    ) {
        Label(strings.obstaclesHint, color = EditorColors.muted, size = 12)
        for (part in tools.parts) if (part.group != BiomeGroup.GROUND) key(part.id) {
            val rules = world.rulesOf(part.id, tools.standard)
            fun change(changed: ObstacleRules) = onChange(world.copy(obstacles = world.obstacles + (part.id to changed)))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Thumbnail(partPicture(part), 36.dp)
                Label(part.name, Modifier.width(92.dp), size = 13, maxLines = 2)
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WayBoxes(rules.passableFor, strings) { change(rules.copy(passableFor = it)) }
                    Checkbox(strings.canBePushed, rules.isMovable, small = true) { change(rules.copy(isMovable = it)) }
                }
                Box(Modifier.size(28.dp)) {
                    if (part.id in world.obstacles && rules != tools.standard.rulesOf(part.id, tools.standard))
                        GlyphButton(Glyph.CLOSE, { onChange(world.copy(obstacles = world.obstacles - part.id)) })
                }
            }
        }
    }
}

/** A checkbox for every way to get through a place. Put them in a row. */
@Composable
internal fun WayBoxes(passableFor: Set<MovementType>, strings: NarrativeStrings, onChange: (Set<MovementType>) -> Unit) {
    for (way in ObstacleRules.WAYS) key(way) {
        val name = when (way) {
            MovementType.WALK -> strings.canWalk
            MovementType.SWIM -> strings.canSwim
            MovementType.FLY -> strings.canFly
            else -> strings.canBurrow
        }
        Checkbox(name, way in passableFor, small = true) { isPassable -> onChange(ObstacleRules.WAYS.filterTo(LinkedHashSet()) { if (it == way) isPassable else it in passableFor }) }
    }
}

@Composable
private fun BiomeFields(
    tools: WorldTools, world: WorldSettings, biome: WorldBiome, language: NarrativeLanguage, codes: List<String>, strings: NarrativeStrings,
    onDelete: (WorldBiome) -> Unit, onChange: (WorldBiome) -> Unit
) {
    var variant by remember { mutableIntStateOf(0) }
    val preview = biomePicture(tools, biome, world.view, PREVIEW_SIZE, 40f, variant)
    Box(Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(8.dp)).background(EditorColors.field)) {
        if (preview != null) Canvas(Modifier.fillMaxSize()) { drawCovering(preview) }
        TextButton(strings.anotherPlace, { variant++ }, Modifier.align(Alignment.BottomEnd).padding(8.dp))
    }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // A field of another language must not take over the cursor and the undo history.
        key(language.code) {
            InputField(
                "${strings.parameterName} (${language.name}), id: ${biome.id}", biome.names[language.code].orEmpty(),
                { onChange(biome.copy(names = biome.names.with(language, it))) }, Modifier.weight(1f), placeholder = biome.name(codes)
            )
        }
        val standard = tools.standard.biome(biome.id)
        if (standard != null) TextButton(strings.resetBiome, { onChange(standard) }, enabled = standard != biome)
        if (world.biomes.size > 1) TextButton(strings.deleteBiome, { onDelete(biome) }, color = EditorColors.danger)
    }
    Column(
        Modifier.fillMaxWidth().background(EditorColors.board, RoundedCornerShape(8.dp)).padding(12.dp), Arrangement.spacedBy(8.dp)
    ) {
        Label(strings.biomeAccess, bold = true)
        Label(strings.biomeAccessHint, color = EditorColors.muted, size = 12)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WayBoxes(biome.passableFor, strings) { onChange(biome.copy(passableFor = it)) }
        }
    }
    for (group in BiomeGroup.entries) key(group) { GroupFields(tools, biome, group, strings, onChange) }
}

@Composable
private fun GroupFields(tools: WorldTools, biome: WorldBiome, group: BiomeGroup, strings: NarrativeStrings, onChange: (WorldBiome) -> Unit) {
    val parts = biome.parts(group)
    val others = tools.parts.filter { it.group == group && it.id !in parts }
    // The game has nothing of this kind to offer.
    if (parts.isEmpty() && others.isEmpty()) return
    var isAdding by remember { mutableStateOf(false) }
    /** A drag starts from these shares, otherwise small ones would be lost on the way to 100 and back. */
    var atStart by remember { mutableStateOf(parts) }
    fun change(changed: Map<String, Int>) = onChange(biome.with(group, changed))
    fun add(part: WorldPart) {
        val changed = biome.with(group, parts.withShare(part.id, 100 / (parts.size + 1)))
        onChange(if (parts.isEmpty() && biome.density(group) == 0) changed.withDensity(group, FIRST_DENSITY) else changed)
    }

    Column(
        Modifier.fillMaxWidth().background(EditorColors.board, RoundedCornerShape(8.dp)).padding(12.dp), Arrangement.spacedBy(8.dp)
    ) {
        val title = when (group) {
            BiomeGroup.GROUND -> strings.groundParts
            BiomeGroup.NATURE -> strings.natureParts
            BiomeGroup.DECOR -> strings.decorParts
        }
        Label(title, bold = true)
        Label(if (group == BiomeGroup.GROUND) strings.groundHint else strings.partsHint, color = EditorColors.muted, size = 12)
        if (group != BiomeGroup.GROUND && parts.isNotEmpty()) ShareRow(
            null, strings.density, "$title: ${strings.density}", biome.density(group), MAX_DENSITY, true, {}, { onChange(biome.withDensity(group, it)) }, null
        )
        if (parts.isEmpty()) Label(strings.noParts, color = EditorColors.muted, size = 13)
        for ([id, share] in parts) key(id) {
            val part = tools.parts.find { it.id == id && it.group == group }
            ShareRow(
                part, part?.name ?: id, part?.name ?: id, share, 100, parts.size > 1, { atStart = parts }, { change(atStart.withShare(id, it)) },
                if (group == BiomeGroup.GROUND && parts.size == 1) null else ({ change(parts.withoutPart(id)) })
            )
        }
        if (parts.isNotEmpty() && others.isNotEmpty()) GlyphButton(if (isAdding) Glyph.CLOSE else Glyph.PLUS, { isAdding = !isAdding })
        if (isAdding || parts.isEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (part in others) key(part.id) {
                Chip({ Thumbnail(partPicture(part), 28.dp) }, part.name, false) { add(part) }
            }
        }
    }
}

@Composable
private fun ShareRow(
    part: WorldPart?, name: String, label: String, value: Int, max: Int, enabled: Boolean,
    onStart: () -> Unit, onChange: (Int) -> Unit, onDelete: (() -> Unit)?
) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    if (part != null) Thumbnail(partPicture(part), 36.dp)
    Label(name, Modifier.width(if (part != null) 150.dp else 196.dp), size = 13, maxLines = 2)
    Slider(label, value, max, onStart, onChange, Modifier.weight(1f), enabled)
    Label("$value%", Modifier.width(44.dp), size = 13)
    Box(Modifier.size(28.dp)) { if (onDelete != null) GlyphButton(Glyph.MINUS, onDelete) }
}

@Composable
private fun partPicture(part: WorldPart): ImageBitmap? = produceState<ImageBitmap?>(null, part) {
    value = withContext(Dispatchers.Default) { part.picture().trimmed().shrunk(PART_PICTURE) }
}.value

private const val PART_PICTURE = 96

@Composable
internal fun Chip(picture: @Composable () -> Unit, name: String, isSelected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier.clip(shape).background(if (isSelected) EditorColors.accent else EditorColors.card)
            .border(1.dp, if (isSelected) EditorColors.accent else EditorColors.line, shape).clickable(onClick = onClick)
            .padding(start = 5.dp, top = 5.dp, bottom = 5.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        picture()
        Label(name, color = if (isSelected) EditorColors.field else EditorColors.text, size = 13, maxLines = 1)
    }
}
