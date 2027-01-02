package com.witerius.kit.engine.narrative

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp
import com.witerius.kit.engine.items.ItemDetails
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/** The list of characters, items or locations: picks them for a card, creates, edits and deletes them. */
@Composable
internal fun CatalogDialog(
    state: NarrativeEditorState,
    kind: NarrativeKind,
    language: String,
    strings: NarrativeStrings,
    pickPicture: suspend () -> String?,
    selected: List<String>,
    onToggle: (NarrativeEntryData) -> Unit,
    onDeleted: (String) -> Unit,
    onClose: () -> Unit
) {
    var editing by remember { mutableStateOf<Editing?>(null) }
    var deleting by remember { mutableStateOf<NarrativeEntry?>(null) }
    var query by remember { mutableStateOf("") }

    Modal(onClose, refocus = editing == null && deleting == null) {
        Window {
            Label(strings.kind(kind), size = 17, bold = true)
            val all = state.catalogIn(language).entries(kind)
            val entries = state.search(kind, query, language)
            if (all.isNotEmpty()) InputField("", query, { query = it }, focused = true, placeholder = strings.search)
            if (entries.isEmpty()) Label(if (all.isEmpty()) strings.emptyList else strings.nothingFound, color = EditorColors.muted)
            LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(entries, key = { it.id }) { entry ->
                    val shape = RoundedCornerShape(8.dp)
                    val isSelected = entry.id in selected
                    Row(
                        Modifier.fillMaxWidth().clip(shape).background(EditorColors.field)
                            .border(1.dp, if (isSelected) EditorColors.accent else Color.Transparent, shape)
                            .clickable { state.entry(kind, entry.id)?.let(onToggle) }.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EntryText(kind, entry, state, Modifier.weight(1f))
                        if (entry.isUnique) Label(strings.unique, color = EditorColors.accent, size = 12)
                        GlyphButton(Glyph.PENCIL, { editing = Editing(state.entry(kind, entry.id)) })
                        GlyphButton(Glyph.CLOSE, { deleting = entry })
                    }
                }
            }
            state.errorText(strings)?.let { Label(it, color = EditorColors.danger) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(strings.create, { editing = Editing(null) })
                TextButton(strings.close, onClose, primary = true)
            }
        }
        editing?.let { EntryForm(state, kind, it.entry, language, strings, pickPicture) { editing = null } }
        deleting?.let { entry ->
            val question = strings.deleteEntry(entry.name.ifBlank { entry.id }, state.cardsWith(kind, entry.id))
            ConfirmDialog(question, strings, onDismiss = { deleting = null }) {
                state.deleteEntry(kind, entry)
                onDeleted(entry.id)
            }
        }
    }
}

/** The open form. It creates an entry if [entry] is null. */
internal class Editing(val entry: NarrativeEntryData?)

/** Edits a copy of the entry in all languages. Creates a new one if [original] is null, an item goes to [category] then. */
@Composable
internal fun EntryForm(
    state: NarrativeEditorState, kind: NarrativeKind, original: NarrativeEntryData?, initialLanguage: String, strings: NarrativeStrings,
    pickPicture: suspend () -> String?, category: String? = null, onClose: () -> Unit
) {
    val initial = remember {
        val type = if (kind == NarrativeKind.LOCATION) NarrativePictureType.SCREENSHOT else NarrativePictureType.SPRITE
        original ?: NarrativeEntryData("", pictureType = type)
    }
    var draft by remember { mutableStateOf(initial) }
    val initialDetails = remember { if (original == null) ItemDetails(category) else state.items.details(original.id) }
    var details by remember { mutableStateOf(initialDetails) }
    val initialPlaces = remember { state.mapItems.filter { it.item == original?.id }.map(::PlaceDraft) }
    var places by remember { mutableStateOf(initialPlaces) }
    /** Windows of the fields of an item open over the form. */
    var picker by remember { mutableStateOf<ItemPicker?>(null) }
    var language by remember { mutableStateOf(initialLanguage) }
    val text = draft.texts[language] ?: NarrativeEntryText()
    // Texts of another language show what is to be translated.
    val hint = draft.inLanguage(language, state.codes(language))
    val onText = { changed: NarrativeEntryText -> draft = draft.with(language, changed) }
    val onPicture = { path: String ->
        // The user may have switched the language while the dialog was open.
        val current = draft.texts[language]
        draft = if (current?.picture == null) draft.copy(picture = path) else draft.with(language, current.copy(picture = path))
    }
    var isPickingArt by remember { mutableStateOf(false) }
    val isNew = original == null
    // Windows does not tell upper case from lower case in names of files, so ids do not differ only by it.
    val isTaken = isNew && state.catalog.entries(kind).any { it.id.equals(draft.id, ignoreCase = true) }

    Modal(onDismiss = { if (draft == initial && details == initialDetails && places == initialPlaces) onClose() }, refocus = isPickingArt to picker) {
        Window(width = 680.dp) {
            Row(Modifier.weight(1f, fill = false), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                LanguageList(state.languages, language, { language = it.code }, Modifier.width(170.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) {
                    key(language) {
                        InputField(strings.name, text.name, { onText(text.copy(name = it)) }, focused = true, placeholder = hint.name)
                    }
                    InputField(strings.id, draft.id, { draft = draft.copy(id = it) }, enabled = isNew)
                    if (isNew) {
                        val isWrong = isTaken || draft.id.isNotEmpty() && !NarrativeStore.isValidId(draft.id)
                        Label(strings.idRule, color = if (isWrong) EditorColors.danger else EditorColors.muted, size = 12)
                    }
                    if (kind == NarrativeKind.CHARACTER) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Checkbox(strings.unique, draft.isUnique) { draft = draft.copy(isUnique = it) }
                        Label(strings.uniqueHint, color = EditorColors.muted, size = 12)
                    }
                    key(language) {
                        InputField(
                            strings.description, text.description, { onText(text.copy(description = it)) }, lines = 3, placeholder = hint.description
                        )
                    }
                    if (kind == NarrativeKind.ITEM && state.itemTools.hasMap) PlaceFields(draft.id, places, strings) { places = it }
                    if (kind == NarrativeKind.ITEM) ItemFields(state, draft.id, details, language, strings, { picker = it }) { details = it }
                    if (kind == NarrativeKind.LOCATION) {
                        SegmentSwitch(
                            NarrativePictureType.entries, draft.pictureType, strings::pictureType, { EditorColors.of(kind) },
                            { draft = draft.copy(pictureType = it) }, Modifier.fillMaxWidth()
                        )
                    }
                    key(language) {
                        PictureField(state, hint.picture, draft.pictureType, strings, pickPicture, onPickArt = { isPickingArt = true }, onPicture)
                    }
                    Checkbox(strings.sharedPicture, text.picture == null) { shared ->
                        onText(text.copy(picture = if (shared) null else draft.picture))
                    }
                }
            }
            state.errorText(strings)?.let { Label(it, color = EditorColors.danger) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val placed = places.mapNotNull { it.of(draft.id) }
                TextButton(
                    strings.save, { if (if (kind == NarrativeKind.ITEM) state.saveItem(draft, details, placed) else state.saveEntry(kind, draft)) onClose() },
                    primary = true, enabled = NarrativeStore.isValidId(draft.id) && !isTaken && placed.size == places.size
                )
                TextButton(strings.cancel, onClose)
            }
        }
    }
    picker?.let { ItemPickerDialog(state, it, draft.id, details, language, strings, onClose = { picker = null }) { details = it } }
    if (isPickingArt) ArtDialog(state, hint.picture, strings, onClose = { isPickingArt = false }) {
        isPickingArt = false
        onPicture(it.picture)
    }
}

/** Everything the game draws with code. A click picks a picture. */
@Composable
private fun ArtDialog(
    state: NarrativeEditorState, selected: String, strings: NarrativeStrings, onClose: () -> Unit, onPick: (NarrativeArt) -> Unit
) {
    Modal(onClose) {
        Window(width = 600.dp) {
            Label(strings.gameArts, size = 17, bold = true)
            LazyVerticalGrid(
                GridCells.Adaptive(130.dp), Modifier.heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(state.arts, key = { it.id }) { art ->
                    val shape = RoundedCornerShape(8.dp)
                    val image = state.picture(art.picture)
                    Column(
                        Modifier.clip(shape).background(EditorColors.field)
                            .border(1.dp, if (art.picture == selected.trim()) EditorColors.accent else EditorColors.line, shape)
                            .clickable { onPick(art) }.padding(8.dp),
                        Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally
                    ) {
                        Canvas(Modifier.fillMaxWidth().height(110.dp)) { if (image != null) drawFitted(image, Offset.Zero, size) }
                        Label(art.name, size = 13, maxLines = 1)
                    }
                }
            }
            TextButton(strings.cancel, onClose)
        }
    }
}

private sealed interface Preview {
    data object Empty : Preview
    data object Loading : Preview
    data object Missing : Preview
    class Ready(val image: ImageBitmap) : Preview
}

/** The path is typed or picked in the dialog of the system. The picture is shown at once. */
@Composable
private fun PictureField(
    state: NarrativeEditorState, path: String, type: NarrativePictureType, strings: NarrativeStrings,
    pickPicture: suspend () -> String?, onPickArt: () -> Unit, onChange: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val currentOnChange by rememberUpdatedState(onChange)
    val preview by produceState<Preview>(if (path.isBlank()) Preview.Empty else Preview.Loading, path) {
        if (path.isBlank()) {
            value = Preview.Empty
            return@produceState
        }
        delay(TYPING_PAUSE)
        value = state.loadPicture(path)?.let(Preview::Ready) ?: Preview.Missing
    }
    val canPickArt = type == NarrativePictureType.SPRITE && state.arts.isNotEmpty()
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier.fillMaxWidth().height(200.dp).clip(shape).background(EditorColors.field).border(1.dp, EditorColors.line, shape).padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        when (val shown = preview) {
            Preview.Empty -> Label(strings.noPicture, color = EditorColors.muted)
            Preview.Loading -> Label(strings.loading, color = EditorColors.muted)
            Preview.Missing -> {
                val reason = when {
                    NarrativeArt.idOf(path) != null -> strings.missingArt
                    canPickArt && path.trim().trim('"').endsWith(".kt", ignoreCase = true) -> strings.codePicture
                    else -> strings.badPicture
                }
                Label(reason, Modifier.padding(horizontal = 16.dp), EditorColors.danger)
            }
            is Preview.Ready -> Canvas(Modifier.fillMaxSize()) { drawFitted(shown.image, Offset.Zero, size) }
        }
    }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val label = if (type == NarrativePictureType.SCREENSHOT) strings.screenshotPath else strings.spritePath
        InputField(label, path, onChange, Modifier.weight(1f))
        TextButton(strings.browse, { scope.launch { pickPicture()?.let { currentOnChange(it) } } })
        if (canPickArt) TextButton(strings.fromGame, onPickArt)
    }
}

private val TYPING_PAUSE = 200.milliseconds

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
