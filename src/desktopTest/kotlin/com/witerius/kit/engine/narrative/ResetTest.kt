package com.witerius.kit.engine.narrative

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ResetTest {
    private fun speech(event: String = "", vararg outcomes: String, isStart: Boolean = false) = NarrativeCardData(
        eventId = event, separateStart = isStart, outcomes = outcomes.toList(), speakerId = "npc", texts = mapOf("en" to NarrativeCardText(speech = "Hi"))
    )

    private fun project(cards: Map<String, NarrativeCardData>, vararg links: NarrativeLink) = NarrativeProject(
        NarrativeGraph(listOf(NarrativeTab("Story", cards.keys.first(), cards.keys.map { NarrativePlacement(it, 0, 0) }, links.toList()))),
        cards, NarrativeCatalogData(), listOf(NarrativeLanguage("en", "English")),
        relations = NarrativeRelations(parameters = listOf(NarrativeRelation("trust", 0, 100, 50)))
    )

    private fun play(project: NarrativeProject, history: List<NarrativeRecord> = emptyList(), actions: NarrativeRunner.() -> Unit): List<NarrativeRecord> {
        val records = history.toMutableList()
        NarrativeRunner(project, history) { records += it }.actions()
        return records
    }

    private fun List<NarrativeRecord>.cards() = filterIsInstance<NarrativeStep>().map { it.cardId }

    /** Two starts with their own events lead to the same card. */
    private val merging = project(
        mapOf("a" to speech("a"), "b" to speech("b", isStart = true), "a2" to speech(), "common" to speech(), "end" to speech()),
        NarrativeLink("a", "a2"), NarrativeLink("a2", "common"), NarrativeLink("b", "common"), NarrativeLink("common", "end")
    )

    @Test
    fun resetReachesMergedChain() {
        val history = play(merging) {
            emit("a")
            repeat(4) { choose() }
        }
        val reset = NarrativeReset.of(merging, history, "a2")
        assertEquals(listOf("a2", "common", "end"), reset.cards.toList())
        assertEquals(listOf("a"), reset.after.cards())
        assertEquals(NarrativeReset.Next.OPENS, reset.next)
        assertEquals("a2", NarrativeRunner(merging, reset.after).current?.id)
        assertEquals(1, NarrativeRunner(merging, reset.after).count("a"), "the start is still passed")

        val whole = NarrativeReset.of(merging, history, "a")
        assertTrue(whole.after.isEmpty())
        assertEquals(NarrativeReset.Next.WAITS, whole.next)
    }

    /** The player came to the common card by both ways, so one of them stays. */
    @Test
    fun otherWayStays() {
        val history = play(merging) {
            emit("a")
            repeat(4) { choose() }
            emit("b")
            repeat(3) { choose() }
        }
        val reset = NarrativeReset.of(merging, history, "a")
        assertEquals(listOf("b", "common", "end"), reset.after.cards())
        assertNull(NarrativeRunner(merging, reset.after).current)
        assertTrue(NarrativeRunner(merging, reset.after).emit("a"))
    }

    @Test
    fun relationsAndCountsGoBack() {
        val project = project(
            mapOf(
                "start" to speech("meet", "yes", "no").copy(effects = mapOf("yes" to listOf(NarrativeEffect("trust", 20)), "no" to emptyList())),
                "friend" to speech("gift", "more", isStart = true).copy(effects = mapOf("more" to listOf(NarrativeEffect("trust", 5)))),
                "secret" to speech().copy(requirements = listOf(NarrativeRequirement("trust", min = 75))),
            ),
            NarrativeLink("friend", "secret")
        )
        val history = play(project) {
            emit("meet")
            choose("yes")
            emit("gift")
            choose("more")
            choose()
        }
        assertEquals(listOf("start", "friend", "secret"), history.cards())
        val reset = NarrativeReset.of(project, history, "start")
        assertEquals(setOf("start", "secret"), reset.cards, "without the answer there is not enough trust")
        assertEquals(75 to 55, reset.relations.single().let { it.from to it.to })
        val game = NarrativeRunner(project, reset.after)
        assertEquals(0, game.count("meet"))
        assertEquals(1, game.count("gift"))
        assertEquals(55, game.relation("npc", "trust"))
        assertNull(game.current)
        // Played again, the story goes the same way.
        val again = play(project, reset.after) {
            emit("meet")
            choose("yes")
        }
        assertEquals(listOf("friend", "start"), again.cards())
        assertEquals(75, NarrativeRunner(project, again).relation("npc", "trust"))
    }

    /** The talk went the friendly way. Without the trust it would go the other one, so it is taken back and waits for its event. */
    @Test
    fun talkThatWouldGoOtherwiseIsReset() {
        val project = project(
            mapOf(
                "start" to speech("meet", "yes").copy(effects = mapOf("yes" to listOf(NarrativeEffect("trust", 20)))),
                "talk" to speech("talk", isStart = true).copy(isRepeatable = true),
                "warm" to speech().copy(requirements = listOf(NarrativeRequirement("trust", min = 70))),
                "cold" to speech().copy(isFallback = true)
            ),
            NarrativeLink("talk", "warm"), NarrativeLink("talk", "cold")
        )
        val history = play(project) {
            emit("meet")
            choose("yes")
            emit("talk")
            repeat(2) { choose() }
        }
        assertEquals(listOf("start", "talk", "warm"), history.cards())
        val reset = NarrativeReset.of(project, history, "start")
        assertEquals(setOf("start", "talk", "warm"), reset.cards)
        val game = NarrativeRunner(project, reset.after)
        assertNull(game.current)
        game.emit("talk")
        game.choose()
        assertEquals("cold", game.current?.id)
    }

    /** The number of the meeting decides which card opens, so it goes back even if another card uses the same event. */
    @Test
    fun firstMeetingHappensAgain() {
        val project = project(
            mapOf("start" to speech("meet").copy(meetings = listOf(1), outcomes = emptyList()), "first" to speech(), "next" to speech(), "other" to speech("meet", isStart = true)),
            NarrativeLink("start", "first", NarrativeMeetings.FIRST), NarrativeLink("start", "next", NarrativeMeetings.REPEAT)
        )
        val history = play(project) {
            repeat(3) {
                emit("meet")
                while (current != null) choose()
            }
        }
        val reset = NarrativeReset.of(project, history, "start")
        assertEquals(setOf("start", "first", "next"), reset.cards)
        val game = NarrativeRunner(project, reset.after)
        assertEquals(0, game.count("meet"))
        game.emit("meet")
        assertEquals("first", game.current?.id)
        assertEquals(3, NarrativeRunner(project, NarrativeReset.of(project, history, "other").after).count("meet"), "the meetings of the other card stay")
    }

    /** Links and conditions may have changed since the player was there. */
    @Test
    fun changedCardsAreResetByLinks() {
        val history = play(merging) {
            emit("a")
            repeat(4) { choose() }
        }
        val strict = project(
            merging.cards + ("common" to speech().copy(requirements = listOf(NarrativeRequirement("trust", min = 90)))),
            *merging.graph.tabs.single().links.toTypedArray()
        )
        assertEquals(setOf("a2", "common", "end"), NarrativeReset.of(strict, history, "a2").cards)
        assertEquals(setOf("end"), NarrativeReset.of(strict, history, "end").cards)
        val unlinked = project(merging.cards, NarrativeLink("common", "end"))
        assertEquals(setOf("a2"), NarrativeReset.of(unlinked, history, "a2").cards, "nothing tells how the player came to the common card")
    }

    @Test
    fun circleIsResetWhole() {
        val project = project(
            mapOf("start" to speech("meet"), "question" to speech("", "again", "stop"), "answer" to speech()),
            NarrativeLink("start", "question"), NarrativeLink("question", "answer", "again"), NarrativeLink("answer", "question")
        )
        val history = play(project) {
            emit("meet")
            choose()
            repeat(3) {
                choose("again")
                choose()
            }
            choose("stop")
        }
        assertEquals(listOf("start"), NarrativeReset.of(project, history, "question").after.cards())
    }

    @Test
    fun cardThatWasNotPassedHasNothingToReset() {
        val history = play(merging) { emit("a") }
        assertTrue(NarrativeReset.of(merging, history, "common").isEmpty)
        assertFalse(NarrativeReset.of(merging, history, "a").isEmpty, "the event is counted already")
    }

    /** The start gives two keys, one answer takes a key. The same item in the card and in the answer is one record. */
    private val giving = project(
        mapOf(
            "a" to speech("a").copy(itemChanges = listOf(NarrativeItemAmount("key", 2), NarrativeItemAmount("tea"))),
            "b" to speech("", "yes", "no").copy(
                itemChanges = listOf(NarrativeItemAmount("key")),
                outcomeItems = mapOf("yes" to listOf(NarrativeItemAmount("key", -2)), "no" to listOf(NarrativeItemAmount("key", -1)))
            )
        ),
        NarrativeLink("a", "b")
    )

    @Test
    fun itemsAreGivenAndTakenBack() {
        val history = play(giving) {
            emit("a")
            choose()
            choose("yes")
        }.filter { it !is NarrativeEventCount }
        val start = listOf(NarrativeItemChange("a", "key", 2), NarrativeItemChange("a", "tea", 1), NarrativeStep("Story", "a"))
        assertEquals(start + listOf(NarrativeItemChange("b", "key", -1), NarrativeStep("Story", "b", "yes")), history)

        val answer = NarrativeReset.of(giving, history, "b")
        assertEquals(listOf("key" to 1), answer.items.map { it.itemId to it.amount })
        assertEquals(start, answer.after)
        val whole = NarrativeReset.of(giving, history, "a")
        assertEquals(listOf("key" to -1, "tea" to -1), whole.items.map { it.itemId to it.amount })
        assertTrue(whole.after.none { it is NarrativeItemChange || it is NarrativeStep })

        val cancelled = play(giving) {
            emit("a")
            choose()
            choose("no")
        }
        assertTrue(cancelled.none { it is NarrativeItemChange && it.cardId == "b" }, "the changes cancel out")
    }

    @Test
    fun deletedItemLeavesCards() {
        val card = giving.cards.getValue("b")
        assertTrue(card.uses(NarrativeKind.ITEM, "key"))
        assertEquals(card, card.with("en", card.inLanguage("en")), "the form keeps the items")
        val without = card.without(NarrativeKind.ITEM, "key")
        assertTrue(!without.uses(NarrativeKind.ITEM, "key") && without.outcomeItems.isEmpty())
    }
}
