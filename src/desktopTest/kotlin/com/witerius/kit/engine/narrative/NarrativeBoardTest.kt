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
        NarrativeTab("t", "T", "a", listOf(NarrativePlacement("a", 0, 0), NarrativePlacement("b", 600, 0))),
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
                "t", "T", "a", listOf(NarrativePlacement("a", 0, 0)) + ids.mapIndexed { i, id -> NarrativePlacement(id, 600, i * 100) },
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
