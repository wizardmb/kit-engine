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

/** Conditions and event ids of cards, and the buttons the ids are built from. */
class EventsTest {
    private val folder: File = createTempDirectory("kit-events").toFile()
    private val store = NarrativeStore(NarrativeFolder(folder))
    private val id = "action:npc-unical:find:artifact-legendary-aura:need-react"

    @AfterTest
    fun cleanUp() {
        folder.deleteRecursively()
    }

    private fun open() = NarrativeEditorState.open(store, "ru")

    @Test
    fun partHasNoSeparator() {
        assertEquals("npc-unical", NarrativeEventId.cleanPart("npc: unical"))
        assertEquals("", NarrativeEventId.cleanPart(":::"))
        assertEquals(5, NarrativeEventId.parts(id).size)
        assertEquals(id, NarrativeEventId.of(NarrativeEventId.parts(id)))
        assertEquals("", NarrativeEventId.of(emptyList()))
        assertEquals(emptyList(), NarrativeEventId.parts(""))
    }

    /** The condition and the id are the same in all languages, and any card can have them. */
    @Test
    fun anyCardWaitsForItsEvent() {
        val state = open()
        val card = state.board.start.data.copy(startCondition = "Нашёл ауру", eventId = id)
        assertTrue(state.saveCard(state.board.start, card))
        val second = assertNotNull(state.addCard(Offset(400f, 0f)))
        assertTrue(state.cardsWithEvent(id, state.board.start).isEmpty())
        state.saveCard(second, second.data.copy(title = "Вторая", eventId = id))
        assertEquals(listOf("Сюжет" to "Вторая"), state.cardsWithEvent(id, state.board.start).map { [tab, other] -> tab to other.title })
        assertTrue(state.cardsWithEvent("", state.board.start).isEmpty())

        val saved = assertNotNull(store.load())
        assertFalse(saved.isOutdated)
        val start = saved.cards.getValue(state.board.startId)
        for (language in listOf("ru", "en")) {
            assertEquals("Нашёл ауру", start.inLanguage(language).startCondition)
            assertEquals(id, start.inLanguage(language).eventId)
        }
        // Texts in one language do not take the id away.
        assertEquals(id, start.with("en", start.inLanguage("en").copy(description = "x")).eventId)
    }

    @Test
    fun buttonsAreKeptAndDoNotTouchIds() {
        val state = open()
        state.saveCard(state.board.start, state.board.start.data.copy(eventId = id))
        assertTrue(state.addEventPart(NarrativePartGroup.TARGET, " artifact legendary:aura "))
        assertFalse(state.addEventPart(NarrativePartGroup.TARGET, "Artifact-legendaryaura"), "it is there already")
        assertFalse(state.addEventPart(NarrativePartGroup.WHO, " : "))
        assertTrue(state.deleteEventPart(NarrativePartGroup.WHO, "npc-unical"))
        val reopened = open()
        assertEquals("artifact-legendaryaura", reopened.eventParts.target.last())
        assertFalse("npc-unical" in reopened.eventParts.who)
        assertEquals(id, reopened.board.start.data.eventId)
        // Writing everything again keeps the buttons too.
        reopened.saveAll()
        assertEquals(state.eventParts, assertNotNull(store.load()).eventParts)
    }

    /** Projects from before the events open as they are. */
    @Test
    fun olderDataHasUsualButtons() {
        val state = open()
        state.saveCard(state.board.start, state.board.start.data.copy(startCondition = "Есть ключ"))
        assertTrue(File(folder, "events.json").delete())
        val card = folder.walk().first { it.name == "card.json" }
        card.writeText(card.readText().replace(Regex(""".*"eventId".*\R"""), ""))
        assertFalse("eventId" in card.readText())
        val project = assertNotNull(store.load())
        assertEquals(NarrativeEventParts(), project.eventParts)
        assertEquals("Есть ключ", project.cards.values.single().startCondition)
        File(folder, "events.json").writeText("{")
        assertFailsWith<NarrativeFormatException> { store.load() }
    }
}
