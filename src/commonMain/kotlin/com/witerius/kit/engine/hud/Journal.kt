package com.witerius.kit.engine.hud

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.serialization.Serializable

/** Pages of the journal. */
@Serializable
enum class JournalPage {
    /** What the player has to do now. */
    TASKS,
    /** What the player has already done. */
    DONE,
    /** Everything that has happened, the latest first. */
    EVENTS
}

/** One record of the journal. Any text may be empty. */
class JournalEntry(
    val id: String,
    val title: String,
    val text: String = "",
    /** For example when it happened. The game writes it in its own way. */
    val note: String = ""
)

/** Tasks and events. The game puts them here and changes them at any time. */
class JournalState(settings: JournalSettings) {
    var settings by mutableStateOf(settings)
        private set

    var tasks by mutableStateOf(emptyList<JournalEntry>())
    var done by mutableStateOf(emptyList<JournalEntry>())

    /** The latest first. */
    var events by mutableStateOf(emptyList<JournalEntry>())

    private var opened by mutableStateOf(JournalPage.TASKS)
    val page: JournalPage get() = opened.takeIf { it in settings.pages } ?: settings.pages.first()

    val entries: List<JournalEntry> get() = when (page) {
        JournalPage.TASKS -> tasks
        JournalPage.DONE -> done
        JournalPage.EVENTS -> events
    }

    fun change(settings: JournalSettings) {
        this.settings = settings
    }

    fun open(page: JournalPage) {
        opened = page
    }
}

/** The journal in its place. */
@Composable
fun BoxScope.HudJournal(journal: JournalState, theme: HudTheme, strings: HudStrings, onClose: () -> Unit) =
    HudWindowPlace(journal.settings.place) { theme.Journal(journal, strings, onClose) }

/** The nearest tasks, always on the screen. Nothing if there are none. */
@Composable
fun BoxScope.HudTaskList(tasks: List<JournalEntry>, settings: TaskListSettings, theme: HudTheme, strings: HudStrings) {
    if (!settings.isVisible || tasks.isEmpty()) return
    Box(Modifier.align(settings.place.anchor.alignment).hudPadding(settings.place)) { theme.TaskList(tasks, settings, strings) }
}
