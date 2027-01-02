package com.witerius.kit.engine.items

import com.witerius.kit.engine.entities.Flagged
import com.witerius.kit.engine.entities.Flags
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ItemSettingsTest {
    private class Entity(override val entityId: String, vararg flags: String) : Flagged {
        override val flags = flags.toSet()
    }

    private val player = Entity("player", Flags.PLAYER, Flags.CREATURE)
    private val rhino = Entity("npc_rhino", Flags.NPC, Flags.CREATURE)
    private val ant = Entity("npc_ant", Flags.NPC, Flags.CREATURE, "insect")
    private val furnace = Entity("furnace", Flags.DEVICE)

    private fun usersOf(details: ItemDetails): List<String> {
        val settings = ItemSettings.Standard.with("x", details)
        return listOf(player, rhino, ant, furnace).filter { settings.canUse("x", it) }.map { it.entityId }
    }

    @Test
    fun rulesTellWhoCanUseAnItem() {
        assertEquals(listOf("player", "npc_rhino", "npc_ant", "furnace"), usersOf(ItemDetails()))
        assertEquals(listOf("player", "furnace"), usersOf(ItemDetails(denied = ItemUsers(groups = setOf(Flags.NPC)))))
        assertEquals(listOf("player"), usersOf(ItemDetails(allowed = ItemUsers(groups = setOf(Flags.PLAYER)))))
        assertEquals(listOf("player", "npc_ant"), usersOf(ItemDetails(allowed = ItemUsers(groups = setOf(Flags.CREATURE)), denied = ItemUsers(ids = setOf("npc_rhino")))))
        assertEquals(
            listOf("npc_rhino", "furnace"),
            usersOf(ItemDetails(allowed = ItemUsers(setOf("npc_rhino"), setOf(Flags.DEVICE)), denied = ItemUsers(groups = setOf(Flags.NPC)))),
            "a certain character goes before its group"
        )
        assertEquals(emptyList(), usersOf(ItemDetails(allowed = ItemUsers(setOf("player")), denied = ItemUsers(setOf("player")))), "a ban goes before a permission")
    }

    @Test
    fun groupNeedsAllItsFlags() {
        val insects = ItemGroup("insects", flags = setOf(Flags.NPC, "insect"))
        assertTrue(ant in insects)
        assertFalse(rhino in insects)
        assertFalse(ant in ItemGroup("empty", flags = emptySet()))
    }

    @Test
    fun itemsBelongToGroupsToo() {
        val settings = ItemSettings.Standard.with("battery", ItemDetails(flags = setOf("power")))
        assertEquals(setOf("power", Flags.ITEM), settings.item("battery").flags)
        assertTrue(settings.item("battery") in assertNotNull(settings.group(Flags.ITEM)))
    }

    /** Consumables, food, drinks, juice, and so on for [depth] levels. */
    private fun deep(depth: Int) = (1..depth).fold(ItemSettings.Standard) { settings, level ->
        settings.with(ItemCategory("level$level", parent = if (level == 1) "consumable" else "level${level - 1}"))
    }

    @Test
    fun categoriesHaveAnyDepth() {
        val settings = deep(50).with("juice", ItemDetails("level50"))
        assertNull(settings.problem())
        assertEquals(51, settings.pathOf("level50").size)
        assertEquals("consumable", settings.pathOf("level50").first().id)
        assertTrue(settings.isIn("juice", "consumable"))
        assertTrue(settings.isIn("juice", "level7"))
        assertFalse(settings.isIn("juice", "quest"))
        assertEquals(listOf("consumable", "part", "quest"), settings.variantsOf(null).map { it.id })
    }

    @Test
    fun deletedThingsLeaveNoTraces() {
        val settings = deep(4).with(ItemProperty("weight")).with("juice", ItemDetails("level4", properties = mapOf("weight" to "1,5"), denied = ItemUsers(setOf("cup"), setOf(Flags.NPC))))
        assertEquals(1.5f, settings.details("juice").number("weight"))

        val withoutVariant = settings.withoutCategory("level2")
        assertEquals("level1", withoutVariant.details("juice").category)
        assertNull(withoutVariant.category("level4"))
        assertNull(settings.withoutCategory("consumable").details("juice").category)

        for (changed in listOf(withoutVariant, settings.withoutCategory("consumable"), settings.withoutGroup(Flags.NPC), settings.withoutProperty("weight"), settings.withoutItem("cup")))
            assertNull(changed.problem())
        assertTrue(settings.withoutItem("cup").withoutGroup(Flags.NPC).details("juice").denied.isEmpty)
    }

    @Test
    fun brokenSettingsAreFound() {
        val standard = ItemSettings.Standard
        assertNull(standard.problem())
        assertNotNull(standard.copy(categories = standard.categories + standard.categories[0]).problem())
        assertNotNull(standard.with(ItemCategory("lost", parent = "nowhere")).problem())
        assertNotNull(standard.with(ItemCategory("a", parent = "b")).with(ItemCategory("b", parent = "a")).problem())
        assertNotNull(standard.with(ItemCategory("a", parent = "a")).problem())
        assertNotNull(standard.with(ItemGroup("all", flags = emptySet())).problem())
        assertNotNull(standard.with("x", ItemDetails("nowhere")).problem())
        assertNotNull(standard.with("x", ItemDetails(properties = mapOf("weight" to "1"))).problem())
        assertNotNull(standard.with("x", ItemDetails(allowed = ItemUsers(groups = setOf("nobody")))).problem())
    }
}
