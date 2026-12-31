package com.witerius.kit.engine.narrative

import java.text.Collator
import java.util.Locale

/** Withdrawn from ISO 639: Bihari is a group of languages, Moldavian is Romanian. */
private val withdrawnCodes = setOf("bh", "mo")

internal actual fun knownLanguages(interfaceCode: String): List<KnownLanguage> {
    val shown = Locale.forLanguageTag(interfaceCode)
    val regional = Locale.getAvailableLocales()
        .filter { it.variant.isEmpty() && !it.hasExtensions() && (it.country.isNotEmpty() || it.script.isNotEmpty()) }
        .groupBy { it.language }
    val collator = Collator.getInstance(shown)
    return Locale.getISOLanguages().map { Locale.forLanguageTag(it) }.distinctBy { it.toLanguageTag() }.mapNotNull { language ->
        val code = language.toLanguageTag()
        val english = language.getDisplayLanguage(Locale.ENGLISH)
        // Without a name there is only the code itself.
        if (english.isEmpty() || english == code || code in withdrawnCodes) return@mapNotNull null
        val name = language.getDisplayLanguage(language).capitalized(language)
        val translated = language.getDisplayLanguage(shown).capitalized(shown)
        val regions = regional[language.language].orEmpty().distinctBy { it.toLanguageTag() }.map { locale ->
            val region = listOf(locale.getDisplayScript(shown), locale.getDisplayCountry(shown)).filter { it.isNotEmpty() }.joinToString()
            LanguageCode(locale.toLanguageTag(), region)
        }
        KnownLanguage(
            name, translated,
            setOf(name, translated, english, language.getDisplayLanguage(Locale.forLanguageTag("ru"))),
            listOf(LanguageCode(code, "")) + regions.sortedWith(compareBy(collator) { it.region })
        )
    }.sortedWith(compareBy(collator) { it.translated })
}

private fun String.capitalized(locale: Locale) = replaceFirstChar { it.titlecase(locale) }
