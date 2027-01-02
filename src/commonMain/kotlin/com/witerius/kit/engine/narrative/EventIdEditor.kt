package com.witerius.kit.engine.narrative

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp

/** Builds the event id of the card from parts: the result on top, buttons under it, and the editor of the buttons at the bottom. */
@Composable
internal fun EventIdEditor(
    state: NarrativeEditorState, node: CardNode, eventId: String, strings: NarrativeStrings, hint: String,
    onChange: (String) -> Unit, onPickEntry: (NarrativeKind) -> Unit, onPickEvent: () -> Unit
) {
    var isEditing by remember { mutableStateOf(false) }
    val parts = NarrativeEventId.parts(eventId)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Result(parts, strings, hint, onChange)
        val others = state.cardsWithEvent(eventId, node)
        if (others.isNotEmpty()) {
            val names = others.take(3).joinToString { [tab, card] -> "$tab / ${card.title.ifBlank { strings.untitled }}" }
            Label(strings.sameEvent(if (others.size > 3) "$names…" else names), color = EditorColors.start, size = 12)
        }
        if (state.gameEvents.isNotEmpty() || state.foundEvents("").isNotEmpty()) PartRow(strings.gameEvents) { Chip(strings.pickGameEvent, EditorColors.accent, onPickEvent) }
        for (group in NarrativePartGroup.entries) {
            val buttons = state.eventParts.of(group)
            if (buttons.isNotEmpty()) PartRow(strings.partGroup(group)) {
                for (part in buttons) {
                    if (isEditing) Chip("$part  ×", EditorColors.danger) { state.deleteEventPart(group, part) }
                    else Chip(part) { onChange(NarrativeEventId.of(parts + part)) }
                }
            }
        }
        if (isEditing) PartForm(state, strings)
        else PartRow(strings.fromCatalog) {
            for (kind in NarrativeKind.entries) Chip("${strings.kind(kind)}…", EditorColors.accent) { onPickEntry(kind) }
        }
        TextButton(if (isEditing) strings.done else strings.editParts, { isEditing = !isEditing })
    }
}

/** Everything the game tells about its characters. Those of the character of the card go first. */
@Composable
internal fun GameEventsDialog(
    state: NarrativeEditorState, card: NarrativeCardData, language: String, strings: NarrativeStrings, onPick: (NarrativeGameEvent) -> Unit,
    onClose: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val catalog = state.catalogIn(language)
    val events = state.searchEvents(query, card.speakerId, ItemStrings.of(strings.code).found)
    Modal(onClose) {
        Window(width = 560.dp) {
            Label(strings.characterEvents, size = 17, bold = true)
            InputField("", query, { query = it }, focused = true, placeholder = strings.search)
            if (events.isEmpty()) Label(strings.nothingFound, color = EditorColors.muted)
            LazyColumn(Modifier.heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(events, key = { it.id }) { event ->
                    val shape = RoundedCornerShape(8.dp)
                    // The game may have characters that are not in the catalog yet.
                    val entry = catalog.find(NarrativeKind.CHARACTER, event.characterId) ?: NarrativeEntry(event.characterId, event.characterName)
                    Row(
                        Modifier.fillMaxWidth().clip(shape).background(EditorColors.field)
                            .border(1.dp, if (event.id == card.eventId) EditorColors.accent else Color.Transparent, shape)
                            .clickable { onPick(event) }.padding(8.dp)
                    ) {
                        val shown = entry.copy(name = "${entry.name.ifBlank { entry.id }}: ${event.name}", description = event.id)
                        EntryText(NarrativeKind.CHARACTER, shown, state, Modifier.weight(1f))
                    }
                }
            }
            TextButton(strings.cancel, onClose)
        }
    }
}

/** The id as it is. A click on a part takes it away. */
@Composable
private fun Result(parts: List<String>, strings: NarrativeStrings, hint: String, onChange: (String) -> Unit) {
    // The new clipboard has no common way to put a text there.
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Label(strings.eventId, color = EditorColors.muted, size = 12)
        val shape = RoundedCornerShape(8.dp)
        FlowRow(
            Modifier.fillMaxWidth().background(EditorColors.field, shape).border(1.dp, EditorColors.line, shape).padding(8.dp),
            Arrangement.spacedBy(3.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically
        ) {
            if (parts.isEmpty()) Label(strings.eventIdEmpty, Modifier.padding(vertical = 3.dp), EditorColors.muted)
            parts.forEachIndexed { i, part ->
                if (i > 0) Label(NarrativeEventId.SEPARATOR, color = EditorColors.muted, bold = true)
                Chip("$part  ×") { onChange(NarrativeEventId.of(parts.filterIndexed { index, _ -> index != i })) }
            }
        }
        Label(hint, color = EditorColors.muted, size = 12)
        // Always there, so that the buttons below do not jump away after the first click.
        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp)) {
            TextButton(strings.copy, { clipboard.setText(AnnotatedString(NarrativeEventId.of(parts))) }, enabled = parts.isNotEmpty())
            TextButton(strings.clear, { onChange("") }, enabled = parts.isNotEmpty())
        }
    }
}

/** Creates a button in one of the groups. */
@Composable
private fun PartForm(state: NarrativeEditorState, strings: NarrativeStrings) {
    var group by remember { mutableStateOf(NarrativePartGroup.KIND) }
    var text by remember { mutableStateOf("") }
    val add = { if (state.addEventPart(group, text)) text = "" }
    Column(
        Modifier.fillMaxWidth().background(EditorColors.board, RoundedCornerShape(8.dp)).padding(12.dp),
        Arrangement.spacedBy(10.dp)
    ) {
        SegmentSwitch(NarrativePartGroup.entries, group, strings::partGroup, { EditorColors.line }, { group = it }, Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InputField(
                strings.newPart, text, { text = NarrativeEventId.cleanPart(it) },
                Modifier.weight(1f).onPreviewKeyEvent {
                    val isEnter = it.key == Key.Enter || it.key == Key.NumPadEnter
                    if (isEnter && it.type == KeyEventType.KeyDown) add()
                    isEnter
                }
            )
            TextButton(strings.add, add, enabled = text.isNotEmpty() && state.eventParts.of(group).none { it.equals(text, ignoreCase = true) })
        }
        Label(strings.partRule, color = EditorColors.muted, size = 12)
        state.errorText(strings)?.let { Label(it, color = EditorColors.danger) }
    }
}

@Composable
private fun PartRow(name: String, chips: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(name, Modifier.width(92.dp).padding(top = 5.dp), EditorColors.muted, 12)
        FlowRow(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) { chips() }
    }
}

@Composable
internal fun Chip(text: String, color: Color = EditorColors.text, onClick: () -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    Label(
        text,
        Modifier.clip(shape).background(EditorColors.card).border(1.dp, EditorColors.line, shape)
            .clickable(onClick = onClick).padding(horizontal = 9.dp, vertical = 4.dp),
        color, 13
    )
}
