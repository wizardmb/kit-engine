package com.witerius.kit.engine.narrative

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The languages of the game in a column. The board shows texts in the selected one. */
@Composable
internal fun LanguagePanel(
    languages: List<NarrativeLanguage>, selected: NarrativeLanguage, onSelect: (NarrativeLanguage) -> Unit,
    onDelete: (NarrativeLanguage) -> Unit, onAdd: () -> Unit, modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier.width(176.dp).background(EditorColors.panel, shape).border(1.dp, EditorColors.line, shape)
            .pointerInput(Unit) { } // Keeps the board from taking clicks on the panel.
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        LanguageList(languages, selected.code, onSelect, Modifier.heightIn(max = 320.dp), onDelete)
        GlyphButton(Glyph.PLUS, onAdd)
    }
}

/** Scrolls when there are many languages. */
@Composable
internal fun LanguageList(
    languages: List<NarrativeLanguage>, selected: String, onSelect: (NarrativeLanguage) -> Unit,
    modifier: Modifier = Modifier, onDelete: ((NarrativeLanguage) -> Unit)? = null
) {
    Column(modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(2.dp)) {
        for (language in languages) {
            val isSelected = language.code == selected
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) EditorColors.accent else Color.Transparent)
                    .clickable { onSelect(language) }.heightIn(min = 34.dp).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val color = if (isSelected) EditorColors.field else EditorColors.muted
                Label(language.code.uppercase(), color = color, size = 12, bold = true, maxLines = 1)
                Label(language.name, Modifier.weight(1f), color, 13, maxLines = 1)
                if (isSelected && onDelete != null) GlyphButton(Glyph.CLOSE, { onDelete(language) }, size = 22.dp)
            }
        }
    }
}

/** Finds a language by its name and picks one of its codes. */
@Composable
internal fun AddLanguageDialog(
    taken: List<NarrativeLanguage>, strings: NarrativeStrings,
    onAdd: (NarrativeLanguage) -> Boolean, error: String?, onClose: () -> Unit
) {
    val known by produceState(emptyList<KnownLanguage>(), strings) {
        value = withContext(Dispatchers.Default) { knownLanguages(strings.code) }
    }
    var name by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<KnownLanguage?>(null) }
    var code by remember { mutableStateOf<String?>(null) }
    fun isTaken(code: String) = taken.any { it.code.equals(code, ignoreCase = true) }

    Modal(onClose) {
        Window {
            Label(strings.newLanguage, size = 17, bold = true)
            InputField(strings.languageName, name, {
                name = it
                picked = null
                code = null
            }, focused = true)
            val language = picked
            val shape = RoundedCornerShape(8.dp)
            if (language == null) {
                val found = remember(known, name) { known.search(name) }
                if (known.isNotEmpty() && found.isEmpty()) Label(strings.nothingFound, color = EditorColors.muted)
                LazyColumn(Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(found, key = { it.codes.first().code }) { option ->
                        Row(
                            Modifier.fillMaxWidth().clip(shape).background(EditorColors.field).clickable {
                                picked = option
                                name = option.name
                                code = option.codes.map { it.code }.firstOrNull { !isTaken(it) }
                            }.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Label(option.name, maxLines = 1)
                            if (option.translated != option.name) Label(option.translated, Modifier.weight(1f), EditorColors.muted, maxLines = 1)
                        }
                    }
                }
            } else {
                Label(strings.languageCode, color = EditorColors.muted, size = 12)
                LazyColumn(Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(language.codes, key = { it.code }) { option ->
                        val isFree = !isTaken(option.code)
                        Row(
                            Modifier.fillMaxWidth().clip(shape).background(EditorColors.field)
                                .border(1.dp, if (option.code == code) EditorColors.accent else Color.Transparent, shape)
                                .clickable(isFree) { code = option.code }.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Label(option.code, color = if (isFree) EditorColors.text else EditorColors.muted, bold = true)
                            val note = if (isFree) option.region else strings.alreadyAdded
                            Label(note, Modifier.weight(1f), EditorColors.muted, maxLines = 1)
                        }
                    }
                }
            }
            error?.let { Label("${strings.saveFailed}: $it", color = EditorColors.danger) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(
                    strings.add, { code?.let { if (onAdd(NarrativeLanguage(it, name))) onClose() } }, primary = true, enabled = code != null
                )
                TextButton(strings.cancel, onClose)
            }
        }
    }
}

@Composable
internal fun MessageDialog(text: String, strings: NarrativeStrings, onClose: () -> Unit) {
    Modal(onClose) {
        Window {
            Label(text, color = EditorColors.danger)
            TextButton(strings.close, onClose, primary = true)
        }
    }
}
