package com.witerius.kit.engine.narrative

/** Texts of the pages of the inventory and the journal. They are apart from [NarrativeStrings] for the same reason as [ItemStrings]. */
internal class HudPageStrings(
    val inventory: String = "Inventory",
    val inventoryHint: String = "The picture shows the items of this game. In the game there are only those that the player has. Drag the window to move it.",
    val size: String = "Size",
    val columns: String = "Cells in a row",
    val rows: String = "Rows on the screen",
    val cellSize: String = "Size of a cell",
    val sections: String = "Sections",
    val sectionsHint: String = "They come from the top categories of the editor of items. Items of a hidden section are still among all items.",
    val allItems: String = "All items",
    val journal: String = "Journal",
    val journalHint: String = "What the player has to do, what is done and what has happened. Drag the window to move it.",
    val width: String = "Width",
    val height: String = "Height",
    val pages: String = "Pages",
    val tasks: String = "Tasks",
    val done: String = "Done",
    val events: String = "Events",
    val taskList: String = "Tasks on the screen",
    val taskListHint: String = "The nearest tasks are always seen on the field, until there are none. Drag the list to move it.",
    val uniqueColor: String = "Color of unique characters",
    val uniqueColorOfSkin: String = "As in the skin",
    val uniqueColorHint: String = "Those marked \"Unique NPC\" in the list of characters. The color is the same on both maps. They are seen even among a group, but the fog hides them like the others.",
    val oneSkin: String = "The game has only this skin. Others appear here when the developer adds them to the code, see \"How to change the look\" in the README of KiT.",
    val taskCount: String = "How many tasks are seen",
    val notices: String = "Notices",
    val noticesHint: String = "They appear for a few seconds, for example when the attitude of a character to the main character has changed. Drag the notice to move it.",
    val seconds: String = "Seconds on the screen",
    val sampleCharacter: String = "Lumberjack",
    val sampleChanges: List<String> = listOf("Trust", "Respect"),
    val sampleTasks: List<String> = listOf("Find the missing gear", "Talk to the lumberjack", "Look around"),
    val sampleText: String = "What the card of the story says."
) {
    companion object {
        private val English = HudPageStrings()
        private val Russian = HudPageStrings(
            inventory = "Инвентарь",
            inventoryHint = "На картинке предметы этой игры, а в самой игре будут только те, что есть у героя. Окно можно перетащить.",
            size = "Размеры",
            columns = "Ячеек в ряду",
            rows = "Рядов на экране",
            cellSize = "Размер ячейки",
            sections = "Разделы",
            sectionsHint = "Это верхние категории из редактора предметов. Предметы скрытого раздела остаются среди всех.",
            allItems = "Все предметы",
            journal = "Журнал",
            journalHint = "Что нужно сделать, что уже сделано и что произошло. Окно можно перетащить.",
            width = "Ширина",
            height = "Высота",
            pages = "Страницы",
            tasks = "Задания",
            done = "Выполнено",
            events = "События",
            taskList = "Задания на экране",
            taskListHint = "Ближайшие задания всегда видны на поле, пока они есть. Список можно перетащить.",
            uniqueColor = "Цвет уникальных персонажей",
            uniqueColorOfSkin = "Как в скине",
            uniqueColorHint = "Это персонажи с отметкой «Уникальный NPC» в справочнике. Цвет один на обеих картах. Их видно и внутри группы, но туман скрывает их, как остальных.",
            oneSkin = "В игре только этот скин. Другие появятся здесь, когда разработчик добавит их в код, см. «Как изменить внешний вид» в README движка.",
            taskCount = "Сколько заданий видно",
            notices = "Уведомления",
            noticesHint = "Появляются на несколько секунд, например когда изменилось отношение персонажа к герою. Уведомление можно перетащить.",
            seconds = "Сколько секунд видно",
            sampleCharacter = "Лесоруб",
            sampleChanges = listOf("Доверие", "Уважение"),
            sampleTasks = listOf("Найти пропавшую шестерню", "Поговорить с Лесорубом", "Осмотреться"),
            sampleText = "Что написано в карточке сюжета."
        )

        fun of(code: String): HudPageStrings = if (code.substringBefore('-') == "ru") Russian else English
    }
}
