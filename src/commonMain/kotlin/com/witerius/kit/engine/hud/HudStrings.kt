package com.witerius.kit.engine.hud

/** Texts of the interface. [code] is the language they are in. A game with other languages makes its own, see [HudState.strings]. */
class HudStrings(
    val code: String = "en",
    val map: String = "Map",
    val close: String = "Close",
    /** What the game says about the place where the player is. */
    val youAreHere: (place: String) -> String = { "You are here: $it" }
) {
    companion object {
        private val English = HudStrings()
        private val Russian = HudStrings(
            code = "ru",
            map = "Карта",
            close = "Закрыть",
            youAreHere = { "Вы здесь: $it" }
        )

        /** In English for all languages other than Russian. */
        fun of(language: String): HudStrings = if (language.substringBefore('-') == "ru") Russian else English
    }
}
