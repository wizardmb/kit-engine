package com.witerius.kit.engine.narrative

import com.witerius.kit.engine.narrative.NarrativeCardType.ACTION
import com.witerius.kit.engine.narrative.NarrativeCardType.EVENT
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RunnerTest {
    private val steps = ArrayList<NarrativeStep>()

    private fun speech(event: String = "", vararg outcomes: String, isStart: Boolean = false) = NarrativeCardData(
        eventId = event, separateStart = isStart, outcomes = outcomes.toList(), texts = mapOf("en" to NarrativeCardText(speech = "Hi"))
    )

    private fun task(event: String) = NarrativeCardData(type = ACTION, eventId = event, texts = mapOf("en" to NarrativeCardText(task = "Find it")))

    private fun project(cards: Map<String, NarrativeCardData>, vararg links: NarrativeLink) = NarrativeProject(
        NarrativeGraph(listOf(NarrativeTab("Story", cards.keys.first(), cards.keys.map { NarrativePlacement(it, 0, 0) }, links.toList()))),
        cards, NarrativeCatalogData(), listOf(NarrativeLanguage("en", "English"))
    )

    private fun run(project: NarrativeProject, passed: List<NarrativeStep> = emptyList()) = NarrativeRunner(project, passed) { steps += it }

    /** A meeting with a choice, then a task that waits for its own event. */
    private val meeting = project(
        mapOf("start" to speech("meet", "yes", "no"), "offer" to speech(), "refusal" to speech(), "task" to task("find"), "thanks" to speech()),
        NarrativeLink("start", "offer", "yes"), NarrativeLink("start", "refusal", "no"), NarrativeLink("offer", "task"), NarrativeLink("task", "thanks")
    )

    @Test
    fun eventStartsTheChain() {
        val runner = run(meeting)
        assertNull(runner.current)
        assertFalse(runner.emit("find"), "the task is not given yet")
        assertFalse(runner.emit("other"))
        assertFalse(runner.emit(""))
        assertTrue(runner.emit("meet"))
        assertFalse(runner.emit("meet"), "it is open already")
        assertEquals("start", runner.current?.id)
        assertFailsWith<IllegalArgumentException> { runner.choose() }
        assertFailsWith<IllegalArgumentException> { runner.choose("maybe") }
        runner.choose("yes")
        assertEquals("offer", runner.current?.id)
        runner.choose()
        assertNull(runner.current)
        assertEquals(listOf("task"), runner.tasks.map { it.id })
        assertFalse(runner.emit("meet"), "a start is passed once")
        assertTrue(runner.emit("find"))
        assertTrue(runner.tasks.isEmpty())
        assertEquals("thanks", runner.current?.id)
        runner.choose()
        assertFailsWith<IllegalStateException> { runner.choose() }
        assertEquals(
            listOf(NarrativeStep("Story", "start", "yes"), NarrativeStep("Story", "offer"), NarrativeStep("Story", "task"), NarrativeStep("Story", "thanks")),
            steps
        )
    }

    /** Nothing waits without an event id: a start never opens, and a task is passed before the player sees it. */
    @Test
    fun eventIdIsNeededToWait() {
        val runner = run(project(mapOf("start" to speech(), "other" to speech())))
        assertFalse(runner.emit("meet"))
        assertNull(runner.current)

        val chain = run(project(mapOf("start" to speech("meet"), "task" to task(""), "end" to speech()), NarrativeLink("start", "task"), NarrativeLink("task", "end")))
        chain.emit("meet")
        chain.choose()
        assertTrue(chain.tasks.isEmpty())
        assertEquals("end", chain.current?.id)
    }

    /** The saved steps are enough to go on from any place. */
    @Test
    fun savedStepsRestoreEverything() {
        val runner = run(meeting)
        runner.emit("meet")
        assertNull(run(meeting, steps).current, "a dialogue that was not finished starts with its event again")
        runner.choose("yes")
        assertEquals("offer", run(meeting, steps.toList()).current?.id)
        runner.choose()
        val saved = steps.toList()
        val restored = run(meeting, saved + NarrativeStep("Story", "deleted"))
        assertNull(restored.current)
        assertEquals(listOf("task"), restored.tasks.map { it.id })
        assertFalse(restored.emit("meet"))
        assertEquals(saved, steps, "restoring reports nothing")
        restored.emit("find")
        assertEquals("thanks", run(meeting, steps).current?.id)
    }

    /** An answer may lead back to the question, and a card with an event may be met again. */
    @Test
    fun circlesWork() {
        val runner = run(project(
            mapOf("question" to speech("meet", "again", "later"), "answer" to speech(), "return" to speech("meet")),
            NarrativeLink("question", "answer", "again"), NarrativeLink("answer", "question"),
            NarrativeLink("question", "return", "later"), NarrativeLink("return", "question")
        ))
        runner.emit("meet")
        runner.choose("later")
        assertTrue(runner.emit("meet"), "one event opens only what was waiting before it")
        assertEquals("return", runner.current?.id)
        runner.choose()
        assertNull(runner.current)
        runner.emit("meet")
        assertEquals("question", runner.current?.id)
        runner.choose("again")
        assertEquals("answer", runner.current?.id)
    }

    @Test
    fun emptyCardsPassByThemselves() {
        val empty = NarrativeCardData(type = EVENT)
        val runner = run(project(
            mapOf("start" to empty.copy(eventId = "go"), "a" to empty, "b" to empty, "end" to speech(), "note" to NarrativeCardData(type = EVENT, texts = mapOf("en" to NarrativeCardText("Night"))), "own" to speech("go", isStart = true)),
            NarrativeLink("start", "a"), NarrativeLink("a", "b"), NarrativeLink("b", "a"), NarrativeLink("b", "end"), NarrativeLink("b", "note")
        ))
        assertNull(runner.current, "nothing starts without an event")
        runner.emit("go")
        val shown = generateSequence { runner.current?.also { runner.choose() }?.id }.toList()
        assertEquals(listOf("end", "note", "own"), shown)
        assertEquals(listOf("start", "a", "b", "end", "note", "own"), steps.map { it.cardId })
    }
}
