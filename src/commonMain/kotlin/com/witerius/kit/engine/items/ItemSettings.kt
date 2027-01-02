package com.witerius.kit.engine.items

import com.witerius.kit.engine.entities.Flagged
import com.witerius.kit.engine.entities.Flags
import kotlinx.serialization.Serializable

@Serializable
data class ItemText(val name: String = "", val description: String = "")

/** The first of [codes] that has a name gives it. Without names it is [id]. */
private fun Map<String, ItemText>.name(codes: List<String>, id: String) =
    codes.firstNotNullOfOrNull { code -> this[code]?.name?.takeIf { it.isNotBlank() } } ?: id

private fun Map<String, ItemText>.description(codes: List<String>) =
    codes.firstNotNullOfOrNull { code -> this[code]?.description?.takeIf { it.isNotBlank() } }.orEmpty()

/** A kind of items. Kinds make a tree of any depth. */
@Serializable
data class ItemCategory(
    /** It has the same rules as ids of the narrative. */
    val id: String,
    /** By codes of languages. */
    val texts: Map<String, ItemText> = emptyMap(),
    /** The category this one is a variant of. Null for the top ones. */
    val parent: String? = null
) {
    fun name(codes: List<String>): String = texts.name(codes, id)
    fun description(codes: List<String>): String = texts.description(codes)
}

/**
 * Everybody and everything that has all of the [flags], see [Flagged].
 * Rules of items refer to groups, so a new character gets the same rules as soon as it has the flags.
 */
@Serializable
data class ItemGroup(val id: String, val texts: Map<String, ItemText> = emptyMap(), val flags: Set<String>) {
    fun name(codes: List<String>): String = texts.name(codes, id)
    fun description(codes: List<String>): String = texts.description(codes)

    /** A group without flags is empty. */
    operator fun contains(entity: Flagged): Boolean = flags.isNotEmpty() && entity.flags.containsAll(flags)
}

/** Something an item may have a value of, such as weight or damage. */
@Serializable
data class ItemProperty(val id: String, val names: Map<String, String> = emptyMap()) {
    fun name(codes: List<String>): String = codes.firstNotNullOfOrNull { code -> names[code]?.takeIf { it.isNotBlank() } } ?: id
}

/** @param ids of certain characters, items and so on, see [Flagged.entityId] */
@Serializable
data class ItemUsers(val ids: Set<String> = emptySet(), val groups: Set<String> = emptySet()) {
    val isEmpty: Boolean get() = ids.isEmpty() && groups.isEmpty()
}

/**
 * Everything about an item except its name, description and picture. Those are in `catalog.json`, along with characters.
 *
 * @param category null if the author has not chosen it
 * @param isReusable it stays after use
 * @param properties values by ids of [ItemSettings.properties], the same in all languages
 * @param flags what the item itself is, for groups. It always has [Flags.ITEM] too
 * @param allowed who can use it. Everybody if it is empty
 * @param denied who cannot use it
 */
@Serializable
data class ItemDetails(
    val category: String? = null,
    val isReusable: Boolean = false,
    val properties: Map<String, String> = emptyMap(),
    val flags: Set<String> = emptySet(),
    val allowed: ItemUsers = ItemUsers(),
    val denied: ItemUsers = ItemUsers()
) {
    /** Null if there is no such property or it is not a number. */
    fun number(property: String): Float? = properties[property]?.trim()?.replace(',', '.')?.toFloatOrNull()
}

/** An item can be a user of another item, or belong to a group. */
class Item(val id: String, val details: ItemDetails) : Flagged {
    override val entityId: String get() = id
    override val flags: Set<String> = details.flags + Flags.ITEM
}

/**
 * Kinds of items and rules for them, `items.json` of the narrative folder. The author sets them up in the editor.
 *
 * @param categories parents and variants in one list. Those of one parent keep their order
 * @param items by ids from the catalog. An item that is not here has no category and no limits
 */
@Serializable
data class ItemSettings(
    val categories: List<ItemCategory> = emptyList(),
    val groups: List<ItemGroup> = emptyList(),
    val properties: List<ItemProperty> = emptyList(),
    val items: Map<String, ItemDetails> = emptyMap()
) {
    fun category(id: String): ItemCategory? = categories.find { it.id == id }
    fun group(id: String): ItemGroup? = groups.find { it.id == id }
    fun property(id: String): ItemProperty? = properties.find { it.id == id }
    fun details(itemId: String): ItemDetails = items[itemId] ?: ItemDetails()
    fun item(id: String): Item = Item(id, details(id))

    /** Variants of the category [id], or the top categories if it is null. */
    fun variantsOf(id: String?): List<ItemCategory> = categories.filter { it.parent == id }

    /** From the top category to [id] itself. Empty if there is no such category. */
    fun pathOf(id: String?): List<ItemCategory> {
        val path = ArrayDeque<ItemCategory>()
        var next = id?.let(::category)
        while (next != null && next !in path) {
            path.addFirst(next)
            next = next.parent?.let(::category)
        }
        return path
    }

    /** The item is in the category [categoryId] or in one of its variants, however deep. */
    fun isIn(itemId: String, categoryId: String): Boolean = pathOf(details(itemId).category).any { it.id == categoryId }

    /**
     * Whether the rules of the item let [user] use it. What is said about this very user goes before what is said about its groups,
     * and a ban goes before a permission. If anybody at all is allowed, those who are not mentioned cannot use the item.
     */
    fun canUse(itemId: String, user: Flagged): Boolean {
        val [allowed, denied] = details(itemId).let { it.allowed to it.denied }
        fun ItemUsers.hasGroupOf(user: Flagged) = groups.any { group(it)?.contains(user) == true }
        return when {
            user.entityId in denied.ids -> false
            user.entityId in allowed.ids -> true
            denied.hasGroupOf(user) -> false
            else -> allowed.isEmpty || allowed.hasGroupOf(user)
        }
    }

    /** Adds the item or replaces what is known about it. */
    fun with(itemId: String, details: ItemDetails): ItemSettings = copy(items = items + (itemId to details))

    /** Adds the category or replaces the one with the same id. */
    fun with(category: ItemCategory): ItemSettings = copy(categories = categories.replaced(category) { it.id })

    fun with(group: ItemGroup): ItemSettings = copy(groups = groups.replaced(group) { it.id })

    fun with(property: ItemProperty): ItemSettings = copy(properties = properties.replaced(property) { it.id })

    /** The item also leaves the rules of the others. */
    fun withoutItem(id: String): ItemSettings = copy(items = (items - id).mapValues { [_, details] ->
        details.copy(allowed = details.allowed.copy(ids = details.allowed.ids - id), denied = details.denied.copy(ids = details.denied.ids - id))
    })

    /** Deletes the category with all its variants. Their items move to its parent, or stay without a category. */
    fun withoutCategory(id: String): ItemSettings {
        val parent = category(id)?.parent
        val deleted = categories.map { it.id }.filterTo(HashSet()) { other -> pathOf(other).any { it.id == id } }
        return copy(
            categories = categories.filter { it.id !in deleted },
            items = items.mapValues { [_, details] -> if (details.category in deleted) details.copy(category = parent) else details }
        )
    }

    /** An item that only this group could use becomes free for everybody. */
    fun withoutGroup(id: String): ItemSettings = copy(groups = groups.filter { it.id != id }, items = items.mapValues { [_, details] ->
        details.copy(allowed = details.allowed.copy(groups = details.allowed.groups - id), denied = details.denied.copy(groups = details.denied.groups - id))
    })

    fun withoutProperty(id: String): ItemSettings =
        copy(properties = properties.filter { it.id != id }, items = items.mapValues { [_, details] -> details.copy(properties = details.properties - id) })

    /** What is wrong with the settings, or null. */
    fun problem(): String? {
        fun repeated(ids: List<String>) = ids.groupBy { it.lowercase() }.values.find { it.size > 1 }?.first()
        repeated(categories.map { it.id })?.let { return "category \"$it\" is listed twice" }
        repeated(groups.map { it.id })?.let { return "group \"$it\" is listed twice" }
        repeated(properties.map { it.id })?.let { return "property \"$it\" is listed twice" }
        for (category in categories) {
            if (category.parent != null && category(category.parent) == null) return "category \"${category.id}\" is in an unknown one, \"${category.parent}\""
            if (pathOf(category.id).first().parent != null) return "category \"${category.id}\" is inside itself"
        }
        groups.find { it.flags.isEmpty() }?.let { return "group \"${it.id}\" has no flags" }
        for ([id, details] in items) {
            if (details.category != null && category(details.category) == null) return "item \"$id\" has an unknown category \"${details.category}\""
            details.properties.keys.find { property(it) == null }?.let { return "item \"$id\" has an unknown property \"$it\"" }
            (details.allowed.groups + details.denied.groups).find { group(it) == null }?.let { return "item \"$id\" has an unknown group \"$it\"" }
        }
        return null
    }

    companion object {
        /** What the editor begins with if the game has nothing of its own. */
        val Standard = ItemSettings(
            categories = listOf(
                ItemCategory("consumable", texts("Consumables", "Расходники")),
                ItemCategory("part", texts("Parts", "Детали")),
                ItemCategory("quest", texts("Quest items", "Квестовые"))
            ),
            groups = listOf(
                group(Flags.PLAYER, "Main character", "Главный герой", "The one the player controls.", "Тот, кем управляет игрок."),
                group(Flags.NPC, "NPCs", "NPC", "All characters except the main one.", "Все персонажи, кроме главного героя."),
                group(Flags.CREATURE, "Creatures", "Существа", "All characters, the main one too.", "Все персонажи вместе с главным героем."),
                group(Flags.DEVICE, "Devices", "Устройства", "Machines and mechanisms on the map.", "Машины и механизмы на карте."),
                group(Flags.BUILDING, "Buildings", "Строения", "Everything that is built.", "Всё, что построено."),
                group(Flags.OBJECT, "Objects", "Объекты", "Other things on the map, such as trees and stones.", "Остальное на карте: деревья, камни и так далее."),
                group(Flags.ITEM, "Items", "Предметы", "For an item that is used on another item.", "Для предмета, который применяют к другому предмету.")
            )
        )

        private fun group(flag: String, en: String, ru: String, enDescription: String, ruDescription: String) =
            ItemGroup(flag, mapOf("en" to ItemText(en, enDescription), "ru" to ItemText(ru, ruDescription)), setOf(flag))

        private fun texts(en: String, ru: String) = mapOf("en" to ItemText(en), "ru" to ItemText(ru))
    }
}

private inline fun <T> List<T>.replaced(item: T, id: (T) -> String): List<T> =
    if (any { id(it) == id(item) }) map { if (id(it) == id(item)) item else it } else this + item
