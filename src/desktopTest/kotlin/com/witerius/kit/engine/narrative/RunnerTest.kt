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
    /** Without counts of events, they have tests of their own. */
    private val steps = ArrayList<NarrativeRecord>()

    private fun speech(event: String = "", vararg outcomes: String, isStart: Boolean = false) = NarrativeCardData(
        eventId = event, separateStart = isStart, outcomes = outcomes.toList(), texts = mapOf("en" to NarrativeCardText(speech = "Hi"))
    )

    private fun task(event: String) = NarrativeCardData(type = ACTION, eventId = event, texts = mapOf("en" to NarrativeCardText(task = "Find it")))

    private fun project(cards: Map<String, NarrativeCardData>, vararg links: NarrativeLink) = NarrativeProject(
        NarrativeGraph(listOf(NarrativeTab("Story", cards.keys.first(), cards.keys.map { NarrativePlacement(it, 0, 0) }, links.toList()))),
        cards, NarrativeCatalogData(), listOf(NarrativeLanguage("en", "English"))
    )

    private fun relation(id: String, limits: IntRange, start: Int) = NarrativeRelation(id, limits.first, limits.last, start)

    private fun run(project: NarrativeProject, history: List<NarrativeRecord> = emptyList()) = NarrativeRunner(project, history) { if (it !is NarrativeEventCount) steps += it }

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
            listOf<NarrativeRecord>(NarrativeStep("Story", "start", "yes"), NarrativeStep("Story", "offer"), NarrativeStep("Story", "task"), NarrativeStep("Story", "thanks")),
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
        assertEquals(listOf("start", "a", "b", "end", "note", "own"), steps.map { (it as NarrativeStep).cardId })
    }

    /** The start leads to different cards the first time, the third time and all the other times. */
    @Test
    fun meetingsAreToldApart() {
        val cards = mapOf(
            "start" to NarrativeCardData(eventId = "meet", meetings = listOf(1, 3)),
            "first" to speech("", "yes"), "again" to speech(), "third" to speech(), "story" to speech(), "thanks" to speech("meet")
        )
        val project = project(
            cards, NarrativeLink("start", "first", "meeting-1"), NarrativeLink("start", "again", "meeting-repeat"),
            NarrativeLink("start", "third", "meeting-3"), NarrativeLink("first", "story", "yes"), NarrativeLink("third", "thanks")
        )
        val records = ArrayList<NarrativeRecord>()
        var runner = NarrativeRunner(project) { records += it }
        fun meet(): List<String> {
            runner.emit("meet")
            val shown = generateSequence { runner.current?.also { card -> runner.choose(card.data.outcomes.firstOrNull()) }?.id }.toList()
            // Every time the game is closed and opened again.
            runner = NarrativeRunner(project, records.toList()) { records += it }
            assertNull(runner.current)
            return shown
        }
        assertEquals(0, runner.count("meet"))
        assertEquals(listOf("first", "story"), meet())
        assertEquals(1, runner.count("meet"))
        assertEquals(listOf("again"), meet())
        assertEquals(listOf("third"), meet())
        assertEquals(listOf("thanks"), meet(), "a card of the story goes before the usual greeting")
        assertEquals(listOf("again"), meet())
        assertEquals(5, runner.count("meet"))
        assertEquals(NarrativeEventCount("meet", 5), records.last { it is NarrativeEventCount })

        // A game saved before events were counted, and with the dialogue on the start itself.
        val old = NarrativeRunner(project, listOf(NarrativeStep("Story", "start", "deleted"), NarrativeStep("Story", "story")))
        assertEquals(1, old.count("meet"))
        assertNull(old.current)
        old.emit("meet")
        assertEquals("again", old.current?.id)
    }

    /** A dialogue that is not finished opens again with the card of the same meeting. */
    @Test
    fun openMeetingIsRestored() {
        val cards = mapOf("start" to NarrativeCardData(eventId = "meet", meetings = listOf(1)), "first" to speech(), "calm" to speech("call").copy(isRepeatable = true))
        val project = project(cards, NarrativeLink("start", "first", "meeting-1"))
        val records = ArrayList<NarrativeRecord>()
        NarrativeRunner(project) { records += it }.emit("meet")
        val runner = NarrativeRunner(project, records)
        assertEquals("first", runner.current?.id)
        runner.choose()
        assertFalse(runner.emit("meet"), "there is no card for the next meetings")
        assertEquals(2, runner.count("meet"))
    }

    /** A refusal lowers respect, and the next cards depend on it. */
    private fun refusal(isEnabled: Boolean = true): NarrativeProject {
        val ask = speech("meet", "yes", "no").copy(speakerId = "BOT", effects = mapOf("no" to listOf(NarrativeEffect("respect", -10), NarrativeEffect("deleted", 5))))
        fun reply(vararg requirements: NarrativeRequirement, event: String = "") = speech(event).copy(speakerId = "BOT", requirements = requirements.toList())
        val cards = mapOf(
            "ask" to ask, "calm" to reply(NarrativeRequirement("respect", min = 50)), "sad" to reply(NarrativeRequirement("respect", max = 49)),
            "later" to reply(NarrativeRequirement("respect", min = 45), event = "meet")
        )
        val links = listOf("calm", "sad", "later").flatMap { listOf(NarrativeLink("ask", it, "yes"), NarrativeLink("ask", it, "no")) }
        val plain = project(cards, *links.toTypedArray())
        return NarrativeProject(plain.graph, cards, plain.catalog, plain.languages, relations = NarrativeRelations(isEnabled, listOf(relation("respect", 0..100, 50))))
    }

    @Test
    fun answersChangeRelations() {
        val runner = run(refusal())
        assertEquals(50, runner.relation("BOT", "respect"))
        assertNull(runner.relation("BOT", "deleted"))
        runner.emit("meet")
        runner.choose("no")
        assertEquals(40, runner.relation("BOT", "respect"))
        assertEquals(50, runner.relation("ANOTHER", "respect"), "everybody has a value of their own")
        assertEquals("sad", runner.current?.id)
        assertEquals(listOf(NarrativeRelationChange("BOT", "respect", -10), NarrativeStep("Story", "ask", "no")), steps)
        runner.choose()
        assertNull(runner.current, "the calm reply is skipped")

        assertFalse(runner.emit("meet"), "not enough respect yet")
        runner.changeRelation("BOT", "respect", 5)
        // The calm reply was skipped with the values of that time, and it does not come back.
        runner.changeRelation("BOT", "respect", 1000)
        assertEquals(100, runner.relation("BOT", "respect"))
        assertEquals(NarrativeRelationChange("BOT", "respect", 55), steps.last(), "only what really changed is saved")
        val restored = run(refusal(), steps.toList())
        assertEquals(100, restored.relation("BOT", "respect"))
        assertNull(restored.current)
        assertTrue(restored.emit("meet"))
        assertEquals("later", restored.current?.id)
    }

    /** The fallback opens only when nothing else does, and a saved game remembers which way it was. */
    @Test
    fun fallbackOpensWhenOthersDoNotFit() {
        fun shown(ask: NarrativeCardData, vararg others: Pair<String, NarrativeCardData>): List<String> {
            steps.clear()
            val cards = mapOf("ask" to ask, "plan" to speech().copy(isFallback = true)) + others
            val plain = project(cards, *(cards.keys - "ask").map { NarrativeLink("ask", it, "yes") }.toTypedArray())
            val project = NarrativeProject(
                plain.graph, cards, plain.catalog, plain.languages, relations = NarrativeRelations(true, listOf(relation("respect", 0..100, 50)))
            )
            val runner = run(project)
            runner.emit("meet")
            runner.choose("yes")
            // Restored with the values of that time, whatever changed later.
            runner.changeRelation("BOT", "respect", 7)
            val restored = run(project, steps.toList())
            assertEquals(runner.current?.id, restored.current?.id)
            assertEquals(runner.tasks.map { it.id }, restored.tasks.map { it.id })
            return generateSequence { restored.current?.also { restored.choose() }?.id }.toList()
        }
        val ask = speech("meet", "yes").copy(speakerId = "BOT")
        val hard = speech().copy(speakerId = "BOT", requirements = listOf(NarrativeRequirement("respect", min = 60)))
        assertEquals(listOf("plan"), shown(ask, "hard" to hard))
        val kind = ask.copy(effects = mapOf("yes" to listOf(NarrativeEffect("respect", 10))))
        assertEquals(listOf("hard"), shown(kind, "hard" to hard), "the effect of the answer counts")
        assertEquals(listOf("free"), shown(ask, "hard" to hard, "free" to speech()))
        assertEquals(listOf("plan"), shown(ask, "hard" to hard, "later" to speech("bell")), "a waiting card shows nothing now")
        assertEquals(emptyList(), shown(ask, "hard" to hard, "task" to task("find")), "the task is given")
        assertEquals(listOf("plan"), shown(ask, "task" to task("find").copy(speakerId = "BOT", requirements = hard.requirements)))
    }

    private fun NarrativeRunner.talk(): List<String> {
        emit("talk")
        return generateSequence { current?.also { choose(it.data.outcomes.firstOrNull()) }?.id }.toList()
    }

    /** The talk follows the story, goes on for ever and is the same after loading. */
    @Test
    fun repeatableCardOpensAgain() {
        val project = project(
            mapOf(
                "start" to speech("meet"), "first" to speech("talk", isStart = true).copy(isRepeatable = true), "more" to speech(),
                "task" to task("find"), "waits" to speech("talk").copy(isRepeatable = true),
                "once" to speech("talk"), "thanks" to speech("talk").copy(isRepeatable = true)
            ),
            NarrativeLink("first", "more"), NarrativeLink("start", "task"), NarrativeLink("start", "waits"),
            NarrativeLink("task", "once"), NarrativeLink("task", "thanks")
        )
        var runner = run(project)
        fun check(vararg ids: String) {
            assertEquals(ids.toList(), runner.talk())
            runner = run(project, steps.toList())
            assertNull(runner.current)
        }
        check("first", "more")
        check("first", "more")
        runner.emit("meet")
        runner.choose()
        check("waits")
        check("waits")
        assertEquals(listOf("task"), runner.tasks.map { it.id })
        runner.emit("find")
        check("once")
        check("thanks")
        check("thanks")
    }

    @Test
    fun repeatableCardChecksRequirements() {
        val cards = mapOf(
            "any" to speech("talk").copy(isRepeatable = true),
            "kind" to speech("talk", isStart = true).copy(isRepeatable = true, speakerId = "BOT", requirements = listOf(NarrativeRequirement("trust", min = 60)))
        )
        val plain = project(cards)
        val runner = run(NarrativeProject(plain.graph, cards, plain.catalog, plain.languages, relations = NarrativeRelations(true, listOf(relation("trust", 0..100, 50)))))
        assertEquals(listOf("any"), runner.talk())
        runner.changeRelation("BOT", "trust", 20)
        assertEquals(listOf("kind"), runner.talk())
    }

    @Test
    fun relationsCanBeOff() {
        val runner = run(refusal(isEnabled = false))
        runner.emit("meet")
        runner.choose("no")
        runner.changeRelation("BOT", "respect", 5)
        assertNull(runner.relation("BOT", "respect"))
        assertEquals(listOf<NarrativeRecord>(NarrativeStep("Story", "ask", "no")), steps)
        val shown = generateSequence { runner.current?.also { runner.choose() }?.id }.toList()
        assertEquals(listOf("calm", "sad"), shown, "the requirements are not checked")
    }

    /** A task checks its requirements when it is given, not when it is done. */
    @Test
    fun givenTaskStays() {
        val hard = task("find").copy(speakerId = "BOT", requirements = listOf(NarrativeRequirement("respect", min = 50)))
        val cards = mapOf("ask" to speech("meet"), "task" to hard)
        val project = NarrativeProject(project(cards, NarrativeLink("ask", "task")).graph, cards, NarrativeCatalogData(), listOf(NarrativeLanguage("en", "English")))
        val runner = run(project)
        runner.emit("meet")
        runner.choose()
        runner.changeRelation("BOT", "respect", -20)
        assertEquals(listOf("task"), runner.tasks.map { it.id })
        assertEquals(listOf("task"), run(project, steps.toList()).tasks.map { it.id })
        assertTrue(runner.emit("find"))
    }
}
