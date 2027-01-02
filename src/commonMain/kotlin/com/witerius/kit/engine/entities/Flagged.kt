package com.witerius.kit.engine.entities

/**
 * Anything that rules can tell apart: a character, an item, a building, a device, a tree.
 * Groups of the item editor consist of those who have the flags of the group, see [com.witerius.kit.engine.items.ItemGroup].
 * ```
 * class Furnace : Flagged {
 *     override val entityId = "furnace"
 *     override val flags = setOf(Flags.DEVICE, "hot")
 * }
 * ```
 */
interface Flagged {
    /** Which one it is, for rules about this very one. All of the same kind usually share it. For a character or an item it is the id from the editor. */
    val entityId: String

    /** What it is. Besides [Flags] a game may have flags of its own. */
    val flags: Set<String>
}

/** Flags of the standard groups. */
object Flags {
    /** The main character. */
    const val PLAYER = "player"
    /** A character that the player does not control. */
    const val NPC = "npc"
    /** Any character, the main one too. */
    const val CREATURE = "creature"
    const val DEVICE = "device"
    const val BUILDING = "building"
    /** A thing on the map that is none of the above, such as a tree or a stone. */
    const val OBJECT = "object"
    const val ITEM = "item"
}
