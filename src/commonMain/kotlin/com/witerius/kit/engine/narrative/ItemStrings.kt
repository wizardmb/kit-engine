package com.witerius.kit.engine.narrative

/** Texts of the editor of items. They are apart from [NarrativeStrings], because a constructor cannot have more than 255 parameters. */
internal class ItemStrings(
    val allItems: String = "All items",
    val noCategory: String = "No category",
    val category: String = "Category",
    val newCategory: String = "New category",
    val newVariant: String = "Add a variant",
    val standardCategories: String = "Bring back standard categories",
    val deleteCategory: (String, Int, Int) -> String = { name, variants, items ->
        "Delete “$name”?" + (if (variants > 0) " Its variants go too: $variants." else "") + if (items > 0) " Items that move one level up: $items." else ""
    },
    val newItem: String = "Create an item",
    val use: String = "How many times it can be used",
    val singleUse: String = "Single-use",
    val reusable: String = "Reusable",
    val properties: String = "Properties",
    val propertiesHint: String = "What items can have, such as weight or damage. The value is set in the form of an item.",
    val newProperty: String = "New property",
    val valueHint: String = "Values are the same in all languages.",
    val deleteProperty: (String, Int) -> String = { name, items -> "Delete the property “$name”?" + if (items > 0) " Items that will lose it: $items." else "" },
    val groups: String = "Groups and flags",
    val groupsHint: String = "A group is everybody and everything with certain flags. In the code they come from the interface Flagged, which characters, items, buildings and objects implement.",
    val newGroup: String = "New group",
    val deleteGroup: (String, Int) -> String = { name, items ->
        "Delete the group “$name”?" + if (items > 0) " Items with rules about it: $items. The rules go too, and an item that only this group could use becomes free for everybody." else ""
    },
    val flags: String = "Flags",
    val groupFlagsHint: String = "A member needs all of them.",
    val itemFlagsHint: String = "They put the item itself into groups. Every item has the flag “item” anyway.",
    val newFlag: String = "New flag",
    val needsFlags: (String) -> String = { "Needed flags: $it" },
    val members: (String) -> String = { "In the group now: $it" },
    val noMembers: String = "Nobody in the game has these flags yet.",
    val allowed: String = "Who can use it",
    val allowedHint: String = "Empty means everybody. If there is anybody here, the others cannot.",
    val denied: String = "Who cannot use it",
    val deniedHint: String = "A ban is stronger than a permission, but a certain character is stronger than a group.",
    val everybody: String = "Everybody",
    val nobody: String = "nobody",
    val usedBy: (String) -> String = { "Can use it now: $it" },
    val pickUsers: String = "Groups and everybody in the game",
    val group: String = "Group"
) {
    companion object {
        private val English = ItemStrings()

        fun of(code: String): ItemStrings = if (code.substringBefore('-') == "ru") Russian else English

        private val Russian = ItemStrings(
            allItems = "Все предметы",
            noCategory = "Без категории",
            category = "Категория",
            newCategory = "Новая категория",
            newVariant = "Добавить вариант",
            standardCategories = "Вернуть стандартные категории",
            deleteCategory = { name, variants, items ->
                "Удалить «$name»?" + (if (variants > 0) " Вместе с ней удалятся варианты: $variants." else "") +
                    if (items > 0) " Предметы перейдут на уровень выше: $items." else ""
            },
            newItem = "Создать предмет",
            use = "Сколько раз можно использовать",
            singleUse = "Одноразовый",
            reusable = "Многоразовый",
            properties = "Свойства",
            propertiesHint = "Что бывает у предметов, например вес или урон. Значение задаётся в форме предмета.",
            newProperty = "Новое свойство",
            valueHint = "Значения одинаковы для всех языков.",
            deleteProperty = { name, items -> "Удалить свойство «$name»?" + if (items > 0) " Предметов, которые его потеряют: $items." else "" },
            groups = "Группы и флаги",
            groupsHint = "Группа это все, у кого есть нужные флаги. В коде их возвращает интерфейс Flagged, его реализуют персонажи, предметы, строения и объекты.",
            newGroup = "Новая группа",
            deleteGroup = { name, items ->
                "Удалить группу «$name»?" +
                    if (items > 0) " Предметов с ограничениями по ней: $items. Ограничения тоже пропадут, и предмет, доступный только этой группе, смогут использовать все." else ""
            },
            flags = "Флаги",
            groupFlagsHint = "Чтобы попасть в группу, нужны все перечисленные.",
            itemFlagsHint = "По ним в группы попадает сам предмет. Флаг «item» есть у каждого предмета и так.",
            newFlag = "Новый флаг",
            needsFlags = { "Нужные флаги: $it" },
            members = { "Сейчас в группе: $it" },
            noMembers = "В игре пока ни у кого нет таких флагов.",
            allowed = "Кто может использовать",
            allowedHint = "Пусто значит все. Если здесь кто-то есть, остальные не могут.",
            denied = "Кто не может использовать",
            deniedHint = "Запрет сильнее разрешения, но конкретный персонаж важнее группы.",
            everybody = "Все",
            nobody = "никто",
            usedBy = { "Сейчас могут использовать: $it" },
            pickUsers = "Группы и все, кто есть в игре",
            group = "Группа"
        )
    }
}
