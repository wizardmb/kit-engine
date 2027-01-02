package com.witerius.kit.engine.narrative

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds
import com.witerius.kit.engine.controls.PlaySettings
import com.witerius.kit.engine.world.DifficultySettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface Loading {
    data object Active : Loading
    class Failed(val message: String) : Loading
    class Ready(val state: NarrativeEditorState) : Loading
}

private sealed interface Popup {
    /** [node] is null for an empty place. [at] is in pixels, and [point] is the same place on the board. */
    class Menu(val node: CardNode?, val at: Offset, val point: Offset) : Popup
    class Edit(val node: CardNode) : Popup
    class DeleteCard(val node: CardNode) : Popup
    /** Names a new tab if [board] is null. */
    class TabName(val board: NarrativeBoard?) : Popup
    class DeleteTab(val board: NarrativeBoard) : Popup
    data object AddLanguage : Popup
    class DeleteLanguage(val language: NarrativeLanguage) : Popup
    data object LastLanguage : Popup
    data object Settings : Popup
    data object Planet : Popup
    data object Items : Popup
}

/** Stays collapsed when the editor is opened again, until the program is closed. */
private var isHintCollapsed by mutableStateOf(false)

/** A short message that goes away by itself. Every one is a new object, so the same text can be shown again. */
private class Toast(val text: String)

private val TOAST_TIME = 4.seconds

/**
 * An editor of the story as a board of linked cards, for debug builds of a game.
 * It reads and writes [files], see [NarrativeStore] for the format.
 *
 * [language] is the code of the language of the editor itself. Its labels change as soon as another one is passed,
 * and are in English for all languages other than Russian. The languages the game is translated to are a different thing:
 * they are a part of the narrative, and the user adds and removes them in the editor.
 * [pickPicture] asks the user for a picture and returns its path, or null if they changed their mind.
 * [arts] are pictures that the game draws with code. They can be chosen instead of files.
 * [events] are what the game tells about its characters. The author picks an id of an event from them.
 * With [world] the author can also set up biomes and the map of the planet.
 * With [hud] the author can also set up the interface of the game, see [HudTools].
 * With [play], the standard rules of playing, the author can also choose modes of control and set up the fog of war.
 * With [progress] the author can reset cards that the player has passed.
 * With [difficulty], the standard levels, the author can also set up what levels of difficulty the player chooses from.
 * They are on the page of the world, so [world] is needed too.
 * [items] tell what items begin with and who can use them, see [ItemTools].
 */
@Composable
fun NarrativeEditor(
    files: NarrativeFiles,
    pickPicture: suspend () -> String?,
    onBack: () -> Unit,
    language: String = "en",
    arts: List<NarrativeArt> = emptyList(),
    events: List<NarrativeGameEvent> = emptyList(),
    world: WorldTools? = null,
    progress: NarrativeProgress? = null,
    hud: HudTools? = null,
    play: PlaySettings? = null,
    items: ItemTools = remember { ItemTools() },
    difficulty: DifficultySettings? = null
) {
    val strings = NarrativeStrings.of(language)
    var attempt by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf<Loading>(Loading.Active) }
    LaunchedEffect(files, attempt) {
        loading = Loading.Active
        loading = try {
            Loading.Ready(withContext(Dispatchers.Default) { NarrativeEditorState.open(NarrativeStore(files), language) })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Loading.Failed(e.message ?: e.toString())
        }
    }
    Box(Modifier.fillMaxSize().background(EditorColors.board)) {
        when (val current = loading) {
            Loading.Active -> Label(strings.loading, Modifier.align(Alignment.Center), EditorColors.muted)
            is Loading.Failed -> Window {
                Label(strings.loadFailed, size = 17, bold = true)
                Label(current.message, color = EditorColors.danger)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(strings.retry, { attempt++ }, primary = true)
                    TextButton(strings.back, onBack)
                }
            }
            is Loading.Ready -> {
                SideEffect {
                    current.state.arts = arts
                    current.state.gameEvents = events
                    current.state.worldTools = world
                    current.state.hudTools = hud
                    current.state.standardPlay = play
                    current.state.standardDifficulty = difficulty
                    current.state.progress = progress
                    current.state.itemTools = items
                }
                Editor(current.state, strings, pickPicture, onBack)
            }
        }
    }
}

@Composable
private fun Editor(
    state: NarrativeEditorState, strings: NarrativeStrings, pickPicture: suspend () -> String?, onBack: () -> Unit
) {
    LaunchedEffect(state) { state.loadPictures() }
    var popup by remember { mutableStateOf<Popup?>(null) }
    val close = { popup = null }
    val focus = remember { FocusRequester() }
    LaunchedEffect(popup == null) { if (popup == null) focus.requestFocus() }
    var toast by remember { mutableStateOf<Toast?>(null) }
    LaunchedEffect(toast) {
        delay(TOAST_TIME)
        toast = null
    }
    fun paste(at: Offset?) {
        val pasted = state.paste(at) ?: return
        toast = Toast(strings.pasted(pasted.size, pasted.startsWithoutEvent))
    }

    val scope = rememberCoroutineScope()
    var isResetting by remember { mutableStateOf(false) }
    /** Works with the progress of the player, one action at a time. */
    fun withProgress(action: suspend () -> Unit) {
        if (isResetting) return
        isResetting = true
        scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                toast = Toast("${strings.progressFailed}: ${e.message ?: e}")
            } finally {
                isResetting = false
            }
        }
    }

    Box(
        Modifier.fillMaxSize()
            .onEscape {
                state.mode = BoardMode.Browse
                close()
            }
            .onKeyEvent {
                // Fields of an open form paste text by themselves.
                val isPaste = popup == null && it.key == Key.V && (it.isCtrlPressed || it.isMetaPressed)
                if (isPaste && it.type == KeyEventType.KeyDown) {
                    state.mode = BoardMode.Browse
                    paste(state.board.pointer)
                }
                isPaste
            }
            .focusRequester(focus).focusable()
    ) {
        BoardCanvas(
            state, strings,
            onPress = { focus.requestFocus() },
            onMenu = { node, at, point -> if (node != null || state.copied != null) popup = Popup.Menu(node, at, point) },
            onEdit = { popup = Popup.Edit(it) },
            onCopy = {
                state.copy(it)
                toast = Toast(strings.copied(it.size))
            }
        )
        TopBar(state, strings, onBack) { popup = it }
        LanguagePanel(
            state.languages, state.language,
            onSelect = state::selectLanguage,
            onDelete = { popup = if (state.languages.size == 1) Popup.LastLanguage else Popup.DeleteLanguage(it) },
            onAdd = { popup = Popup.AddLanguage },
            Modifier.align(Alignment.TopEnd).padding(top = 64.dp, end = 12.dp)
        )
        BottomPanel(state, strings, onUndoReset = {
            withProgress {
                state.undoReset()
                toast = Toast(strings.resetUndone)
            }
        })
        (state.mode as? BoardMode.Resetting)?.let { mode ->
            ResetPanel(
                state, mode.reset, strings, onReset = { withProgress { state.reset(mode.reset) } }, onCancel = { state.mode = BoardMode.Browse },
                Modifier.align(Alignment.TopStart).padding(top = 64.dp, start = 12.dp, bottom = 16.dp)
            )
        }
        toast?.let {
            val shape = RoundedCornerShape(10.dp)
            Label(
                it.text, Modifier.align(Alignment.TopCenter).padding(top = 72.dp).widthIn(max = 620.dp)
                    .background(EditorColors.panel, shape).border(1.dp, EditorColors.accent, shape).padding(horizontal = 16.dp, vertical = 11.dp)
            )
        }

        when (val open = popup) {
            null -> Unit
            is Popup.Menu -> CardMenu(state, open, strings, close, { paste(open.point) }, onReset = { node ->
                withProgress { if (!state.planReset(node.id)) toast = Toast(strings.resetNothing) }
            }) { popup = it }
            is Popup.Edit -> CardForm(state, open.node, strings, pickPicture, close)
            is Popup.DeleteCard -> ConfirmDialog(strings.deleteCard(open.node.shown.title.ifBlank { strings.untitled }), strings, close) {
                state.deleteCard(open.node)
            }
            is Popup.TabName -> TabNameDialog(open.board?.name.orEmpty(), if (open.board == null) strings.newTab else strings.renameTab, strings, { state.checkTabName(it, open.board) }, close) {
                if (open.board == null) state.addTab(it, strings.startTitle) else state.renameTab(open.board, it)
            }
            is Popup.DeleteTab -> ConfirmDialog(strings.deleteTab(open.board.name, open.board.cards.size), strings, close) {
                state.deleteTab(open.board)
            }
            Popup.AddLanguage -> AddLanguageDialog(
                state.languages, strings, onAdd = state::addLanguage, state.errorText(strings), close
            )
            is Popup.DeleteLanguage -> ConfirmDialog(strings.deleteLanguage(open.language.name), strings, close) {
                state.deleteLanguage(open.language)
            }
            Popup.LastLanguage -> MessageDialog(strings.lastLanguage, strings, close)
            Popup.Settings -> SettingsPanel(state, strings, onPlanet = { popup = Popup.Planet }, close)
            Popup.Items -> ItemsPanel(state, strings, pickPicture, close)
            Popup.Planet -> state.worldTools?.let { PlanetEditor(state, it, strings, close) }
        }
    }
}

@Composable
private fun BoxScope.TopBar(
    state: NarrativeEditorState, strings: NarrativeStrings, onBack: () -> Unit, onPopup: (Popup) -> Unit
) {
    state.revision // Names of the tabs are not observable.
    Row(
        Modifier.align(Alignment.TopStart).fillMaxWidth().background(EditorColors.panel)
            .pointerInput(Unit) { } // Keeps the board from taking clicks on the bar.
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TextButton(strings.back, onBack)
        TabBar(
            state, strings, onNew = { onPopup(Popup.TabName(null)) }, onRename = { onPopup(Popup.TabName(it)) },
            onDelete = { onPopup(Popup.DeleteTab(it)) }, Modifier.weight(1f)
        )
        TextButton(strings.items, { onPopup(Popup.Items) })
        TextButton(strings.settings, { onPopup(Popup.Settings) })
        TextButton(strings.toStart, {
            state.board.lookAtStart()
            state.changed()
        })
    }
}

@Composable
private fun BoxScope.BottomPanel(state: NarrativeEditorState, strings: NarrativeStrings, onUndoReset: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.align(Alignment.BottomStart).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        state.errorText(strings)?.let {
            Row(
                Modifier.background(EditorColors.panel, shape).border(1.dp, EditorColors.danger, shape)
                    .pointerInput(Unit) { }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Label(it, Modifier.widthIn(max = 560.dp), EditorColors.danger)
                TextButton(strings.retry, { state.saveAll() })
            }
        }
        if (state.recreated > 0) Row(
            Modifier.background(EditorColors.panel, shape).border(1.dp, EditorColors.start, shape)
                .pointerInput(Unit) { }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Label(strings.recreated(state.recreated), Modifier.widthIn(max = 560.dp))
            TextButton(strings.close, { state.recreated = 0 })
        }
        state.lastReset?.let {
            Row(
                Modifier.background(EditorColors.panel, shape).border(1.dp, EditorColors.start, shape)
                    .pointerInput(Unit) { }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Label(strings.resetDone(it.cards.size), Modifier.widthIn(max = 560.dp))
                TextButton(strings.undo, onUndoReset)
                TextButton(strings.close, { state.lastReset = null })
            }
        }
        // The panel of the reset has its own buttons.
        if (state.mode !is BoardMode.Resetting) Row(
            Modifier.background(EditorColors.panel, shape).border(1.dp, EditorColors.line, shape)
                .pointerInput(Unit) { }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (state.mode == BoardMode.Browse) {
                TextButton(strings.addCard, { state.mode = BoardMode.Placing }, primary = true)
                TextButton(strings.copyCards, { state.mode = BoardMode.Copying })
            } else TextButton(strings.cancel, { state.mode = BoardMode.Browse })
            val hint = when (state.mode) {
                BoardMode.Browse, is BoardMode.Resetting -> strings.hintIdle
                BoardMode.Placing -> strings.hintPlacing
                BoardMode.Copying -> strings.hintCopying
                is BoardMode.Linking -> strings.hintLinking
            }
            // The other hints are short and tell what to do right now.
            val canCollapse = state.mode == BoardMode.Browse
            if (!canCollapse || !isHintCollapsed) Label(hint, Modifier.widthIn(max = 720.dp), EditorColors.muted, 13)
            if (canCollapse) GlyphButton(if (isHintCollapsed) Glyph.RIGHT else Glyph.LEFT, { isHintCollapsed = !isHintCollapsed })
        }
    }
}

@Composable
private fun CardMenu(
    state: NarrativeEditorState, menu: Popup.Menu, strings: NarrativeStrings, onClose: () -> Unit, onPaste: () -> Unit,
    onReset: (CardNode) -> Unit, onPopup: (Popup) -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) if (awaitPointerEvent().changes.any { it.pressed && !it.previousPressed }) onClose()
            }
        }
    )
    Column(
        Modifier.layout { measurable, constraints ->
            val menuSize = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            // Near the right and bottom edges the menu moves back to stay on screen.
            val x = menu.at.x.roundToInt().coerceAtMost(constraints.maxWidth - menuSize.width).coerceAtLeast(0)
            val y = menu.at.y.roundToInt().coerceAtMost(constraints.maxHeight - menuSize.height).coerceAtLeast(0)
            layout(menuSize.width, menuSize.height) { menuSize.place(x, y) }
        }.width(IntrinsicSize.Max)
            .background(EditorColors.panel, shape).border(1.dp, EditorColors.line, shape).padding(4.dp)
    ) {
        @Composable
        fun item(text: String, color: Color, onClick: () -> Unit) = Label(
            text,
            Modifier.fillMaxWidth().clip(shape).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
            color
        )
        val node = menu.node
        if (node != null) item(strings.edit, EditorColors.text) { onPopup(Popup.Edit(node)) }
        if (state.copied != null) item(strings.paste, EditorColors.text) {
            onClose()
            onPaste()
        }
        if (node != null && state.progress != null) item(strings.resetCard, EditorColors.text) {
            onClose()
            onReset(node)
        }
        // A tab always has the card it starts with.
        if (node != null && node.id != state.board.startId) item(strings.delete, EditorColors.danger) { onPopup(Popup.DeleteCard(node)) }
    }
}

@Composable
private fun TabNameDialog(
    initial: String, title: String, strings: NarrativeStrings, check: (String) -> TabNameCheck, onClose: () -> Unit, onSave: (String) -> Unit
) {
    var name by remember { mutableStateOf(initial) }
    val result = remember(name) { check(name.trim()) }
    Modal(onClose) {
        Window {
            InputField(title, name, { name = it }, focused = true)
            if (name.isNotBlank() && result != TabNameCheck.FREE) {
                Label(if (result == TabNameCheck.TAKEN) strings.tabNameTaken else strings.tabNameRule, color = EditorColors.danger, size = 12)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(strings.save, { onClose(); onSave(name.trim()) }, primary = true, enabled = result == TabNameCheck.FREE)
                TextButton(strings.cancel, onClose)
            }
        }
    }
}
