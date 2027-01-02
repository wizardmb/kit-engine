package com.witerius.kit.engine.hud

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.witerius.kit.engine.controls.blocksField

/** Colors of the interface. A theme changes only those it needs. */
data class HudColors(
    /** Of windows. */
    val background: Color = Color(0xF01B1C22),
    /** Borders of windows and of their parts. */
    val line: Color = Color(0xFF5A5D6B),
    val title: Color = Color.White,
    val text: Color = Color(0xFFE6E7EC),
    /** Less important text. */
    val muted: Color = Color(0xFFA3A8BA),
    /** Cells, tabs and records, on the background of a window. */
    val cell: Color = Color(0xFF2A2C35),
    /** What is chosen. */
    val accent: Color = Color(0xFFFFC857),
    /** Text on the accent. */
    val onAccent: Color = Color(0xFF15161C),
    /** The player on maps. */
    val player: Color = Color.White,
    /** Other characters on maps. */
    val character: Color = Color(0xFFFFC857),
    /** Unique characters on maps, unless the author has chosen another color in the editor. */
    val unique: Color = Color(0xFFFF4FD8),
    /** Around dots on maps, so that they are seen on any ground. */
    val outline: Color = Color(0xFF15161C),
    /** Covers the ground on the minimap, usually half-transparent, so that dots stand out. */
    val mapShade: Color = Color.Transparent,
    /** A value that has become less. One that has grown has the color of the [accent]. */
    val loss: Color = Color(0xFFFF8A7A)
)

/**
 * How the interface looks. This one is plain: it shows what is needed and adds no decorations.
 *
 * A game extends it and overrides only what has to look different, for example the frame of the minimap:
 * ```
 * object WoodenTheme : HudTheme() {
 *     override val colors = HudColors(player = Color.Red)
 *
 *     @Composable
 *     override fun Minimap(map: MinimapState) = Box(Modifier.background(Color(0xFF6B4A2B)).padding(8.dp)) {
 *         MinimapView(map, colors, Modifier.size(map.settings.size.dp))
 *     }
 * }
 * ```
 * Then it gives the theme a name in a [HudSkin], and the author can choose it in the editor.
 */
open class HudTheme {
    open val colors: HudColors = HudColors()
    open val titleStyle: TextStyle = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    open val textStyle: TextStyle = TextStyle(fontSize = 15.sp)

    /** From the edge of a window to what is in it. */
    open val windowPadding: Dp = 16.dp

    /** The frame of every large window: the map, the inventory and the journal. The size of the window is set by [modifier]. */
    @Composable
    open fun Window(title: String, strings: HudStrings, onClose: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) = Column(
        modifier.background(colors.background).border(1.dp, colors.line).padding(windowPadding), Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText(title, Modifier.weight(1f), titleStyle.copy(colors.title))
            CloseButton(strings, onClose)
        }
        content()
    }

    @Composable
    open fun CloseButton(strings: HudStrings, onClose: () -> Unit) = Canvas(
        // The keyboard has to stay with the field.
        Modifier.size(28.dp).focusProperties { canFocus = false }.clickable(onClick = onClose).semantics { contentDescription = strings.close }
    ) {
        val arm = 7.dp.toPx()
        for (side in listOf(-1f, 1f)) drawLine(colors.text, center - Offset(arm, side * arm), center + Offset(arm, side * arm), 2.dp.toPx())
    }

    /** The map, see [MinimapView], with everything around it. It is put in its place by [HudMinimap]. */
    @Composable
    open fun Minimap(map: MinimapState) = MinimapView(map, colors, Modifier.size(map.settings.size.dp))

    /** The map of the planet, see [WorldMapView]. It has to fill all the room it gets. */
    @Composable
    open fun WorldMap(map: WorldMapState, strings: HudStrings, onClose: () -> Unit) = Window(strings.map, strings, onClose, Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { WorldMapView(map, colors, Modifier.fillMaxSize()) }
            val pointed = map.pointed?.takeIf { map.source.fog?.isExplored(it) != false }?.let { map.source.nameOf(it, strings.code) }.orEmpty()
            val here = map.source.nameOf(map.player, strings.code)
            BasicText(
                pointed.ifEmpty { if (here.isEmpty()) "" else strings.youAreHere(here) }, style = textStyle.copy(colors.muted),
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }

    /** Everything about the inventory: tabs, cells from [InventoryGrid] and the item that is selected. */
    @Composable
    open fun Inventory(inventory: InventoryState, strings: HudStrings, onClose: () -> Unit) =
        Window(strings.inventory, strings, onClose, Modifier.width(inventory.settings.gridWidth + windowPadding * 2)) {
            val hasAll = inventory.settings.hasAll
            for ([depth, row] in inventory.rows.withIndex()) Tabs {
                // Without this tab there would be no way back to items of the section itself.
                if (hasAll || depth > 0) Tab(strings.allItems, inventory.isWhole(depth)) { inventory.open(depth, null) }
                for (section in row) Tab(section.name, inventory.isOpen(section)) { inventory.open(depth, section) }
            }
            InventoryGrid(inventory) { item ->
                Cell(item, item != null && item === inventory.selected, Modifier.size(inventory.settings.cellSize.dp)) { item?.let(inventory::select) }
            }
            ItemDetails(inventory.selected, if (inventory.visibleItems.isEmpty()) strings.noItems else strings.pickItem)
        }

    /** One cell of the inventory. @param item null if the cell is empty */
    @Composable
    open fun Cell(item: InventoryItem?, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) = Box(
        modifier.background(colors.cell).border(if (isSelected) 2.dp else 1.dp, if (isSelected) colors.accent else colors.line)
            .focusProperties { canFocus = false }.clickable(item != null, onClick = onClick)
    ) {
        if (item == null) return@Box
        if (item.picture != null) Image(item.picture, item.name, Modifier.fillMaxSize().padding(6.dp))
        else BasicText(
            item.name, Modifier.align(Alignment.Center).padding(4.dp), textStyle.copy(colors.text, 11.sp, textAlign = TextAlign.Center),
            maxLines = 3, overflow = TextOverflow.Ellipsis
        )
        if (item.amount > 1) BasicText(
            "${item.amount}", Modifier.align(Alignment.BottomEnd).padding(3.dp).background(colors.background).padding(horizontal = 4.dp),
            textStyle.copy(colors.text, 12.sp)
        )
    }

    /** What is known about the selected item. Its height is the same for all items, so that the window does not jump. @param hint shown if it is null */
    @Composable
    open fun ItemDetails(item: InventoryItem?, hint: String) = Column(Modifier.fillMaxWidth().height(112.dp), Arrangement.spacedBy(4.dp)) {
        if (item == null) {
            BasicText(hint, style = textStyle.copy(colors.muted))
            return@Column
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            BasicText(item.name, Modifier.weight(1f), textStyle.copy(colors.title, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            for (action in item.actions) Tab(action.name, false, action.perform)
        }
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
            if (item.description.isNotBlank()) BasicText(item.description, style = textStyle.copy(colors.text))
            if (item.details.isNotEmpty()) BasicText(item.details.joinToString("   "), style = textStyle.copy(colors.muted))
        }
    }

    /** A row of [Tab]. */
    @Composable
    open fun Tabs(content: @Composable () -> Unit) = FlowRow(
        Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)
    ) { content() }

    @Composable
    open fun Tab(name: String, isOpen: Boolean, onClick: () -> Unit) = BasicText(
        name,
        Modifier.background(if (isOpen) colors.accent else colors.cell).border(1.dp, colors.line)
            .focusProperties { canFocus = false }.clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        textStyle.copy(if (isOpen) colors.onAccent else colors.text), maxLines = 1
    )

    @Composable
    open fun Journal(journal: JournalState, strings: HudStrings, onClose: () -> Unit) =
        Window(strings.journal, strings, onClose, Modifier.size(journal.settings.width.dp, journal.settings.height.dp)) {
            if (journal.settings.pages.size > 1) Tabs {
                for (page in journal.settings.pages) Tab(strings.nameOf(page), page == journal.page) { journal.open(page) }
            }
            val entries = journal.entries
            if (entries.isEmpty()) BasicText(strings.noEntries, style = textStyle.copy(colors.muted))
            // Another page begins from its top.
            else key(journal.page) {
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(entries, { it.id }) { Entry(it, journal.page) }
                }
            }
        }

    /** One record of the journal. */
    @Composable
    open fun Entry(entry: JournalEntry, page: JournalPage) = Column(
        Modifier.fillMaxWidth().background(colors.cell).padding(horizontal = 12.dp, vertical = 9.dp), Arrangement.spacedBy(4.dp)
    ) {
        if (entry.title.isNotBlank() || entry.note.isNotBlank()) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            BasicText(entry.title, Modifier.weight(1f), textStyle.copy(colors.title, fontWeight = FontWeight.SemiBold))
            if (entry.note.isNotBlank()) BasicText(entry.note, style = textStyle.copy(colors.muted, 12.sp))
        }
        if (entry.text.isNotBlank()) BasicText(entry.text, style = textStyle.copy(colors.text))
    }

    /** The tasks that are always on the screen. There is at least one. */
    @Composable
    open fun TaskList(tasks: List<JournalEntry>, settings: TaskListSettings, strings: HudStrings) = Column(
        Modifier.width(settings.width.dp).blocksField().background(colors.background).border(1.dp, colors.line).padding(14.dp), Arrangement.spacedBy(6.dp)
    ) {
        BasicText(strings.tasks, style = textStyle.copy(colors.title, fontWeight = FontWeight.SemiBold))
        for (task in tasks.take(settings.count)) BasicText("• ${task.title}", style = textStyle.copy(colors.text))
        if (tasks.size > settings.count) BasicText("+${tasks.size - settings.count}", style = textStyle.copy(colors.muted))
    }

    /** One message, see [NoticesState]. */
    @Composable
    open fun Notice(notice: HudNotice, settings: NoticeSettings) = Column(
        Modifier.width(settings.width.dp).background(colors.background).border(1.dp, colors.line).padding(horizontal = 14.dp, vertical = 10.dp),
        Arrangement.spacedBy(4.dp)
    ) { NoticeContent(notice) }

    /** What the message says, without a frame around it. */
    @Composable
    protected fun NoticeContent(notice: HudNotice) {
        if (notice.title.isNotBlank()) BasicText(notice.title, style = textStyle.copy(colors.title, fontWeight = FontWeight.SemiBold))
        if (notice.text.isNotBlank()) BasicText(notice.text, style = textStyle.copy(colors.text))
        for (change in notice.changes) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            BasicText(change.name, Modifier.weight(1f), textStyle.copy(colors.text))
            BasicText(change.amountText, style = textStyle.copy(if (change.amount < 0) colors.loss else colors.accent, fontWeight = FontWeight.SemiBold))
        }
    }
}

/**
 * A theme that the author can choose in the editor.
 *
 * @param id must not change later, because `hud.json` refers to it
 * @param name shown in the editor
 */
class HudSkin(val id: String, val name: String, val theme: HudTheme) {
    companion object {
        /** Id of the look without decorations. */
        const val PLAIN = "plain"
    }
}
