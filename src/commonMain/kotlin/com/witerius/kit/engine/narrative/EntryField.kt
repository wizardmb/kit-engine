package com.witerius.kit.engine.narrative

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider

/**
 * A field that suggests entries of the catalog while the user types. The arrows and Enter pick one too.
 * Any other text stays as it is.
 */
@Composable
internal fun EntryField(
    state: NarrativeEditorState, kind: NarrativeKind, language: String, label: String, value: String,
    onChange: (String) -> Unit, onPick: (NarrativeEntry) -> Unit, modifier: Modifier = Modifier, placeholder: String = ""
) {
    var isOpen by remember { mutableStateOf(false) }
    var current by remember { mutableIntStateOf(0) }
    var width by remember { mutableIntStateOf(0) }
    val found = if (isOpen) state.search(kind, value, language) else emptyList()
    val pick = { entry: NarrativeEntry ->
        isOpen = false
        onPick(entry)
    }
    Box(
        modifier.onSizeChanged { width = it.width }
            .onFocusChanged { if (it.hasFocus) isOpen = value.isEmpty() else isOpen = false }
            .onPreviewKeyEvent {
                if (found.isEmpty() || it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (it.key) {
                    Key.DirectionDown -> current = (current + 1) % found.size
                    Key.DirectionUp -> current = (current + found.size - 1) % found.size
                    Key.Enter, Key.NumPadEnter -> pick(found[current.coerceAtMost(found.lastIndex)])
                    Key.Escape -> isOpen = false
                    else -> return@onPreviewKeyEvent false
                }
                true
            }
    ) {
        InputField(label, value, {
            onChange(it)
            current = 0
            isOpen = true
        }, placeholder = placeholder)
        if (found.isNotEmpty()) Popup(BelowOrAbove, onDismissRequest = { isOpen = false }) {
            val shape = RoundedCornerShape(8.dp)
            val list = rememberLazyListState()
            LaunchedEffect(current) { list.animateScrollToItem(current) }
            LazyColumn(
                // The cursor stays in the field.
                Modifier.focusProperties { canFocus = false }.width(with(LocalDensity.current) { width.toDp() }).heightIn(max = 260.dp)
                    .clip(shape).background(EditorColors.card).border(1.dp, EditorColors.line, shape).padding(4.dp),
                list
            ) {
                itemsIndexed(found, key = { _, entry -> entry.id }) { i, entry ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                            .background(if (i == current) EditorColors.line else Color.Transparent)
                            .clickable { pick(entry) }.padding(6.dp),
                        Arrangement.spacedBy(8.dp), Alignment.CenterVertically
                    ) {
                        EntryPreview(kind, entry.name.ifBlank { entry.id }, state.picture(entry.picture), 32.dp, 32.dp)
                        Column(Modifier.weight(1f)) {
                            Label(entry.name.ifBlank { entry.id }, maxLines = 1)
                            Label(entry.id, color = EditorColors.muted, size = 12, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** Under the field, or over it if there is no room. */
internal object BelowOrAbove : PopupPositionProvider {
    private const val GAP = 4

    override fun calculatePosition(
        anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize
    ): IntOffset {
        val below = anchorBounds.bottom + GAP
        val fits = below + popupContentSize.height <= windowSize.height
        return IntOffset(anchorBounds.left, if (fits) below else (anchorBounds.top - GAP - popupContentSize.height).coerceAtLeast(0))
    }
}
