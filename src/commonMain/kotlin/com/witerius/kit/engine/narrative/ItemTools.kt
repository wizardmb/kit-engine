package com.witerius.kit.engine.narrative

import com.witerius.kit.engine.entities.Flagged
import com.witerius.kit.engine.items.ItemSettings

/**
 * Somebody or something in the game that can use items: a character, a device, a building, a tree.
 *
 * @param name shown in the editor until the catalog has an entry with this id
 * @param flags the same that the game returns for it later, so that the editor shows who is in a group
 */
class ItemTarget(override val entityId: String, val name: String, override val flags: Set<String>) : Flagged

/**
 * What the game tells the editor of items. Without it the editor works too, but does not know who is in the game.
 * Settings are saved to `items.json`, see [NarrativeStore.loadItems].
 *
 * @param standard items until the author changes them. Its categories can be brought back later
 * @param targets everybody and everything that items may be limited to
 * @param hasMap the game shows items on its map, see [com.witerius.kit.engine.items.MapItems]. Then the author can put them there
 */
class ItemTools(val standard: ItemSettings = ItemSettings.Standard, val targets: List<ItemTarget> = emptyList(), val hasMap: Boolean = false)
