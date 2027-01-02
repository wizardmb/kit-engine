package com.witerius.kit.engine.narrative

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.witerius.kit.engine.hud.HudPlace
import com.witerius.kit.engine.hud.HudStrings
import com.witerius.kit.engine.hud.InventorySettings
import com.witerius.kit.engine.hud.InventoryState
import com.witerius.kit.engine.hud.JournalEntry
import com.witerius.kit.engine.hud.JournalPage
import com.witerius.kit.engine.hud.JournalSettings
import com.witerius.kit.engine.hud.JournalState
import com.witerius.kit.engine.hud.TaskListSettings
import com.witerius.kit.engine.hud.HudChange
import com.witerius.kit.engine.hud.HudNotice
import com.witerius.kit.engine.hud.NoticeSettings
import com.witerius.kit.engine.hud.hudPadding
import com.witerius.kit.engine.hud.inventoryItem
import com.witerius.kit.engine.hud.inventorySections

/** The inventory, in the preview with all items of the game. */
@Composable
internal fun InventoryPage(
    state: NarrativeEditorState, tools: HudTools, settings: InventorySettings, strings: NarrativeStrings, onChange: (InventorySettings) -> Unit
) {
    val texts = HudPageStrings.of(strings.code)
    val codes = state.codes(strings.code)
    Label(texts.inventoryHint, color = EditorColors.muted, size = 13)
    VisibilityRow(strings.canBeOpened, settings.isVisible, { onChange(settings.copy(isVisible = it)) }, strings, settings != tools.standard.inventory) { onChange(tools.standard.inventory) }

    val inventory = remember { InventoryState(settings) }.also {
        it.change(settings)
        it.sections = state.items.inventorySections(codes)
        it.items = state.catalogIn(strings.code).items.mapIndexed { i, entry ->
            state.items.inventoryItem(entry.id, entry.name.ifBlank { entry.id }, 1 + i % 3, entry.description, state.picture(entry.picture), codes)
        }
    }
    WindowPreview(tools, settings.place, { onChange(settings.copy(place = it)) }) {
        if (settings.isVisible) tools.skins.themeOf(settings.skin).Inventory(inventory, HudStrings.of(strings.code)) {}
    }

    SkinPicker(tools, settings.skin, strings) { onChange(settings.copy(skin = it)) }
    PlaceFields(settings.place, strings) { onChange(settings.copy(place = it)) }
    FieldGroup(texts.size) {
        NumberSlider(texts.columns, settings.columns, InventorySettings.COLUMNS) { onChange(settings.copy(columns = it)) }
        NumberSlider(texts.rows, settings.rows, InventorySettings.ROWS) { onChange(settings.copy(rows = it)) }
        NumberSlider(texts.cellSize, settings.cellSize, InventorySettings.CELLS) { onChange(settings.copy(cellSize = it)) }
    }
    FieldGroup(texts.sections) {
        Label(texts.sectionsHint, color = EditorColors.muted, size = 13)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Checkbox(texts.allItems, settings.hasAll) { onChange(settings.copy(hasAll = it)) }
            for (category in state.items.variantsOf(null)) Checkbox(category.name(codes), category.id !in settings.hiddenSections) { isOn ->
                onChange(settings.copy(hiddenSections = if (isOn) settings.hiddenSections - category.id else settings.hiddenSections + category.id))
            }
        }
    }
}

/** The journal, in the preview with records that only show how they look. */
@Composable
internal fun JournalPageSettings(tools: HudTools, settings: JournalSettings, strings: NarrativeStrings, onChange: (JournalSettings) -> Unit) {
    val texts = HudPageStrings.of(strings.code)
    Label(texts.journalHint, color = EditorColors.muted, size = 13)
    VisibilityRow(strings.canBeOpened, settings.isVisible, { onChange(settings.copy(isVisible = it)) }, strings, settings != tools.standard.journal) { onChange(tools.standard.journal) }

    val journal = remember { JournalState(settings) }.also {
        it.change(settings)
        it.tasks = sampleEntries(texts)
        it.done = it.tasks.take(1)
        it.events = it.tasks
    }
    WindowPreview(tools, settings.place, { onChange(settings.copy(place = it)) }) {
        if (settings.isVisible) tools.skins.themeOf(settings.skin).Journal(journal, HudStrings.of(strings.code)) {}
    }

    SkinPicker(tools, settings.skin, strings) { onChange(settings.copy(skin = it)) }
    PlaceFields(settings.place, strings) { onChange(settings.copy(place = it)) }
    FieldGroup(texts.size) {
        NumberSlider(texts.width, settings.width, JournalSettings.WIDTHS) { onChange(settings.copy(width = it)) }
        NumberSlider(texts.height, settings.height, JournalSettings.HEIGHTS) { onChange(settings.copy(height = it)) }
    }
    FieldGroup(texts.pages) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for (page in JournalPage.entries) Checkbox(
                when (page) {
                    JournalPage.TASKS -> texts.tasks
                    JournalPage.DONE -> texts.done
                    JournalPage.EVENTS -> texts.events
                }, page in settings.pages
            ) { isOn ->
                val pages = JournalPage.entries.filter { if (it == page) isOn else it in settings.pages }
                // The journal needs at least one page.
                if (pages.isNotEmpty()) onChange(settings.copy(pages = pages))
            }
        }
    }
}

/** Tasks that are always on the screen. */
@Composable
internal fun TaskListPage(tools: HudTools, settings: TaskListSettings, strings: NarrativeStrings, onChange: (TaskListSettings) -> Unit) {
    val texts = HudPageStrings.of(strings.code)
    Label(texts.taskListHint, color = EditorColors.muted, size = 13)
    VisibilityRow(strings.isShown, settings.isVisible, { onChange(settings.copy(isVisible = it)) }, strings, settings != tools.standard.tasks) { onChange(tools.standard.tasks) }

    WindowPreview(tools, settings.place, { onChange(settings.copy(place = it)) }) {
        if (settings.isVisible) tools.skins.themeOf(settings.skin).TaskList(sampleEntries(texts), settings, HudStrings.of(strings.code))
    }

    SkinPicker(tools, settings.skin, strings) { onChange(settings.copy(skin = it)) }
    PlaceFields(settings.place, strings) { onChange(settings.copy(place = it)) }
    NumberSlider(texts.width, settings.width, TaskListSettings.WIDTHS) { onChange(settings.copy(width = it)) }
    NumberSlider(texts.taskCount, settings.count, TaskListSettings.COUNTS) { onChange(settings.copy(count = it)) }
}

/** Messages that appear for a few seconds. In the preview one is always there. */
@Composable
internal fun NoticesPage(tools: HudTools, settings: NoticeSettings, strings: NarrativeStrings, onChange: (NoticeSettings) -> Unit) {
    val texts = HudPageStrings.of(strings.code)
    Label(texts.noticesHint, color = EditorColors.muted, size = 13)
    VisibilityRow(strings.isShown, settings.isVisible, { onChange(settings.copy(isVisible = it)) }, strings, settings != tools.standard.notices) { onChange(tools.standard.notices) }

    WindowPreview(tools, settings.place, { onChange(settings.copy(place = it)) }) {
        val changes = texts.sampleChanges.zip(listOf(10, -5)) { name, amount -> HudChange(name, amount) }
        if (settings.isVisible) tools.skins.themeOf(settings.skin).Notice(HudNotice(texts.sampleCharacter, changes = changes), settings)
    }

    SkinPicker(tools, settings.skin, strings) { onChange(settings.copy(skin = it)) }
    PlaceFields(settings.place, strings) { onChange(settings.copy(place = it)) }
    NumberSlider(texts.width, settings.width, NoticeSettings.WIDTHS) { onChange(settings.copy(width = it)) }
    NumberSlider(texts.seconds, settings.seconds, NoticeSettings.SECONDS) { onChange(settings.copy(seconds = it)) }
}

private fun sampleEntries(texts: HudPageStrings) = texts.sampleTasks.mapIndexed { i, task -> JournalEntry("$i", task, texts.sampleText) }

/** A preview of a part whose size depends on its skin. */
@Composable
private fun WindowPreview(tools: HudTools, place: HudPlace, onMove: (HudPlace) -> Unit, content: @Composable BoxScope.() -> Unit) {
    var size by remember { mutableStateOf(Size.Zero) }
    HudPreview(tools.map, place, size, onMove) {
        val density = LocalDensity.current.density
        Box(
            Modifier.align(place.anchor.alignment).hudPadding(place).onSizeChanged { size = Size(it.width / density, it.height / density) }, content = content
        )
    }
}
