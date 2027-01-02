package com.witerius.kit.engine.hud

/** Texts of the interface. [code] is the language they are in. A game with other languages makes its own, see [HudState.strings]. */
class HudStrings(
    val code: String = "en",
    val map: String = "Map",
    val close: String = "Close",
    val inventory: String = "Inventory",
    val allItems: String = "All",
    val pickItem: String = "Pick an item to see what it is.",
    val noItems: String = "Nothing here yet.",
    val journal: String = "Journal",
    val tasks: String = "Tasks",
    val done: String = "Done",
    val events: String = "Events",
    val noEntries: String = "Nothing here yet.",
    /** What the game says about the place where the player is. */
    val youAreHere: (place: String) -> String = { "You are here: $it" }
) {
    fun nameOf(page: JournalPage): String = when (page) {
        JournalPage.TASKS -> tasks
        JournalPage.DONE -> done
        JournalPage.EVENTS -> events
    }

    companion object {
        private val English = HudStrings()
        private val Russian = HudStrings(
            code = "ru",
            map = "Карта",
            close = "Закрыть",
            inventory = "Инвентарь",
            allItems = "Все",
            pickItem = "Выберите предмет, чтобы узнать о нём.",
            noItems = "Здесь пока ничего нет.",
            journal = "Журнал",
            tasks = "Задания",
            done = "Выполнено",
            events = "События",
            noEntries = "Здесь пока ничего нет.",
            youAreHere = { "Вы здесь: $it" }
        )

        /** In English for all languages other than Russian. */
        fun of(language: String): HudStrings = if (language.substringBefore('-') == "ru") Russian else English
    }
}
