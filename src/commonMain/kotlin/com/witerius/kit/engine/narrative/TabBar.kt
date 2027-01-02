package com.witerius.kit.engine.narrative

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

/** With more tabs than this they are in a list that drops down. */
internal const val MAX_TABS_IN_ROW = 6

/** All tabs in a row by the alphabet, or the button with the list of them and the open tab next to it. */
@Composable
internal fun TabBar(
    state: NarrativeEditorState, strings: NarrativeStrings,
    onNew: () -> Unit, onRename: (NarrativeBoard) -> Unit, onDelete: (NarrativeBoard) -> Unit, modifier: Modifier = Modifier
) {
    state.revision // Names of the tabs are not observable.
    val isList = state.boards.size > MAX_TABS_IN_ROW
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (isList) TabMenu(state, strings)
        for (board in if (isList) listOf(state.board) else state.tabsByName()) {
            val isOpen = board === state.board
            Row(
                Modifier.clip(RoundedCornerShape(8.dp))
                    .background(if (isOpen) EditorColors.board else Color.Transparent)
                    .clickable { state.select(board) }.padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Label(
                    board.name, Modifier.padding(vertical = 4.dp).widthIn(max = 220.dp),
                    if (isOpen) EditorColors.text else EditorColors.muted, bold = isOpen, maxLines = 1
                )
                if (isOpen) {
                    GlyphButton(Glyph.PENCIL, { onRename(board) }, size = 24.dp)
                    if (state.boards.size > 1) GlyphButton(Glyph.CLOSE, { onDelete(board) }, size = 24.dp)
                }
            }
        }
        GlyphButton(Glyph.PLUS, onNew)
    }
}

@Composable
private fun TabMenu(state: NarrativeEditorState, strings: NarrativeStrings) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        TextButton(strings.tabs, { isOpen = true })
        if (isOpen) Popup(BelowOrAbove, onDismissRequest = { isOpen = false }, properties = PopupProperties(focusable = true)) {
            val shape = RoundedCornerShape(8.dp)
            Column(
                // The width does not depend on the names, or it would jump during the search.
                Modifier.width(320.dp).heightIn(max = 480.dp)
                    .clip(shape).background(EditorColors.card).border(1.dp, EditorColors.line, shape).padding(4.dp)
            ) {
                var query by remember { mutableStateOf("") }
                val found = state.tabsByName(query)
                InputField("", query, { query = it }, Modifier.padding(4.dp), focused = true, placeholder = strings.searchTabs)
                if (found.isEmpty()) Label(
                    strings.nothingFound, Modifier.padding(horizontal = 12.dp, vertical = 9.dp), EditorColors.muted
                )
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    for (board in found) Label(
                        board.name,
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                            .background(if (board === state.board) EditorColors.line else Color.Transparent)
                            .clickable {
                                isOpen = false
                                state.select(board)
                            }.padding(horizontal = 12.dp, vertical = 9.dp),
                        bold = board === state.board, maxLines = 1
                    )
                }
            }
        }
    }
}

/** Under the button, or over it if there is no room. */
private object BelowOrAbove : PopupPositionProvider {
    private const val GAP = 4

    override fun calculatePosition(
        anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize
    ): IntOffset {
        val below = anchorBounds.bottom + GAP
        val fits = below + popupContentSize.height <= windowSize.height
        return IntOffset(anchorBounds.left, if (fits) below else (anchorBounds.top - GAP - popupContentSize.height).coerceAtLeast(0))
    }
}
