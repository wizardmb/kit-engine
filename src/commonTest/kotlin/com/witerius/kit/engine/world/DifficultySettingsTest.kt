package com.witerius.kit.engine.world

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class DifficultySettingsTest {
    private val standard = DifficultySettings()
    private fun DifficultySettings.ids() = levels.map { it.id }

    @Test
    fun choiceOfThePlayerBecomesALevel() {
        assertNull(standard.problem())
        assertEquals("normal", standard.level(null)?.id)
        assertEquals("hard", standard.level("hard")?.id)
        assertEquals("normal", standard.without("hard").level("hard")?.id, "the chosen level was deleted")
        assertNull(standard.copy(isEnabled = false).level("hard"))
    }

    @Test
    fun twoLevelsAlwaysStay() {
        val two = standard.without("normal")
        assertEquals(listOf("easy", "hard"), two.ids())
        assertEquals("easy", two.default)
        assertFalse(two.canDelete)
        assertEquals(two, two.without("easy"))
        assertEquals("normal", standard.copy(default = "easy").without("easy").default)
        assertNotNull(DifficultySettings(levels = standard.levels.take(1), default = "easy").problem())
        assertNotNull(standard.copy(default = "insane").problem())
        assertNotNull(standard.copy(levels = standard.levels + DifficultyLevel("EASY")).problem())
    }

    @Test
    fun levelsAreReordered() {
        assertEquals(listOf("easy", "hard", "normal"), standard.raised("hard").ids())
        assertEquals(standard, standard.raised("easy"))
    }

    @Test
    fun nameFallsBackToAnotherLanguage() {
        assertEquals("Лёгкий", standard.levels[0].name(listOf("ru", "en")))
        assertEquals("Easy", standard.levels[0].name(listOf("de")))
        assertEquals("insane", DifficultyLevel("insane", mapOf("ru" to " ")).name(listOf("ru")))
    }
}
