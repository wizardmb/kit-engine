package com.witerius.kit.engine.narrative

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.witerius.kit.engine.hud.PlanetSource
import com.witerius.kit.engine.world.WorldBiome

/** What can be set up. Each one is an item of the menu on the left. */
private enum class SettingsPage { RELATIONS, WORLD, PLAY, MINIMAP, WORLD_MAP, INVENTORY, JOURNAL, TASK_LIST, NOTICES }

/** Settings of the narrative. Nothing changes until Save. */
@Composable
internal fun SettingsPanel(state: NarrativeEditorState, strings: NarrativeStrings, onPlanet: () -> Unit, onClose: () -> Unit) {
    var page by remember { mutableStateOf(SettingsPage.RELATIONS) }
    var relations by remember { mutableStateOf(state.relations) }
    var language by remember { mutableStateOf(state.language) }
    val tools = state.worldTools
    val savedWorld = state.world ?: tools?.standard
    var world by remember { mutableStateOf(savedWorld) }
    var seed by remember { mutableStateOf(state.seed) }
    val savedHud = state.hud ?: state.hudTools?.standard
    var hud by remember { mutableStateOf(savedHud) }
    val savedPlay = state.play ?: state.standardPlay
    var play by remember { mutableStateOf(savedPlay) }
    val savedDifficulty = state.difficulty ?: state.standardDifficulty
    var difficulty by remember { mutableStateOf(savedDifficulty) }
    var biomeId by remember { mutableStateOf(savedWorld?.biomes?.first()?.id.orEmpty()) }
    var deleting by remember { mutableStateOf<WorldBiome?>(null) }
    val isPlayValid = play?.problem() == null
    val isValid = relations.parameters.all { it.isValid } && isPlayValid
    fun save(): Boolean = state.saveRelations(relations) && (world == savedWorld || world?.let(state::saveWorld) != false) &&
        (seed == state.seed || seed?.let(state::saveSeed) != false) &&
        (hud == savedHud || hud?.let(state::saveHud) != false) && (play == savedPlay || play?.let(state::savePlay) != false) &&
        (difficulty == savedDifficulty || difficulty?.let(state::saveDifficulty) != false)

    val shape = RoundedCornerShape(14.dp)
    Modal({ if (relations == state.relations && world == savedWorld && seed == state.seed && hud == savedHud && play == savedPlay && difficulty == savedDifficulty) onClose() }, refocus = deleting == null) {
        Row(
            Modifier.align(Alignment.Center).padding(24.dp).widthIn(max = 1120.dp).fillMaxWidth().heightIn(max = 860.dp).fillMaxHeight()
                .clip(shape).background(EditorColors.panel).border(1.dp, EditorColors.line, shape)
        ) {
            Column(Modifier.width(240.dp).fillMaxHeight().background(EditorColors.board).padding(12.dp), Arrangement.spacedBy(6.dp)) {
                Label(strings.settings, Modifier.padding(start = 8.dp, bottom = 8.dp), size = 17, bold = true)
                for (option in SettingsPage.entries) if (when (option) {
                        SettingsPage.RELATIONS -> true
                        SettingsPage.WORLD -> tools != null
                        SettingsPage.PLAY -> state.standardPlay != null
                        SettingsPage.MINIMAP, SettingsPage.INVENTORY, SettingsPage.JOURNAL, SettingsPage.TASK_LIST, SettingsPage.NOTICES -> state.hudTools != null
                        SettingsPage.WORLD_MAP -> state.hudTools?.map is PlanetSource
                    }) {
                    val isSelected = option == page
                    Label(
                        when (option) {
                            SettingsPage.RELATIONS -> strings.relations
                            SettingsPage.WORLD -> strings.world
                            SettingsPage.PLAY -> strings.play
                            SettingsPage.MINIMAP -> strings.minimap
                            SettingsPage.WORLD_MAP -> strings.worldMap
                            SettingsPage.INVENTORY -> HudPageStrings.of(strings.code).inventory
                            SettingsPage.JOURNAL -> HudPageStrings.of(strings.code).journal
                            SettingsPage.TASK_LIST -> HudPageStrings.of(strings.code).taskList
                            SettingsPage.NOTICES -> HudPageStrings.of(strings.code).notices
                        },
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (isSelected) EditorColors.accent else Color.Transparent)
                            .clickable { page = option }.padding(horizontal = 10.dp, vertical = 9.dp),
                        if (isSelected) EditorColors.field else EditorColors.muted
                    )
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(Modifier.weight(1f)) {
                    // Nothing on the other pages has names.
                    if (page == SettingsPage.RELATIONS || page == SettingsPage.WORLD) LanguageList(
                        state.languages, language.code, { language = it },
                        Modifier.width(160.dp).fillMaxHeight().border(1.dp, EditorColors.board).padding(8.dp)
                    )
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(16.dp)) {
                        when (page) {
                            SettingsPage.RELATIONS -> RelationsPage(state, language, relations, strings) { relations = it }
                            SettingsPage.WORLD -> if (tools != null) world?.let { current ->
                                WorldPage(
                                    tools, current, language, state.codes(language.code), strings, biomeId, { biomeId = it }, { deleting = it },
                                    onPlanet = { if (isValid && save()) onPlanet() }, seed = seed, onSeed = { seed = it },
                                    difficulty = {
                                        val standard = state.standardDifficulty
                                        val levels = difficulty
                                        if (standard != null && levels != null) DifficultyFields(standard, levels, language, state.codes(language.code), strings) { difficulty = it }
                                    }
                                ) { world = it }
                            }
                            SettingsPage.PLAY -> state.standardPlay?.let { standard ->
                                play?.let { current -> PlayPage(standard, current, strings) { play = it } }
                            }
                            SettingsPage.MINIMAP -> state.hudTools?.let { hudTools ->
                                hud?.let { current -> MinimapPage(hudTools, current.minimap, current.uniqueColor, strings, { hud = current.copy(uniqueColor = it) }) { hud = current.copy(minimap = it) } }
                            }
                            SettingsPage.WORLD_MAP -> state.hudTools?.let { hudTools ->
                                val planet = hudTools.map as? PlanetSource
                                hud?.let { current -> if (planet != null) WorldMapPage(
                                    hudTools, planet, current.map, current.uniqueColor, play?.modes?.isCameraFree == true, strings, { hud = current.copy(uniqueColor = it) }
                                ) { hud = current.copy(map = it) } }
                            }
                            SettingsPage.INVENTORY -> state.hudTools?.let { hudTools ->
                                hud?.let { current -> InventoryPage(state, hudTools, current.inventory, strings) { hud = current.copy(inventory = it) } }
                            }
                            SettingsPage.JOURNAL -> state.hudTools?.let { hudTools ->
                                hud?.let { current -> JournalPageSettings(hudTools, current.journal, strings) { hud = current.copy(journal = it) } }
                            }
                            SettingsPage.TASK_LIST -> state.hudTools?.let { hudTools ->
                                hud?.let { current -> TaskListPage(hudTools, current.tasks, strings) { hud = current.copy(tasks = it) } }
                            }
                            SettingsPage.NOTICES -> state.hudTools?.let { hudTools ->
                                hud?.let { current -> NoticesPage(hudTools, current.notices, strings) { hud = current.copy(notices = it) } }
                            }
                        }
                    }
                }
                // On every page, because it is the reason why Save does not work.
                if (!isPlayValid) Label(strings.wrongSight, Modifier.padding(horizontal = 20.dp, vertical = 8.dp), EditorColors.danger)
                state.errorText(strings)?.let { Label(it, Modifier.padding(horizontal = 20.dp, vertical = 8.dp), EditorColors.danger) }
                Row(
                    Modifier.fillMaxWidth().background(EditorColors.board).padding(horizontal = 20.dp, vertical = 12.dp),
                    Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        strings.save, { if (save()) onClose() }, primary = true, enabled = isValid
                    )
                    TextButton(strings.cancel, onClose)
                }
            }
        }
    }
    val current = world
    deleting?.let { biome -> if (current != null && tools != null) {
        fun delete(replacement: String) {
            world = current.without(biome.id, replacement)
            biomeId = replacement
            deleting = null
        }
        val others = current.biomes - biome
        val areas = current.map.count(biome.id)
        val codes = state.codes(language.code)
        if (areas == 0) ConfirmDialog(strings.confirmDeleteBiome(biome.name(codes)), strings, { deleting = null }) { delete(others.first().id) }
        else Modal({ deleting = null }) {
            Window {
                Label(strings.replaceBiome(biome.name(codes), areas))
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
                    for (other in others) Chip({ BiomeThumbnail(tools, other, 28.dp) }, other.name(codes), false, Modifier.fillMaxWidth()) { delete(other.id) }
                }
                TextButton(strings.cancel, { deleting = null })
            }
        }
    } }
}

@Composable
private fun RelationsPage(
    state: NarrativeEditorState, language: NarrativeLanguage, relations: NarrativeRelations, strings: NarrativeStrings,
    onChange: (NarrativeRelations) -> Unit
) {
    val parameters = relations.parameters
    fun change(changed: List<NarrativeRelation>) = onChange(relations.copy(parameters = changed))

    Checkbox(strings.useRelations, relations.isEnabled) { onChange(relations.copy(isEnabled = it)) }
    Label(if (relations.isEnabled) strings.relationsHint else strings.relationsOff, color = EditorColors.muted, size = 13)
    if (!relations.isEnabled) return

    if (parameters.isEmpty()) Label(strings.emptyList, color = EditorColors.muted)
    for (relation in parameters) key(relation.id) {
        fun replace(changed: NarrativeRelation) = change(parameters.map { if (it.id == relation.id) changed else it })
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // A field of another language must not take over the cursor and the undo history.
                key(language.code) {
                    InputField(
                        "${strings.parameterName} (${language.name}), id: ${relation.id}", relation.names[language.code].orEmpty(),
                        { name -> replace(relation.copy(names = relation.names.with(language, name))) },
                        Modifier.weight(1f), placeholder = relation.name(state.codes(language.code))
                    )
                }
                NumberField(strings.min, relation.min, { replace(relation.copy(min = it ?: 0)) }, Modifier.width(72.dp), placeholder = "0")
                NumberField(strings.max, relation.max, { replace(relation.copy(max = it ?: 0)) }, Modifier.width(72.dp), placeholder = "0")
                NumberField(strings.initial, relation.start, { replace(relation.copy(start = it ?: 0)) }, Modifier.width(72.dp), placeholder = "0")
                GlyphButton(Glyph.MINUS, { change(parameters - relation) }, Modifier.padding(bottom = 4.dp))
            }
            if (!relation.isValid) Label(strings.relationRule, color = EditorColors.danger, size = 12)
        }
    }
    val lost = state.relations.parameters.filter { old -> parameters.none { it.id == old.id } }
        .map { it to state.cardsWithRelation(it.id) }.filter { [_, count] -> count > 0 }
    if (lost.isNotEmpty()) {
        Label(strings.relationsLost(lost.joinToString { [relation, count] -> "${state.relationName(relation.id)} ($count)" }), color = EditorColors.danger, size = 12)
    }
    NewEntry(strings.newRelation, null, parameters.map { it.id }, language, strings) { id, names -> change(parameters + NarrativeRelation(id, names = names)) }
}

internal fun Map<String, String>.with(language: NarrativeLanguage, name: String) =
    if (name.isBlank()) this - language.code else this + (language.code to name)

/** Names and the id of something new. */
@Composable
internal fun NewEntry(
    title: String, hint: String?, taken: List<String>, language: NarrativeLanguage, strings: NarrativeStrings,
    onAdd: (id: String, names: Map<String, String>) -> Unit
) {
    /** By codes of languages, so that all of them can be filled before it is added. */
    var names by remember { mutableStateOf(emptyMap<String, String>()) }
    var id by remember { mutableStateOf("") }
    val isFree = NarrativeStore.isValidId(id) && taken.none { it.equals(id, ignoreCase = true) }
    Column(
        Modifier.fillMaxWidth().background(EditorColors.board, RoundedCornerShape(8.dp)).padding(12.dp), Arrangement.spacedBy(8.dp)
    ) {
        Label(title, bold = true)
        if (hint != null) Label(hint, color = EditorColors.muted, size = 12)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            key(language.code) {
                InputField(
                    "${strings.parameterName} (${language.name})", names[language.code].orEmpty(), { names = names.with(language, it) }, Modifier.weight(1f),
                    placeholder = names.values.firstOrNull().orEmpty()
                )
            }
            InputField(strings.id, id, { id = it.trim() }, Modifier.weight(1f))
            TextButton(strings.add, {
                onAdd(id, names)
                names = emptyMap()
                id = ""
            }, enabled = isFree)
        }
        Label(strings.idRule, color = if (id.isEmpty() || isFree) EditorColors.muted else EditorColors.danger, size = 12)
    }
}
