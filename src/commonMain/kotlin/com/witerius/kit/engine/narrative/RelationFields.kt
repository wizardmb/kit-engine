package com.witerius.kit.engine.narrative

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Null stands for an empty field. */
@Composable
internal fun NumberField(
    label: String, value: Int?, onChange: (Int?) -> Unit, modifier: Modifier = Modifier, focused: Boolean = false, placeholder: String = "", enabled: Boolean = true
) {
    var text by remember { mutableStateOf(value?.toString().orEmpty()) }
    val typed = text.toIntOrNull()
    // An empty field and a lone minus stay as they are typed.
    val shown = if (typed == value || typed == null && (value ?: 0) == 0) text else value?.toString().orEmpty()
    InputField(label, shown, { input ->
        val digits = input.filter { it in '0'..'9' }.take(4)
        text = if (input.trimStart().startsWith('-')) "-$digits" else digits
        onChange(text.toIntOrNull())
    }, modifier, focused = focused, enabled = enabled, placeholder = placeholder)
}

/** Limits for the relation of the character. Hidden when relations are off. */
@Composable
internal fun Requirements(
    state: NarrativeEditorState, requirements: List<NarrativeRequirement>, strings: NarrativeStrings, onChange: (List<NarrativeRequirement>) -> Unit
) {
    val relations = state.relations
    if (!state.usesRelations) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(strings.requirements, color = EditorColors.muted, size = 12)
        for (requirement in requirements) {
            fun change(changed: NarrativeRequirement) = onChange(requirements.map { if (it.relation == requirement.relation) changed else it })
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Label(state.relationName(requirement.relation), Modifier.weight(1f), maxLines = 1)
                Label(strings.from, color = EditorColors.muted)
                NumberField("", requirement.min, { change(requirement.copy(min = it)) }, Modifier.width(70.dp))
                Label(strings.to, color = EditorColors.muted)
                NumberField("", requirement.max, { change(requirement.copy(max = it)) }, Modifier.width(70.dp))
                GlyphButton(Glyph.MINUS, { onChange(requirements - requirement) })
            }
        }
        val free = relations.parameters.filter { relation -> requirements.none { it.relation == relation.id } }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (relation in free) Chip(state.relationName(relation.id)) { onChange(requirements + NarrativeRequirement(relation.id, min = relation.start)) }
        }
        Label(strings.requirementsHint, color = EditorColors.muted, size = 12)
    }
}

/** What the answer changes. Hidden when relations are off. */
@Composable
internal fun Effects(state: NarrativeEditorState, effects: List<NarrativeEffect>, strings: NarrativeStrings, onChange: (List<NarrativeEffect>) -> Unit) {
    val relations = state.relations
    if (!state.usesRelations) return
    var isOpen by remember { mutableStateOf(false) }
    var added by remember { mutableStateOf<String?>(null) }
    val free = relations.parameters.filter { relation -> effects.none { it.relation == relation.id } }
    FlowRow(
        Modifier.padding(start = 10.dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically
    ) {
        for (effect in effects) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Label(state.relationName(effect.relation), color = EditorColors.start, size = 13, maxLines = 1)
            NumberField(
                "", effect.amount, { amount -> onChange(effects.map { if (it.relation == effect.relation) it.copy(amount = amount ?: 0) else it }) },
                Modifier.width(70.dp), focused = effect.relation == added
            )
            GlyphButton(Glyph.MINUS, { onChange(effects - effect) }, size = 22.dp)
        }
        if (free.isNotEmpty()) Chip(strings.effect, if (isOpen) EditorColors.accent else EditorColors.muted) { isOpen = !isOpen }
        if (isOpen) for (relation in free) Chip(state.relationName(relation.id)) {
            isOpen = false
            added = relation.id
            onChange(effects + NarrativeEffect(relation.id))
        }
    }
}

/** What the player gets or gives away. */
@Composable
internal fun ItemChanges(
    state: NarrativeEditorState, changes: List<NarrativeItemAmount>, language: String, strings: NarrativeStrings,
    onPick: () -> Unit, modifier: Modifier = Modifier, onChange: (List<NarrativeItemAmount>) -> Unit
) {
    val catalog = state.catalogIn(language)
    FlowRow(modifier, Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        for (change in changes) key(change.item) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val name = catalog.find(NarrativeKind.ITEM, change.item)?.name?.ifBlank { null } ?: change.item
                Label(name, color = EditorColors.start, size = 13, maxLines = 1)
                NumberField(
                    "", change.amount, { amount -> onChange(changes.map { if (it.item == change.item) it.copy(amount = amount ?: 0) else it }) },
                    Modifier.width(70.dp)
                )
                GlyphButton(Glyph.MINUS, { onChange(changes - change) }, size = 22.dp)
            }
        }
        Chip(strings.itemChange, EditorColors.muted, onPick)
    }
}
