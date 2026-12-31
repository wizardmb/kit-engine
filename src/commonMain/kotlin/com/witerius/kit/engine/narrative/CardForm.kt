package com.witerius.kit.engine.narrative

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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

/** Edits a copy of the card. Nothing changes until Save. */
@Composable
internal fun CardForm(
    state: NarrativeEditorState,
    node: CardNode,
    strings: NarrativeStrings,
    pickImage: suspend () -> PickedImage?,
    onClose: () -> Unit
) {
    var draft by remember(node) { mutableStateOf(node.card) }
    var speech by remember(node) { mutableStateOf(node.card.dialogue ?: NarrativeDialogue()) }
    /** The open list of entries. The speaker is picked from the same list as the characters. */
    var picker by remember(node) { mutableStateOf<Picker?>(null) }
    val edited = draft.copy(dialogue = speech.takeIf { it != NarrativeDialogue() })

    Modal(onDismiss = { if (edited == node.card) onClose() }, refocus = picker == null) {
        Column(
            Modifier.align(Alignment.CenterEnd).widthIn(max = 480.dp).fillMaxWidth().fillMaxHeight()
                .background(EditorColors.panel)
        ) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Label("cards/${node.id}", color = EditorColors.muted, size = 12)
                InputField(strings.title, draft.title, { draft = draft.copy(title = it) }, focused = node.card.title.isEmpty())
                SegmentSwitch(NarrativeCardType.entries, draft.type, strings::type, EditorColors::of, { draft = draft.copy(type = it) }, Modifier.fillMaxWidth())
                if (node.id == state.board.startId) Label(strings.mainStart, color = EditorColors.start)
                else Toggle(strings.separateStart, draft.separateStart) { draft = draft.copy(separateStart = it) }
                if (draft.separateStart) {
                    InputField(strings.startCondition, draft.startCondition, { draft = draft.copy(startCondition = it) }, lines = 2)
                }
                InputField(strings.description, draft.description, { draft = draft.copy(description = it) }, lines = 5)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InputField(strings.speakerName, speech.speakerName, { speech = speech.copy(speakerName = it) }, Modifier.weight(1f))
                        InputField(strings.speakerId, speech.speakerId, { speech = speech.copy(speakerId = it) }, Modifier.weight(1f))
                    }
                    TextButton(strings.pickSpeaker, { picker = Picker(NarrativeKind.CHARACTER, isSpeaker = true) })
                    InputField(strings.speech, speech.text, { speech = speech.copy(text = it) }, lines = 3)
                }

                Outcomes(draft, strings) { draft = it }
                for (kind in NarrativeKind.entries) {
                    References(state, kind, draft, strings, onAdd = { picker = Picker(kind) }) { draft = it }
                }
            }
            Row(
                Modifier.fillMaxWidth().background(EditorColors.board).padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(strings.save, { if (state.saveCard(node, edited)) onClose() }, primary = true)
                TextButton(strings.cancel, onClose)
            }
            state.error?.let { Label("${strings.saveFailed}: $it", Modifier.padding(20.dp), EditorColors.danger) }
        }

        picker?.let { open ->
            val kind = open.kind
            CatalogDialog(
                state, kind, strings, pickImage,
                selected = if (open.isSpeaker) listOf(speech.speakerId) else draft.references(kind),
                onToggle = { entry ->
                    if (open.isSpeaker) {
                        speech = speech.copy(speakerName = entry.name, speakerId = entry.id)
                        picker = null
                    } else {
                        val ids = draft.references(kind)
                        draft = draft.withReferences(kind, if (entry.id in ids) ids - entry.id else ids + entry.id)
                    }
                },
                onDeleted = { entry -> draft = draft.withReferences(kind, draft.references(kind) - entry.id) },
                onClose = { picker = null }
            )
        }
    }
}

private class Picker(val kind: NarrativeKind, val isSpeaker: Boolean = false)

@Composable
private fun Toggle(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).clickable { onChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            Modifier.size(40.dp, 22.dp).clip(RoundedCornerShape(11.dp))
                .background(if (checked) EditorColors.start else EditorColors.line).padding(3.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            Box(Modifier.size(16.dp).clip(RoundedCornerShape(8.dp)).background(EditorColors.board))
        }
        Label(text)
    }
}

@Composable
private fun SectionTitle(text: String, onAdd: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label(text, Modifier.weight(1f), bold = true)
        GlyphButton(Glyph.PLUS, onAdd)
    }
}

@Composable
private fun Outcomes(draft: NarrativeCard, strings: NarrativeStrings, onChange: (NarrativeCard) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(strings.outcomes) {
            val id = NarrativeEditorState.newId { id -> draft.outcomes.any { it.id == id } }
            onChange(draft.copy(outcomes = draft.outcomes + NarrativeOutcome(id)))
        }
        for (outcome in draft.outcomes) key(outcome.id) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InputField(
                    "", outcome.text,
                    { text -> onChange(draft.copy(outcomes = draft.outcomes.map { if (it.id == outcome.id) it.copy(text = text) else it })) },
                    Modifier.weight(1f), focused = outcome.text.isEmpty()
                )
                GlyphButton(Glyph.MINUS, { onChange(draft.copy(outcomes = draft.outcomes.filter { it.id != outcome.id })) })
            }
        }
    }
}

@Composable
private fun References(
    state: NarrativeEditorState, kind: NarrativeKind, draft: NarrativeCard, strings: NarrativeStrings,
    onAdd: () -> Unit, onChange: (NarrativeCard) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(strings.kind(kind), onAdd)
        val ids = draft.references(kind)
        for (id in ids) {
            val entry = state.catalog.find(kind, id) ?: NarrativeEntry(id, id)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EntryText(kind, entry, state, Modifier.weight(1f))
                GlyphButton(Glyph.MINUS, { onChange(draft.withReferences(kind, ids - id)) })
            }
        }
    }
}

@Composable
internal fun EntryText(kind: NarrativeKind, entry: NarrativeEntry, state: NarrativeEditorState, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        EntryIcon(kind, entry.name.ifBlank { entry.id }, state.icon(entry), 36.dp)
        Column(Modifier.weight(1f)) {
            Label(entry.name.ifBlank { entry.id }, maxLines = 1)
            if (entry.description.isNotBlank()) Label(entry.description, color = EditorColors.muted, size = 12, maxLines = 2)
        }
    }
}

/** A window in the middle of the screen. */
@Composable
internal fun BoxScope.Window(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.align(Alignment.Center).padding(24.dp).widthIn(max = 460.dp).fillMaxWidth()
            .background(EditorColors.panel, shape).border(1.dp, EditorColors.line, shape).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) { content() }
}
