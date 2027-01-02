package com.witerius.kit.engine.hud

import com.witerius.kit.engine.items.ItemCategory
import com.witerius.kit.engine.items.ItemDetails
import com.witerius.kit.engine.items.ItemSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InventoryTest {
    private val rules = ItemSettings.Standard.with(ItemCategory("gears", parent = "part")).with(ItemCategory("large", parent = "gears"))
        .with("wheel", ItemDetails("large")).with("spring", ItemDetails("part")).with("oil", ItemDetails("consumable"))

    private fun inventory(settings: InventorySettings = InventorySettings()) = InventoryState(settings).apply {
        sections = rules.inventorySections(listOf("en"))
        items = listOf("wheel", "spring", "oil", "unknown").map { rules.inventoryItem(it, it, 1, "", null, listOf("en")) }
    }

    private fun InventoryState.names() = visibleItems.map { it.id }
    private fun InventoryState.open(row: Int, id: String) = open(row, rows[row].first { it.id == id })

    @Test
    fun sectionShowsItemsOfAllItsVariants() {
        val inventory = inventory()
        assertEquals(listOf("wheel", "spring", "oil", "unknown"), inventory.names())
        assertEquals(1, inventory.rows.size)
        inventory.open(0, "part")
        assertEquals(listOf("wheel", "spring"), inventory.names())
        inventory.open(1, "gears")
        inventory.open(2, "large")
        assertEquals(listOf("wheel"), inventory.names())
        assertEquals(3, inventory.rows.size)
        inventory.open(1, null)
        assertEquals(listOf("wheel", "spring"), inventory.names())
        assertTrue(inventory.isWhole(1) && !inventory.isWhole(0))
        inventory.open(0, "consumable")
        assertEquals(listOf("oil"), inventory.names())
    }

    @Test
    fun hiddenSectionHasNoTabButItsItemsAreAmongAll() {
        val inventory = inventory()
        inventory.open(0, "part")
        inventory.change(InventorySettings(hiddenSections = setOf("part")))
        assertEquals(listOf("consumable", "quest"), inventory.rows.single().map { it.id })
        assertEquals(4, inventory.names().size)
    }

    @Test
    fun selectionGoesAwayWithTheItem() {
        val inventory = inventory()
        inventory.select(inventory.items[2])
        assertEquals("oil", inventory.selected?.id)
        inventory.items = inventory.items.take(2)
        assertNull(inventory.selected)
    }

    @Test
    fun journalOpensOnlyPagesThatItHas() {
        val journal = JournalState(JournalSettings(pages = listOf(JournalPage.EVENTS)))
        journal.open(JournalPage.DONE)
        assertEquals(JournalPage.EVENTS, journal.page)
    }

    @Test
    fun wrongSettingsAreNoticed() {
        assertNull(HudSettings().problem())
        assertTrue("inventory" in HudSettings(inventory = InventorySettings(columns = 0)).problem()!!)
        assertTrue("journal" in HudSettings(journal = JournalSettings(pages = emptyList())).problem()!!)
        assertTrue("tasks" in HudSettings(tasks = TaskListSettings(count = 0)).problem()!!)
    }
}
