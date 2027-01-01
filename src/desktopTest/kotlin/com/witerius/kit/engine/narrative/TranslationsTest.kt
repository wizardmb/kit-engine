package com.witerius.kit.engine.narrative

import androidx.compose.ui.geometry.Offset
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TranslationsTest {
    private val folder: File = createTempDirectory("kit-translations").toFile()
    private val store = NarrativeStore(NarrativeFolder(folder))
    private val german = NarrativeLanguage("de", "Deutsch")

    @AfterTest
    fun cleanUp() {
        folder.deleteRecursively()
    }

    private fun open(code: String = "ru") = NarrativeEditorState.open(store, code)
    private fun write(path: String, text: String) = File(folder, path).apply { parentFile.mkdirs() }.writeText(text)

    @Test
    fun everyLanguageHasItsOwnTexts() {
        val state = open()
        val start = state.board.start
        val russian = start.card.copy(
            title = "Встреча", description = "Описание", dialogue = NarrativeDialogue("Треног", "TRIPOD", "Стой!"),
            outcomes = listOf(NarrativeOutcome("a", "Бежать"), NarrativeOutcome("b", "Остаться"))
        )
        state.saveCard(start, russian)
        assertTrue(state.addLanguage(german))
        assertEquals("Встреча", start.card.title, "the title is common")
        assertEquals("", start.card.description)
        assertEquals("Описание", start.shown.description, "the board shows another language until there is a translation")
        assertEquals("TRIPOD", start.card.dialogue?.speakerId)

        state.saveCard(start, start.card.copy(description = "Beschreibung", outcomes = listOf(NarrativeOutcome("a", "Fliehen"))))
        val reopened = open("de")
        assertEquals(german, reopened.language)
        assertEquals("Beschreibung", reopened.board.start.card.description)
        reopened.selectLanguage(reopened.languages.first { it.code == "ru" })
        // The removed answer is gone from all languages, everything else stays.
        assertEquals(russian.copy(outcomes = russian.outcomes.take(1)), reopened.board.start.card)
    }

    @Test
    fun entriesAreTranslated() {
        val state = open()
        state.saveEntry(NarrativeKind.ITEM, NarrativeEntryData("key", texts = mapOf("ru" to NarrativeEntryText("Ключ", "Ржавый"))))
        state.addLanguage(german)
        assertEquals("Ключ", state.catalog.items.single().name)
        val key = assertNotNull(state.entry(NarrativeKind.ITEM, "key"))
        state.saveEntry(NarrativeKind.ITEM, key.with("de", NarrativeEntryText("Schlüssel")))
        val catalog = assertNotNull(store.load()).catalog
        assertEquals("Ключ", catalog.inLanguage("ru").items.single().name)
        assertEquals("Schlüssel", catalog.inLanguage("de").items.single().name)
    }

    @Test
    fun copiedCardsForgetWhatIsDeleted() {
        val state = open()
        val tripod = NarrativeEntryData("tripod", texts = mapOf("ru" to NarrativeEntryText("Треног")))
        state.saveEntry(NarrativeKind.CHARACTER, tripod)
        state.saveCard(state.board.start, NarrativeCardData("Встреча", requirements = listOf(NarrativeRequirement("trust", 10))).withSpeaker(tripod))
        state.copy(listOf(state.board.start))
        state.saveEntry(NarrativeKind.CHARACTER, tripod.with("ru", NarrativeEntryText("Костыль")))
        assertEquals("Костыль", state.copied!!.cards.single().data.texts.getValue("ru").speakerName)
        state.saveRelations(state.relations.copy(parameters = state.relations.parameters.filter { it.id != "trust" }))
        state.deleteEntry(NarrativeKind.CHARACTER, state.catalog.characters.single())
        assertNotNull(state.paste(Offset(500f, 0f)))
        val pasted = state.board.cards.last().data
        assertEquals("Встреча", pasted.title)
        assertEquals("", pasted.speakerId)
        assertTrue(pasted.requirements.isEmpty())
    }

    @Test
    fun removedLanguageComesBackWithItsTexts() {
        val state = open()
        state.saveCard(state.board.start, state.board.start.card.copy(description = "Описание"))
        val russian = state.language
        state.deleteLanguage(russian)
        assertEquals("en", state.language.code)
        assertEquals("", state.board.start.shown.description)
        state.deleteLanguage(state.language)
        assertEquals(listOf("en"), assertNotNull(store.load()).languages.map { it.code }, "the last language stays")
        state.addLanguage(russian)
        assertEquals("Описание", state.board.start.card.description)
    }

    @Test
    fun oldFilesKeepTheirTexts() {
        val old = """{"title": "Старт", "type": "event", "description": "Начало", "startCondition": "Есть ключ", "separateStart": true,
            "dialogue": {"speakerName": "Треног", "speakerId": "TRIPOD", "text": "Стой!"},
            "outcomes": [{"id": "x", "text": "Бежать"}], "items": ["key"]}"""
        write("graph.json", """{"tabs": [{"id": "t", "name": "Сюжет", "start": "a",
            "cards": [{"id": "a", "x": 5, "y": 7}, {"id": "b", "x": 400, "y": 0}], "links": [{"from": "a", "to": "b", "outcome": "x"}]}]}""")
        write("cards/a/card.json", old)
        write("cards/b/card.json", """{"title": "Meeting"}""")
        write("catalog.json", """{"items": [{"id": "key", "name": "Ключ", "icon": "icons/item-key.png"}]}""")
        val expected = NarrativeCard(
            "Старт", NarrativeCardType.EVENT, true, "Есть ключ", description = "Начало", dialogue = NarrativeDialogue("Треног", "TRIPOD", "Стой!"),
            outcomes = listOf(NarrativeOutcome("x", "Бежать")), items = listOf("key")
        )
        // Reading alone changes nothing.
        assertEquals(expected, assertNotNull(store.load()).cards.getValue("a").inLanguage("ru"))
        assertEquals(old, File(folder, "cards/a/card.json").readText())

        open()
        val project = assertNotNull(store.load())
        assertFalse(project.isOutdated)
        assertFalse(File(folder, "cards").exists())
        assertEquals(expected, project.cards.getValue("a").inLanguage("ru"))
        assertEquals("Meeting", project.cards.getValue("b").inLanguage("ru").title)
        assertEquals(NarrativeEntry("key", "Ключ", picture = "icons/item-key.png"), project.catalog.inLanguage("ru").items.single())
        assertEquals("x", project.graph.tabs.single().links.single().outcome)
    }

    @Test
    fun wrongLanguageListIsReported() {
        open()
        write("languages.json", "[]")
        assertFailsWith<NarrativeFormatException> { store.load() }
    }

    @Test
    fun languagesAreFoundByAnyName() {
        val known = knownLanguages("ru")
        fun first(query: String) = known.search(query).first().codes.first().code
        assertEquals("de", first("немец"))
        assertEquals("de", first("deutsch"))
        assertEquals("de", first("GERMAN"))
        assertEquals("kk", first("казах"))
        assertEquals("ja", first("日本"))
        assertTrue(known.search("нет такого").isEmpty())
        val portuguese = known.search("portug").first()
        assertEquals("Português", portuguese.name)
        assertTrue(portuguese.codes.map { it.code }.containsAll(listOf("pt", "pt-BR", "pt-PT")))
        assertTrue(known.none { it.codes.first().code in setOf("bh", "mo") })
        assertEquals(known.size, known.map { it.codes.first().code }.toSet().size)
        assertTrue(known.all { language -> language.codes.map { it.code }.toSet().size == language.codes.size })
    }
}
