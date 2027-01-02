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
    val propertiesHint: String = "What can be given to items, such as weight or damage. The value itself, such as 5, is set in the form of an item.",
    val newProperty: String = "New property",
    val valueHint: String = "Values of properties are the same in all languages.",
    val deleteProperty: (String, Int) -> String = { name, items -> "Delete the property “$name”?" + if (items > 0) " Items that will lose it: $items." else "" },
    val groups: String = "Groups and flags",
    val groupsHint: String = "A group is everybody with the needed flags, so that they are not picked one by one. The developer sets flags in the code with the interface Flagged. It suits characters, items, buildings, devices and objects.",
    val newGroup: String = "New group",
    val deleteGroup: (String, Int) -> String = { name, items ->
        "Delete the group “$name”?" + if (items > 0) " Items with rules about it: $items. The rules go too, and an item that only this group could use becomes free for everybody." else ""
    },
    val flags: String = "Flags",
    val groupFlagsHint: String = "Only those who have all of these flags at once are in the group. For example, the flags npc and flying leave only NPCs that fly.",
    val itemFlagsHint: String = "They matter when other items are used on this one. For example, if oil is allowed for a group with the flag metal, a gear with this flag will do. Every item has the flag item, there is no need to add it.",
    val newFlag: String = "New flag",
    val needsFlags: (String) -> String = { "Needed flags: $it" },
    val members: (String) -> String = { "In the group now: $it" },
    val noMembers: String = "There is nobody with such flags in the game yet.",
    val allowed: String = "Who can use it",
    val allowedHint: String = "If nobody is added, everybody can use it. Otherwise only those who are in the list can.",
    val denied: String = "Who cannot use it",
    val deniedHint: String = "If somebody is in an allowed group and in a banned one, the ban wins. If they are added by name and not as a group, the rule about them wins.",
    val everybody: String = "Everybody",
    val nobody: String = "nobody who is in the game",
    val unknownUsers: String = "It is unknown who fits: the game has not told the editor who is in it. The developer passes the list in ItemTools.",
    val usedBy: (String) -> String = { "Can use it now: $it" },
    val pickUsers: String = "Groups and everybody in the game",
    val group: String = "Group",
    val places: String = "Where it lies on the map",
    val placesHint: String = "In tiles: X to the right, Y down, the middle of the map is 0, 0. The main character picks the item up by walking over it, once in every place. A hidden one is not seen: the main character finds it by searching the thing it lies in, so put it into a heap or another thing. A card that waits for it has the event id:",
    val hidden: String = "Hidden",
    val found: String = "The main character found it"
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
            propertiesHint = "Что можно добавить предметам, например вес или урон. Само значение, например 5, задаётся в форме предмета.",
            newProperty = "Новое свойство",
            valueHint = "Значения свойств одинаковы для всех языков.",
            deleteProperty = { name, items -> "Удалить свойство «$name»?" + if (items > 0) " Предметов, которые его потеряют: $items." else "" },
            groups = "Группы и флаги",
            groupsHint = "В группу входят все, у кого есть нужные флаги, чтобы не выбирать каждого отдельно. Флаги задаёт разработчик в коде через интерфейс Flagged. Он подходит персонажам, предметам, строениям, устройствам и объектам.",
            newGroup = "Новая группа",
            deleteGroup = { name, items ->
                "Удалить группу «$name»?" +
                    if (items > 0) " Предметов с ограничениями по ней: $items. Ограничения тоже пропадут, и предмет, доступный только этой группе, смогут использовать все." else ""
            },
            flags = "Флаги",
            groupFlagsHint = "В группу входят только те, у кого есть все эти флаги сразу. Например, с флагами npc и flying в ней будут только летающие NPC.",
            itemFlagsHint = "Нужны, если к этому предмету применяют другие. Например, масло разрешено группе с флагом metal, тогда подойдёт шестерёнка с таким флагом. Флаг item есть у каждого предмета, добавлять его не нужно.",
            newFlag = "Новый флаг",
            needsFlags = { "Нужные флаги: $it" },
            members = { "Сейчас в группе: $it" },
            noMembers = "В игре пока нет никого с такими флагами.",
            allowed = "Кто может использовать",
            allowedHint = "Если никого не добавить, использовать могут все. Если добавить, то только те, кто в списке.",
            denied = "Кто не может использовать",
            deniedHint = "Если кто-то входит и в разрешённую группу, и в запрещённую, действует запрет. Если он добавлен сам, а не через группу, действует правило для него.",
            everybody = "Все",
            nobody = "никто из тех, кто есть в игре",
            unknownUsers = "Неизвестно, кто подходит: игра не сообщила редактору, кто в ней есть. Список передаёт разработчик в ItemTools.",
            usedBy = { "Сейчас могут использовать: $it" },
            pickUsers = "Группы и все, кто есть в игре",
            group = "Группа",
            places = "Где лежит на карте",
            placesHint = "В клетках: X вправо, Y вниз, середина карты это 0, 0. Герой подбирает предмет, когда проходит по нему, в каждом месте один раз. Спрятанный не виден: герой найдёт его, когда обыщет то, в чём он лежит, поэтому кладите его в кучу или другой предмет. Id события для карточки, которая его ждёт:",
            hidden = "Спрятан",
            found = "Герой нашёл предмет"
        )
    }
}
