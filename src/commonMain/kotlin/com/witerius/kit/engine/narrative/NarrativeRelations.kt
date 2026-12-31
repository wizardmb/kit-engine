package com.witerius.kit.engine.narrative

import kotlinx.serialization.Serializable

/** What characters may feel for the main character, such as trust. Every character has a value of its own. */
@Serializable
data class NarrativeRelation(
    /** The game finds the value by this id. It has the same rules as ids of entries. */
    val id: String,
    val min: Int = 0,
    val max: Int = 100,
    /** What every character begins with. */
    val start: Int = 0,
    /** By codes of languages. */
    val names: Map<String, String> = emptyMap()
) {
    val isValid: Boolean get() = NarrativeStore.isValidId(id) && min < max && start in min..max

    /** The first of [codes] that has a name gives it. Without names it is the id. */
    fun name(codes: List<String>): String = codes.firstNotNullOfOrNull { code -> names[code]?.takeIf { it.isNotBlank() } } ?: id
}

/** What relations there are, `relations.json`. A new narrative begins with an example, which can be changed or deleted. */
@Serializable
data class NarrativeRelations(
    /** If false, effects and requirements of cards do nothing, but stay in the files. */
    val isEnabled: Boolean = true,
    val parameters: List<NarrativeRelation> = listOf(
        NarrativeRelation("sympathy", min = -100, names = mapOf("en" to "Sympathy", "ru" to "Симпатия")),
        NarrativeRelation("trust", start = 50, names = mapOf("en" to "Trust", "ru" to "Доверие")),
        NarrativeRelation("respect", start = 50, names = mapOf("en" to "Respect", "ru" to "Уважение")),
        NarrativeRelation("fear", names = mapOf("en" to "Fear", "ru" to "Страх"))
    )
)

/** What an answer does to the character of the card: adds [amount] to the [relation]. */
@Serializable
data class NarrativeEffect(val relation: String, val amount: Int = 0)

/** The card opens only if the [relation] of its character is within the limits. Null is no limit. */
@Serializable
data class NarrativeRequirement(val relation: String, val min: Int? = null, val max: Int? = null) {
    fun isMetBy(value: Int): Boolean = (min == null || value >= min) && (max == null || value <= max)
}
