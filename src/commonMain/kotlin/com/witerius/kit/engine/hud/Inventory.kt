package com.witerius.kit.engine.hud

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.witerius.kit.engine.items.ItemSettings

/** A tab of the inventory. Its [variants] are tabs of their own, one row lower. */
class InventorySection(val id: String, val name: String, val variants: List<InventorySection> = emptyList())

/** What the player can do with an item. */
class InventoryAction(val name: String, val perform: () -> Unit)

/**
 * Items of one kind in a cell.
 *
 * @param picture null while it loads or if there is none. Then the cell shows the name
 * @param details lines under the description, such as weight or damage
 * @param sections ids of the sections the item is in: its category and everything above it
 */
class InventoryItem(
    val id: String,
    val name: String,
    val amount: Int = 1,
    val description: String = "",
    val picture: ImageBitmap? = null,
    val details: List<String> = emptyList(),
    val sections: List<String> = emptyList(),
    val actions: List<InventoryAction> = emptyList()
)

/** Categories from the editor of items as sections, with names in the first language of [codes] that has them. */
fun ItemSettings.inventorySections(codes: List<String>): List<InventorySection> {
    fun under(parent: String?): List<InventorySection> = variantsOf(parent).map { InventorySection(it.id, it.name(codes), under(it.id)) }
    return under(null)
}

/** An item with the category and the properties from the editor of items. */
fun ItemSettings.inventoryItem(
    id: String, name: String, amount: Int, description: String, picture: ImageBitmap?, codes: List<String>, actions: List<InventoryAction> = emptyList()
): InventoryItem {
    val details = details(id)
    val lines = details.properties.mapNotNull { [property, value] -> property(property)?.let { "${it.name(codes)}: $value" } }
    return InventoryItem(id, name, amount, description, picture, lines, pathOf(details.category).map { it.id }, actions)
}

/** What the player has. The game puts it into [items] and [sections] and changes them at any time. */
class InventoryState(settings: InventorySettings) {
    var settings by mutableStateOf(settings)
        private set

    var items by mutableStateOf(emptyList<InventoryItem>())

    /** All sections of the game. Those that the author has hidden are not in [rows]. */
    var sections by mutableStateOf(emptyList<InventorySection>())

    /** Ids of the chosen section and of everything above it. Empty if all items are shown. */
    private var path by mutableStateOf(emptyList<String>())
    private var selectedId by mutableStateOf<String?>(null)

    /** The top sections, then variants of the chosen one, and so on. */
    val rows: List<List<InventorySection>> by derivedStateOf {
        buildList {
            var row = this@InventoryState.sections.filter { it.id !in this@InventoryState.settings.hiddenSections }
            var depth = 0
            while (row.isNotEmpty()) {
                add(row)
                row = row.find { it.id == path.getOrNull(depth) }?.variants.orEmpty()
                depth++
            }
        }
    }

    /** The chosen section in each of the [rows]. It may be shorter than they are. */
    private val openPath by derivedStateOf { rows.withIndex().mapNotNull { [depth, row] -> row.find { it.id == path.getOrNull(depth) }?.id } }

    val visibleItems: List<InventoryItem> by derivedStateOf { openPath.lastOrNull()?.let { id -> items.filter { id in it.sections } } ?: items }

    /** Null if nothing is selected or the item is gone. */
    val selected: InventoryItem? get() = visibleItems.find { it.id == selectedId }

    fun change(settings: InventorySettings) {
        this.settings = settings
    }

    fun isOpen(section: InventorySection): Boolean = section.id in openPath

    /** Nothing is chosen in the row, so everything from the row above is shown. */
    fun isWhole(row: Int): Boolean = openPath.size <= row

    /** @param section null for everything in the row */
    fun open(row: Int, section: InventorySection?) {
        path = openPath.take(row) + listOfNotNull(section?.id)
    }

    /** A second click takes the selection away. */
    fun select(item: InventoryItem) {
        selectedId = item.id.takeIf { it != selectedId }
    }
}

/** The inventory in its place. */
@Composable
fun BoxScope.HudInventory(inventory: InventoryState, theme: HudTheme, strings: HudStrings, onClose: () -> Unit) =
    HudWindowPlace(inventory.settings.place) { theme.Inventory(inventory, strings, onClose) }

/** Distance between cells. */
internal val CELL_GAP = 6.dp

/** Width of the cells of the inventory with the gaps between them. */
val InventorySettings.gridWidth: Dp get() = (cellSize * columns).dp + CELL_GAP * (columns - 1)

/** Only the cells. They scroll if there are more items than they can hold. */
@Composable
fun InventoryGrid(inventory: InventoryState, modifier: Modifier = Modifier, cell: @Composable (item: InventoryItem?) -> Unit) {
    val settings = inventory.settings
    val items = inventory.visibleItems
    // Whole rows, so that the last one has no hole at the end.
    val count = maxOf(settings.rows, (items.size + settings.columns - 1) / settings.columns) * settings.columns
    // Cells and gaps are whole pixels, and on a small preview that makes them noticeably larger together.
    val height = with(LocalDensity.current) { (settings.cellSize.dp.roundToPx() * settings.rows + CELL_GAP.roundToPx() * (settings.rows - 1)).toDp() }
    LazyVerticalGrid(
        GridCells.Fixed(settings.columns),
        modifier.width(settings.gridWidth).height(height),
        horizontalArrangement = Arrangement.spacedBy(CELL_GAP), verticalArrangement = Arrangement.spacedBy(CELL_GAP)
    ) {
        items(count, key = { items.getOrNull(it)?.id ?: it }) { cell(items.getOrNull(it)) }
    }
}
