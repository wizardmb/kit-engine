package com.witerius.kit.engine.narrative

import androidx.compose.ui.geometry.Offset

/**
 * Cards taken from a board together with the links between them. They do not change with the originals, which may even be deleted.
 *
 * Links to other cards are left out. Every start becomes a separate one, because a tab has only one main start, and loses its event id:
 * otherwise one event would open both the original and the copy.
 */
internal class CopiedCards private constructor(
    val cards: List<Copied>,
    /** Between [cards], with ids of the originals. */
    val links: List<NarrativeLink>,
    /** How many starts have lost their event ids. */
    val startsWithoutEvent: Int
) {
    /** [offset] is from the top-left corner of the whole group. */
    class Copied(val id: String, val data: NarrativeCardData, val offset: Offset)

    val size get() = cards.size

    /** Centre of the corners of the cards, from the top-left corner of the group. */
    val middle = Offset((cards.maxOf { it.offset.x } + CardLayout.WIDTH) / 2, cards.maxOf { it.offset.y } / 2)

    fun map(change: (NarrativeCardData) -> NarrativeCardData) =
        CopiedCards(cards.map { Copied(it.id, change(it.data), it.offset) }, links, startsWithoutEvent)

    companion object {
        /** [nodes] must not be empty. */
        fun of(nodes: Collection<CardNode>, mainStartId: String): CopiedCards {
            val corner = Offset(nodes.minOf { it.position.x }, nodes.minOf { it.position.y })
            val ids = nodes.mapTo(HashSet()) { it.id }
            fun isStart(node: CardNode) = node.id == mainStartId || node.data.separateStart
            return CopiedCards(
                nodes.map { Copied(it.id, if (isStart(it)) it.data.copy(separateStart = true, eventId = "") else it.data, it.position - corner) },
                nodes.flatMap { node -> node.outgoing.map { it.link }.filter { it.to in ids } },
                nodes.count { isStart(it) && it.data.eventId.isNotEmpty() }
            )
        }
    }
}
