package com.witerius.kit.engine.narrative

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class NarrativeBoardTest {
    private fun board() = NarrativeBoard(
        NarrativeTab("T", "a", listOf(NarrativePlacement("a", 0, 0), NarrativePlacement("b", 600, 0))),
        mapOf("a" to NarrativeCardData(outcomes = listOf("x")), "b" to NarrativeCardData()), listOf("en")
    )

    @Test
    fun chunkIndexFindsTheSameAsFullSearch() {
        val random = Random(1)
        val index = ChunkIndex<Int>(100f)
        val all = HashMap<Int, Rect>()
        fun rect(side: Float) = Rect(
            Offset(random.nextFloat() * 4000 - 2000, random.nextFloat() * 4000 - 2000),
            Size(random.nextFloat() * side, random.nextFloat() * side)
        )
        repeat(3000) {
            val item = random.nextInt(500)
            if (random.nextInt(4) == 0) {
                index.remove(item)
                all.remove(item)
            } else {
                val bounds = rect(if (random.nextInt(10) == 0) 3000f else 200f)
                index.put(item, bounds)
                all[item] = bounds
            }
            val area = rect(1200f)
            val found = index.query(area)
            assertEquals(found.size, found.toSet().size)
            assertEquals(all.filterValues { it.overlaps(area) }.keys, found.toSet())
        }
    }

    @Test
    fun deadEndsAreFound() {
        val relations = listOf(NarrativeRelation("trust", start = 50), NarrativeRelation("fear"))
        fun card(vararg requirements: NarrativeRequirement, speaker: String = "BOT") = NarrativeCardData(speakerId = speaker, requirements = requirements.toList())
        fun stops(vararg cards: NarrativeCardData) = mayStop(cards.toList(), relations)
        val high = card(NarrativeRequirement("trust", min = 30))
        assertFalse(stops(), "an ending on purpose")
        assertTrue(stops(high))
        assertFalse(stops(high, card().copy(isFallback = true)))
        assertFalse(stops(high, card(NarrativeRequirement("trust", max = 29))), "together they fit any value")
        assertTrue(stops(high, card(NarrativeRequirement("trust", max = 28))), "29 is left out")
        fun after(amount: Int) = mayStop(listOf(high), relations, "BOT", listOf(NarrativeEffect("trust", amount)))
        assertFalse(after(30), "the answer itself gives enough")
        assertTrue(after(29))
        assertTrue(after(-80))
        assertTrue(stops(high, card(NarrativeRequirement("trust", max = 29), speaker = "OTHER")), "values of different characters")
        assertFalse(stops(card(NarrativeRequirement("trust", min = 0, max = 100))))
        assertFalse(stops(card(NarrativeRequirement("deleted", min = 30))))
        assertFalse(stops(high.copy(eventId = "meet")), "it waits")
        assertTrue(stops(high.copy(eventId = "find", type = NarrativeCardType.ACTION)), "the task may be not given")
        val low = NarrativeRequirement("trust", max = 29)
        assertTrue(stops(high, card(low, NarrativeRequirement("fear", min = 10))))
        assertFalse(stops(high, card(low, NarrativeRequirement("fear", min = 10)), card(low, NarrativeRequirement("fear", max = 9))))
    }

    /** The warning of a card depends on the cards after it. */
    @Test
    fun warningFollowsTheNextCards() {
        val board = board()
        val a = board["a"]!!
        val height = a.layout.height
        board.connect(NarrativeLink("a", "b"))
        assertEquals(emptySet(), a.layout.stops)
        val hard = NarrativeCardData(speakerId = "BOT", requirements = listOf(NarrativeRequirement("trust", min = 30)))
        board.update("b", hard)
        assertEquals(setOf<String?>("x"), a.layout.stops)
        assertTrue(a.layout.height > height)
        board.translate(listOf("en"), NarrativeRelations(isEnabled = false))
        assertEquals(emptySet(), a.layout.stops)
        board.translate(listOf("en"), NarrativeRelations())
        board.update("b", hard.copy(requirements = emptyList()))
        assertEquals(emptySet(), a.layout.stops)
    }

    @Test
    fun linkEndsFollowTheMinuses() {
        val board = board()
        val a = board["a"]!!
        val b = board["b"]!!
        assertTrue(board.connect(NarrativeLink("a", "b")))
        assertTrue(board.connect(NarrativeLink("a", "b", "x")))
        assertFalse(board.connect(NarrativeLink("a", "b")), "the same link twice")
        assertFalse(board.connect(NarrativeLink("a", "a")), "a link to itself")
        board.move(b, Offset(900f, 300f))
        for (link in a.outgoing) {
            assertEquals(link, assertIs<BoardHit.Minus>(board.hit(link.start)).link)
            assertEquals(link, assertIs<BoardHit.Minus>(board.hit(link.end)).link)
        }
        val first = a.outgoing.first()
        board.disconnect(first.link)
        val second = a.outgoing.single()
        assertEquals(second, assertIs<BoardHit.Minus>(board.hit(second.end)).link)
        assertEquals("x", second.link.outcome)
        assertEquals(1, b.incoming.size)
    }

    @Test
    fun manyLinksFitTheCard() {
        val ids = (0 until 40).map { "c$it" }
        val board = NarrativeBoard(
            NarrativeTab(
                "T", "a", listOf(NarrativePlacement("a", 0, 0)) + ids.mapIndexed { i, id -> NarrativePlacement(id, 600, i * 100) },
                ids.map { NarrativeLink("a", it) }
            ),
            ids.associateWith { NarrativeCardData() } + ("a" to NarrativeCardData(outcomes = listOf("x"))), listOf("en")
        )
        val a = board.start
        assertTrue(a.outgoing.all { it.start.y < a.bounds.bottom })
        assertTrue(a.layout.outcomeY.single() > a.outgoing.last().start.y)
        val visible = Rect(500f, 0f, 900f, 300f)
        assertTrue(board.cardsIn(visible).size in 3..5)
    }

    @Test
    fun topCardGetsTheClick() {
        val board = board()
        val a = board["a"]!!
        val b = board["b"]!!
        board.move(b, Offset(20f, 10f))
        val point = Offset(120f, 50f)
        assertEquals(b, board.hit(point)?.node)
        board.raise(a)
        assertEquals(a, board.hit(point)?.node)
    }
}
