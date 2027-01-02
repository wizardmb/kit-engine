package com.witerius.kit.engine.world

import kotlinx.serialization.Serializable

/**
 * One level of difficulty. What it does is up to the game: parameters of the level go here as more properties.
 * They need default values, so that files written before them can still be read.
 */
@Serializable
data class DifficultyLevel(
    /** The choice of the player is kept under this id. It has the same rules as ids of the narrative. */
    val id: String,
    /** By codes of languages. */
    val names: Map<String, String> = emptyMap()
) {
    /** The first of [codes] that has a name gives it, then any other language. Without names it is the id. */
    fun name(codes: List<String>): String = (codes.map { names[it] } + names.values).firstOrNull { !it.isNullOrBlank() } ?: id
}

/**
 * What levels of difficulty the player chooses from, `difficulty.json` of the narrative folder. The author sets them up in the editor.
 *
 * @param isEnabled if false, the game has no difficulty and no choice of it. The levels stay in the file
 * @param levels in the order the player sees them, at least [MIN_LEVELS]
 * @param default id of the level for those who have not chosen any
 */
@Serializable
data class DifficultySettings(
    val isEnabled: Boolean = true,
    val levels: List<DifficultyLevel> = listOf(
        DifficultyLevel("easy", mapOf("en" to "Easy", "ru" to "Лёгкий")),
        DifficultyLevel("normal", mapOf("en" to "Normal", "ru" to "Нормальный")),
        DifficultyLevel("hard", mapOf("en" to "Hard", "ru" to "Сложный"))
    ),
    val default: String = "normal"
) {
    val canDelete: Boolean get() = levels.size > MIN_LEVELS

    /** The level to play with if the player chose [chosen]: the default one if there is no such level anymore. Null if difficulty is turned off. */
    fun level(chosen: String?): DifficultyLevel? = if (!isEnabled) null else levels.find { it.id == chosen } ?: levels.first { it.id == default }

    /** Replaces the level with the same id. */
    fun with(level: DifficultyLevel): DifficultySettings = copy(levels = levels.map { if (it.id == level.id) level else it })

    /** Changes nothing if too few levels would be left. Instead of a deleted default level its neighbour becomes the default one. */
    fun without(id: String): DifficultySettings {
        val index = levels.indexOfFirst { it.id == id }
        if (index < 0 || !canDelete) return this
        val left = levels - levels[index]
        return copy(levels = left, default = if (default == id) left[(index - 1).coerceAtLeast(0)].id else default)
    }

    /** Swaps the level with the one before it. */
    fun raised(id: String): DifficultySettings {
        val index = levels.indexOfFirst { it.id == id }
        if (index <= 0) return this
        return copy(levels = levels.toMutableList().apply { add(index - 1, removeAt(index)) })
    }

    /** What is wrong with the settings, or null. */
    fun problem(): String? = when {
        levels.size < MIN_LEVELS -> "there are less than $MIN_LEVELS levels"
        levels.distinctBy { it.id.lowercase() }.size != levels.size -> "a level is listed twice"
        levels.none { it.id == default } -> "the default level \"$default\" is not in the list"
        else -> null
    }

    companion object {
        /** With one level there is nothing to choose. Turn difficulty off instead. */
        const val MIN_LEVELS = 2
    }
}
