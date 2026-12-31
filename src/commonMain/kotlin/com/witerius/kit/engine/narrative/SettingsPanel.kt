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

/** What can be set up. Each one is an item of the menu on the left. */
private enum class SettingsPage { RELATIONS }

/** Settings of the narrative. Nothing changes until Save. */
@Composable
internal fun SettingsPanel(state: NarrativeEditorState, strings: NarrativeStrings, onClose: () -> Unit) {
    var page by remember { mutableStateOf(SettingsPage.RELATIONS) }
    var relations by remember { mutableStateOf(state.relations) }
    var language by remember { mutableStateOf(state.language) }
    val shape = RoundedCornerShape(14.dp)
    Modal({ if (relations == state.relations) onClose() }) {
        Row(
            Modifier.align(Alignment.Center).padding(24.dp).widthIn(max = 1120.dp).fillMaxWidth().heightIn(max = 660.dp).fillMaxHeight()
                .clip(shape).background(EditorColors.panel).border(1.dp, EditorColors.line, shape)
        ) {
            Column(Modifier.width(240.dp).fillMaxHeight().background(EditorColors.board).padding(12.dp), Arrangement.spacedBy(6.dp)) {
                Label(strings.settings, Modifier.padding(start = 8.dp, bottom = 8.dp), size = 17, bold = true)
                for (option in SettingsPage.entries) {
                    val isSelected = option == page
                    Label(
                        when (option) {
                            SettingsPage.RELATIONS -> strings.relations
                        },
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (isSelected) EditorColors.accent else Color.Transparent)
                            .clickable { page = option }.padding(horizontal = 10.dp, vertical = 9.dp),
                        if (isSelected) EditorColors.field else EditorColors.muted
                    )
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(Modifier.weight(1f)) {
                    LanguageList(
                        state.languages, language.code, { language = it },
                        Modifier.width(160.dp).fillMaxHeight().border(1.dp, EditorColors.board).padding(8.dp)
                    )
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(16.dp)) {
                        when (page) {
                            SettingsPage.RELATIONS -> RelationsPage(state, language, relations, strings) { relations = it }
                        }
                    }
                }
                state.errorText(strings)?.let { Label(it, Modifier.padding(horizontal = 20.dp, vertical = 8.dp), EditorColors.danger) }
                Row(
                    Modifier.fillMaxWidth().background(EditorColors.board).padding(horizontal = 20.dp, vertical = 12.dp),
                    Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        strings.save, { if (state.saveRelations(relations)) onClose() }, primary = true, enabled = relations.parameters.all { it.isValid }
                    )
                    TextButton(strings.cancel, onClose)
                }
            }
        }
    }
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
    NewRelation(parameters, language, strings) { change(parameters + it) }
}

private fun Map<String, String>.with(language: NarrativeLanguage, name: String) =
    if (name.isBlank()) this - language.code else this + (language.code to name)

@Composable
private fun NewRelation(
    taken: List<NarrativeRelation>, language: NarrativeLanguage, strings: NarrativeStrings, onAdd: (NarrativeRelation) -> Unit
) {
    /** By codes of languages, so that all of them can be filled before the parameter is added. */
    var names by remember { mutableStateOf(emptyMap<String, String>()) }
    var id by remember { mutableStateOf("") }
    val isFree = NarrativeStore.isValidId(id) && taken.none { it.id.equals(id, ignoreCase = true) }
    Column(
        Modifier.fillMaxWidth().background(EditorColors.board, RoundedCornerShape(8.dp)).padding(12.dp), Arrangement.spacedBy(8.dp)
    ) {
        Label(strings.newRelation, bold = true)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            key(language.code) {
                InputField(
                    "${strings.parameterName} (${language.name})", names[language.code].orEmpty(), { names = names.with(language, it) }, Modifier.weight(1f),
                    placeholder = names.values.firstOrNull().orEmpty()
                )
            }
            InputField(strings.id, id, { id = it.trim() }, Modifier.weight(1f))
            TextButton(strings.add, {
                onAdd(NarrativeRelation(id, names = names))
                names = emptyMap()
                id = ""
            }, enabled = isFree)
        }
        Label(strings.idRule, color = if (id.isEmpty() || isFree) EditorColors.muted else EditorColors.danger, size = 12)
    }
}
