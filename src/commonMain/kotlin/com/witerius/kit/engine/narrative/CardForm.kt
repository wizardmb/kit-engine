package com.witerius.kit.engine.narrative

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Edits a copy of the card in all languages. Nothing changes until Save. */
@Composable
internal fun CardForm(
    state: NarrativeEditorState,
    node: CardNode,
    strings: NarrativeStrings,
    pickPicture: suspend () -> String?,
    onClose: () -> Unit
) {
    var draft by remember(node) { mutableStateOf(node.data) }
    var language by remember(node) { mutableStateOf(state.language.code) }
    /** The open list of entries. The speaker and parts of the event id are picked from the same lists. */
    var picker by remember(node) { mutableStateOf<Picker?>(null) }
    var isPickingEvent by remember(node) { mutableStateOf(false) }
    val card = draft.inLanguage(language)
    val speech = card.dialogue ?: NarrativeDialogue()
    // Texts of another language show what is to be translated.
    val hint = draft.inLanguage(language, state.codes(language))
    val onChange = { changed: NarrativeCard -> draft = draft.with(language, changed) }
    val onSpeech = { changed: NarrativeDialogue -> onChange(card.copy(dialogue = changed)) }

    Modal(onDismiss = { if (draft == node.data) onClose() }, refocus = picker == null && !isPickingEvent) {
        Column(
            Modifier.align(Alignment.CenterEnd).widthIn(max = 660.dp).fillMaxWidth().fillMaxHeight()
                .background(EditorColors.panel)
        ) {
            Column(Modifier.fillMaxWidth().padding(20.dp), Arrangement.spacedBy(10.dp)) {
                Label("tabs/${state.board.name}/cards/${NarrativeStore.nameOf(node.id, node.data.title)}", color = EditorColors.muted, size = 12, maxLines = 1)
                InputField(strings.title, draft.title, { draft = draft.copy(title = it) }, focused = draft.title.isEmpty())
            }
            Row(Modifier.weight(1f).fillMaxWidth()) {
                LanguageList(
                    state.languages, language, { language = it.code },
                    Modifier.width(180.dp).fillMaxHeight().background(EditorColors.board).padding(8.dp)
                )
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    SegmentSwitch(
                        NarrativeCardType.entries, draft.type, strings::type, EditorColors::of, { draft = draft.copy(type = it) }, Modifier.fillMaxWidth()
                    )
                    val isMainStart = node.id == state.board.startId
                    if (isMainStart) Label(strings.mainStart, color = EditorColors.start)
                    else Toggle(strings.separateStart, draft.separateStart) { draft = draft.copy(separateStart = it) }
                    InputField(strings.startCondition, draft.startCondition, { draft = draft.copy(startCondition = it) }, lines = 2)
                    EventIdEditor(
                        state, node, draft.eventId, strings,
                        hint = when {
                            isMainStart || draft.separateStart -> strings.eventIdOfStart
                            draft.type == NarrativeCardType.ACTION -> strings.eventIdOfTask
                            else -> strings.eventIdOfOther
                        },
                        onChange = { draft = draft.copy(eventId = it) },
                        onPickEntry = { picker = Picker(it, PickerGoal.EVENT_PART) },
                        onPickEvent = { isPickingEvent = true }
                    )
                    val isSplit = draft.meetings.isNotEmpty()
                    if (isSplit || isMainStart || draft.separateStart) Meetings(node.data, draft, strings) { draft = it }
                    if (draft.waitsForEvent && !isSplit) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Checkbox(strings.repeatable, draft.isRepeatable) { draft = draft.copy(isRepeatable = it) }
                            Label(strings.repeatableHint, color = EditorColors.muted, size = 12)
                        }
                    }
                    Requirements(state, draft.requirements, strings) { draft = draft.copy(requirements = it) }
                    if (state.usesRelations && !isMainStart && !draft.waitsForEvent && !isSplit) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Checkbox(strings.fallback, draft.isFallback) { draft = draft.copy(isFallback = it) }
                            Label(strings.fallbackHint, color = EditorColors.muted, size = 12)
                        }
                    }
                    // Fields of another language must not take over the cursor and the undo history.
                    key(language) {
                        // Such a start shows nothing by itself, but the character has the requirements.
                        if (draft.type == NarrativeCardType.ACTION && !isSplit) {
                            InputField(strings.taskText, card.task, { onChange(card.copy(task = it)) }, lines = 2, placeholder = hint.task)
                        }
                        if (!isSplit) InputField(
                            strings.narration, card.description, { onChange(card.copy(description = it)) }, lines = 5, placeholder = hint.description
                        )
                        Speaker(state, draft, hint, language, strings, onPick = { picker = Picker(NarrativeKind.CHARACTER, PickerGoal.SPEAKER) }) { draft = it }
                        val usesRelations = draft.requirements.isNotEmpty() || draft.effects.isNotEmpty()
                        if (state.relations.isEnabled && usesRelations && draft.speakerId.isEmpty()) {
                            Label(strings.needsCharacter, color = EditorColors.danger, size = 12)
                        }
                        if (!isSplit) InputField(
                            strings.speech, speech.text, { onSpeech(speech.copy(text = it)) }, lines = 3, placeholder = hint.dialogue?.text.orEmpty()
                        )
                        if (!isSplit) Outcomes(state, card, hint, language, strings, onPickItem = { picker = Picker(NarrativeKind.ITEM, PickerGoal.ITEM_CHANGE, it) }, onChange)
                    }
                    if (!isSplit) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Label(strings.itemChanges, bold = true)
                        Label(strings.itemChangesHint, color = EditorColors.muted, size = 12)
                        ItemChanges(
                            state, draft.itemChanges, language, strings, onPick = { picker = Picker(NarrativeKind.ITEM, PickerGoal.ITEM_CHANGE) }
                        ) { draft = draft.copy(itemChanges = it) }
                    }
                    if (!isSplit) for (kind in NarrativeKind.entries - NarrativeKind.CHARACTER) {
                        References(state, kind, draft, language, strings, onAdd = { picker = Picker(kind) }) { draft = it }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().background(EditorColors.board).padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(strings.save, { if (state.saveCard(node, draft) { strings.meeting(it).orEmpty() }) onClose() }, primary = true)
                TextButton(strings.cancel, onClose)
            }
            state.errorText(strings)?.let { Label(it, Modifier.padding(20.dp), EditorColors.danger) }
        }

        if (isPickingEvent) GameEventsDialog(state, draft, language, strings, onClose = { isPickingEvent = false }, onPick = {
            draft = draft.copy(eventId = it.id)
            isPickingEvent = false
        })
        picker?.let { open ->
            val kind = open.kind
            CatalogDialog(
                state, kind, language, strings, pickPicture,
                selected = when (open.goal) {
                    PickerGoal.REFERENCES -> draft.references(kind)
                    PickerGoal.SPEAKER -> listOf(draft.speakerId)
                    PickerGoal.EVENT_PART -> NarrativeEventId.parts(draft.eventId)
                    PickerGoal.ITEM_CHANGE -> draft.itemChangesOf(open.outcome).map { it.item }
                },
                onToggle = { entry ->
                    when (open.goal) {
                        PickerGoal.REFERENCES -> {
                            val ids = draft.references(kind)
                            draft = draft.withReferences(kind, if (entry.id in ids) ids - entry.id else ids + entry.id)
                        }
                        PickerGoal.SPEAKER -> draft = draft.withSpeaker(entry)
                        PickerGoal.EVENT_PART -> draft = draft.copy(eventId = NarrativeEventId.of(NarrativeEventId.parts(draft.eventId) + entry.id))
                        PickerGoal.ITEM_CHANGE -> {
                            val old = draft.itemChangesOf(open.outcome)
                            val new = old.filter { it.item != entry.id }
                            draft = draft.withItemChanges(open.outcome, if (new.size < old.size) new else old + NarrativeItemAmount(entry.id))
                        }
                    }
                    if (open.goal == PickerGoal.SPEAKER || open.goal == PickerGoal.EVENT_PART) picker = null
                },
                onDeleted = { id -> draft = draft.without(kind, id) },
                onClose = { picker = null }
            )
        }
    }
}

private enum class PickerGoal { REFERENCES, SPEAKER, EVENT_PART, ITEM_CHANGE }

/** [outcome] is the answer that gives or takes the items, or null for the card itself. */
private class Picker(val kind: NarrativeKind, val goal: PickerGoal = PickerGoal.REFERENCES, val outcome: String? = null)

private fun NarrativeCardData.itemChangesOf(outcome: String?) = if (outcome == null) itemChanges else outcomeItems[outcome].orEmpty()

private fun NarrativeCardData.withItemChanges(outcome: String?, changes: List<NarrativeItemAmount>) =
    if (outcome == null) copy(itemChanges = changes) else copy(outcomeItems = (outcomeItems + (outcome to changes)).filterValues { it.isNotEmpty() })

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
private fun SectionTitle(text: String, onAdd: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label(text, Modifier.weight(1f), bold = true)
        if (onAdd != null) GlyphButton(Glyph.PLUS, onAdd)
    }
}

/** Only for starts. The cards for the meetings appear on the board after Save. */
@Composable
private fun Meetings(saved: NarrativeCardData, draft: NarrativeCardData, strings: NarrativeStrings, onChange: (NarrativeCardData) -> Unit) {
    val isOn = draft.meetings.isNotEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Checkbox(strings.meetings, isOn) { onChange(draft.copy(meetings = if (it) saved.meetings.ifEmpty { listOf(1L) } else emptyList())) }
        Label(strings.meetingsHint, color = EditorColors.muted, size = 12)
        if (isOn && saved.meetings.isEmpty()) Label(strings.meetingsBegin, color = EditorColors.start, size = 12)
        if (!isOn && saved.meetings.isNotEmpty()) Label(strings.meetingsEnd, color = EditorColors.start, size = 12)
        if (!isOn) return@Column
        for (exit in draft.exits) Row(verticalAlignment = Alignment.CenterVertically) {
            Label(strings.meeting(exit).orEmpty(), Modifier.weight(1f).padding(vertical = 3.dp))
            val number = NarrativeMeetings.numberOf(exit)
            if (number != null && number != 1L) GlyphButton(Glyph.MINUS, { onChange(draft.copy(meetings = draft.meetings - number)) }, size = 22.dp)
        }
        key(draft.meetings) {
            var number by remember { mutableStateOf<Int?>(null) }
            val added = number?.toLong()?.takeIf { it > 1 && it !in draft.meetings }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(strings.meetingNumber, number, { number = it }, Modifier.width(150.dp))
                TextButton(strings.add, { if (added != null) onChange(draft.copy(meetings = (draft.meetings + added).sorted())) }, enabled = added != null)
            }
        }
    }
}

@Composable
private fun Outcomes(
    state: NarrativeEditorState, draft: NarrativeCard, hint: NarrativeCard, language: String, strings: NarrativeStrings,
    onPickItem: (outcome: String) -> Unit, onChange: (NarrativeCard) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(strings.outcomes, onAdd = {
            val id = NarrativeStore.newId { id -> draft.outcomes.any { it.id == id } }
            onChange(draft.copy(outcomes = draft.outcomes + NarrativeOutcome(id)))
        })
        for (outcome in draft.outcomes) key(outcome.id) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InputField(
                    "", outcome.text,
                    { text -> onChange(draft.copy(outcomes = draft.outcomes.map { if (it.id == outcome.id) it.copy(text = text) else it })) },
                    Modifier.weight(1f), focused = outcome.text.isEmpty() && hint.outcomes.none { it.id == outcome.id },
                    placeholder = hint.outcomes.find { it.id == outcome.id }?.text.orEmpty()
                )
                GlyphButton(Glyph.MINUS, { onChange(draft.copy(outcomes = draft.outcomes.filter { it.id != outcome.id })) })
            }
            Effects(state, outcome.effects, strings) { effects ->
                onChange(draft.copy(outcomes = draft.outcomes.map { if (it.id == outcome.id) it.copy(effects = effects) else it }))
            }
            ItemChanges(state, outcome.itemChanges, language, strings, { onPickItem(outcome.id) }, Modifier.padding(start = 10.dp)) { changes ->
                onChange(draft.copy(outcomes = draft.outcomes.map { if (it.id == outcome.id) it.copy(itemChanges = changes) else it }))
            }
        }
    }
}

/**
 * The only character of the card, who says the line. A click picks another one.
 * Old files may have more characters, or a name without an id. They stay until somebody removes them.
 */
@Composable
private fun Speaker(
    state: NarrativeEditorState, draft: NarrativeCardData, hint: NarrativeCard, language: String, strings: NarrativeStrings,
    onPick: () -> Unit, onChange: (NarrativeCardData) -> Unit
) {
    val ids = draft.references(NarrativeKind.CHARACTER)
    val name = hint.dialogue?.speakerName.orEmpty()
    val isNameOnly = draft.speakerId.isEmpty() && name.isNotBlank()
    val catalog = state.catalogIn(language)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(strings.character, onPick.takeIf { ids.isEmpty() && !isNameOnly })
        for (id in if (isNameOnly) listOf("") + ids else ids) {
            val entry = catalog.find(NarrativeKind.CHARACTER, id) ?: NarrativeEntry(id, id)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EntryText(
                    // The player sees the name from the card.
                    NarrativeKind.CHARACTER, if (id == draft.speakerId && name.isNotBlank()) entry.copy(name = name) else entry, state,
                    Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClick = onPick)
                )
                GlyphButton(Glyph.MINUS, {
                    onChange(if (id == draft.speakerId) draft.withoutSpeaker() else draft.withReferences(NarrativeKind.CHARACTER, ids - id))
                })
            }
        }
    }
}

@Composable
private fun References(
    state: NarrativeEditorState, kind: NarrativeKind, draft: NarrativeCardData, language: String, strings: NarrativeStrings,
    onAdd: () -> Unit, onChange: (NarrativeCardData) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(strings.kind(kind), onAdd)
        val ids = draft.references(kind)
        val catalog = state.catalogIn(language)
        for (id in ids) {
            val entry = catalog.find(kind, id) ?: NarrativeEntry(id, id)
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
        // Screenshots are wide, and sprites are closer to a square.
        val width = if (entry.pictureType == NarrativePictureType.SCREENSHOT) 80.dp else 45.dp
        EntryPreview(kind, entry.name.ifBlank { entry.id }, state.picture(entry.picture), width, 45.dp)
        Column(Modifier.weight(1f)) {
            Label(entry.name.ifBlank { entry.id }, maxLines = 1)
            if (entry.description.isNotBlank()) Label(entry.description, color = EditorColors.muted, size = 12, maxLines = 2)
        }
    }
}

/** A window in the middle of the screen. */
@Composable
internal fun BoxScope.Window(width: Dp = 460.dp, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.align(Alignment.Center).padding(24.dp).widthIn(max = width).fillMaxWidth()
            .background(EditorColors.panel, shape).border(1.dp, EditorColors.line, shape).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) { content() }
}
