package com.witerius.kit.engine.narrative

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** Lists everything the reset takes back, next to the board where the same cards are marked. A click on a card shows it. */
@Composable
internal fun ResetPanel(
    state: NarrativeEditorState, reset: NarrativeReset, strings: NarrativeStrings, onReset: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier
) {
    state.revision // Names of tabs and cards are not observable.
    val shape = RoundedCornerShape(14.dp)
    fun title(id: String) = state.find(id)?.second?.shown?.title?.ifBlank { null } ?: strings.untitled
    Column(
        modifier.width(360.dp).background(EditorColors.panel, shape).border(1.dp, EditorColors.danger, shape).pointerInput(Unit) { }.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Label(strings.resetTitle(title(reset.cardId)), size = 16, bold = true)
        Label(strings.resetHint, color = EditorColors.muted, size = 12)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Label(strings.resetCards(reset.cards.size), Modifier.padding(bottom = 4.dp))
            for ([board, cards] in reset.cards.groupBy { state.find(it)?.first }) {
                if (board != null) Label(board.name, Modifier.padding(top = 4.dp), EditorColors.muted, 12)
                for (id in cards) Label(
                    title(id),
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable { state.lookAt(id) }.padding(horizontal = 8.dp, vertical = 5.dp),
                    EditorColors.danger, maxLines = 1
                )
            }
            if (reset.relations.isNotEmpty()) Label(strings.relations, Modifier.padding(top = 8.dp), EditorColors.muted, 12)
            for (change in reset.relations) {
                val name = state.catalog.find(NarrativeKind.CHARACTER, change.characterId)?.name?.ifBlank { null } ?: change.characterId
                Label("$name, ${state.relationName(change.relationId)}: ${change.from} → ${change.to}", Modifier.padding(horizontal = 8.dp, vertical = 3.dp), size = 13)
            }
            if (reset.items.isNotEmpty()) Label(strings.items, Modifier.padding(top = 8.dp), EditorColors.muted, 12)
            for (change in reset.items) {
                val name = state.catalog.find(NarrativeKind.ITEM, change.itemId)?.name?.ifBlank { null } ?: change.itemId
                Label("$name: ${if (change.amount > 0) "+" else ""}${change.amount}", Modifier.padding(horizontal = 8.dp, vertical = 3.dp), size = 13)
            }
        }
        when (reset.next) {
            NarrativeReset.Next.OPENS -> Label(strings.resetOpens, size = 13)
            NarrativeReset.Next.WAITS -> Label(strings.resetWaits, size = 13)
            NarrativeReset.Next.UNKNOWN -> Unit
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(strings.reset, onReset, color = EditorColors.danger)
            TextButton(strings.cancel, onCancel)
        }
    }
}
