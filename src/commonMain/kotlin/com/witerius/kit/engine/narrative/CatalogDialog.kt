package com.witerius.kit.engine.narrative

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.decodeToImageBitmap
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** The list of characters, items or locations: picks them for a card, creates, edits and deletes them. */
@Composable
internal fun CatalogDialog(
    state: NarrativeEditorState,
    kind: NarrativeKind,
    strings: NarrativeStrings,
    pickImage: suspend () -> PickedImage?,
    selected: List<String>,
    onToggle: (NarrativeEntry) -> Unit,
    onDeleted: (NarrativeEntry) -> Unit,
    onClose: () -> Unit
) {
    var editing by remember { mutableStateOf<NarrativeEntry?>(null) }
    var deleting by remember { mutableStateOf<NarrativeEntry?>(null) }

    Modal(onClose, refocus = editing == null && deleting == null) {
        Window {
            Label(strings.kind(kind), size = 17, bold = true)
            val entries = state.catalog.entries(kind)
            if (entries.isEmpty()) Label(strings.emptyList, color = EditorColors.muted)
            LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(entries, key = { it.id }) { entry ->
                    val shape = RoundedCornerShape(8.dp)
                    val isSelected = entry.id in selected
                    Row(
                        Modifier.fillMaxWidth().clip(shape).background(EditorColors.field)
                            .border(1.dp, if (isSelected) EditorColors.accent else Color.Transparent, shape)
                            .clickable { onToggle(entry) }.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EntryText(kind, entry, state, Modifier.weight(1f))
                        GlyphButton(Glyph.PENCIL, { editing = entry })
                        GlyphButton(Glyph.CLOSE, { deleting = entry })
                    }
                }
            }
            state.error?.let { Label("${strings.saveFailed}: $it", color = EditorColors.danger) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(strings.create, { editing = NarrativeEntry("") })
                TextButton(strings.close, onClose, primary = true)
            }
        }
        editing?.let { entry -> EntryForm(state, kind, entry, strings, pickImage) { editing = null } }
        deleting?.let { entry ->
            val question = strings.deleteEntry(entry.name.ifBlank { entry.id }, state.cardsWith(kind, entry.id))
            ConfirmDialog(question, strings, onDismiss = { deleting = null }) {
                state.deleteEntry(kind, entry)
                onDeleted(entry)
            }
        }
    }
}

@Composable
private fun EntryForm(
    state: NarrativeEditorState, kind: NarrativeKind, original: NarrativeEntry, strings: NarrativeStrings,
    pickImage: suspend () -> PickedImage?, onClose: () -> Unit
) {
    val isNew = original.id.isEmpty()
    var draft by remember { mutableStateOf(original) }
    var picked by remember { mutableStateOf<PickedImage?>(null) }
    val scope = rememberCoroutineScope()
    // Icons are named after ids, and Windows does not tell upper case from lower case in names.
    val isTaken = isNew && state.catalog.entries(kind).any { it.id.equals(draft.id, ignoreCase = true) }

    Modal(onDismiss = { if (draft == original && picked == null) onClose() }) {
        Window {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val preview = remember(picked) { (picked as? PickedImage.Png)?.bytes?.decodeToImageBitmap() }
                EntryIcon(kind, draft.name, preview ?: state.icon(original), 56.dp)
                TextButton(strings.chooseIcon, { scope.launch { pickImage()?.let { picked = it } } })
            }
            if (picked == PickedImage.Unreadable) Label(strings.badIcon, color = EditorColors.danger)
            InputField(strings.name, draft.name, { draft = draft.copy(name = it) }, focused = true)
            InputField(strings.id, draft.id, { draft = draft.copy(id = it) }, enabled = isNew)
            if (isNew) {
                val isWrong = isTaken || draft.id.isNotEmpty() && !NarrativeStore.isValidId(draft.id)
                Label(strings.idRule, color = if (isWrong) EditorColors.danger else EditorColors.muted, size = 12)
            }
            InputField(strings.description, draft.description, { draft = draft.copy(description = it) }, lines = 3)
            state.error?.let { Label("${strings.saveFailed}: $it", color = EditorColors.danger) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(
                    strings.save, { if (state.saveEntry(kind, draft, (picked as? PickedImage.Png)?.bytes)) onClose() },
                    primary = true, enabled = NarrativeStore.isValidId(draft.id) && !isTaken
                )
                TextButton(strings.cancel, onClose)
            }
        }
    }
}

@Composable
internal fun ConfirmDialog(question: String, strings: NarrativeStrings, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    Modal(onDismiss) {
        Window {
            Label(question)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(strings.delete, { onDismiss(); onConfirm() }, color = EditorColors.danger)
                TextButton(strings.cancel, onDismiss)
            }
        }
    }
}
