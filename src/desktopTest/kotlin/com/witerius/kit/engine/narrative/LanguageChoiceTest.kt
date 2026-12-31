package com.witerius.kit.engine.narrative

import java.util.Locale
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class LanguageChoiceTest {
    private val preferences = Preferences.userRoot().node("com/witerius/kit/narrative-test")
    private val system = Locale.getDefault(Locale.Category.DISPLAY)

    @AfterTest
    fun cleanUp() {
        Locale.setDefault(Locale.Category.DISPLAY, system)
        preferences.removeNode()
    }

    @Test
    fun systemLanguageIsUsedUntilTheChoice() {
        fun loaded(tag: String): NarrativeLanguage {
            Locale.setDefault(Locale.Category.DISPLAY, Locale.forLanguageTag(tag))
            return LanguageChoice.load(preferences)
        }
        assertEquals(NarrativeLanguage.RUSSIAN, loaded("ru-RU"))
        assertEquals(NarrativeLanguage.ENGLISH, loaded("en-US"))
        assertEquals(NarrativeLanguage.ENGLISH, loaded("de-DE"))
        LanguageChoice.save(NarrativeLanguage.RUSSIAN, preferences)
        assertEquals(NarrativeLanguage.RUSSIAN, loaded("en-US"))
    }
}
