package com.witerius.kit.engine.narrative

/** A language to choose from. [name] is in the language itself, [translated] is in the language of the editor. */
internal class KnownLanguage(
    val name: String,
    val translated: String,
    /** All names to search by. */
    val names: Set<String>,
    /** From the general code, such as `pt`, to the ones of countries and scripts, such as `pt-BR`. */
    val codes: List<LanguageCode>
)

/** [region] is empty for the general code. */
internal class LanguageCode(val code: String, val region: String)

/** Languages the system knows, sorted by their names in the language [interfaceCode]. */
internal expect fun knownLanguages(interfaceCode: String): List<KnownLanguage>

/** Finds languages by a part of any name or by a code. Those that begin with [query] come first. */
internal fun List<KnownLanguage>.search(query: String): List<KnownLanguage> {
    val text = query.trim()
    if (text.isEmpty()) return this
    fun KnownLanguage.begins() = names.any { it.startsWith(text, ignoreCase = true) } || codes.any { it.code.equals(text, ignoreCase = true) }
    return filter { language -> language.begins() || language.names.any { it.contains(text, ignoreCase = true) } }
        .sortedBy { !it.begins() }
}
