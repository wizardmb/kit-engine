package com.witerius.kit.engine.narrative

/**
 * The saved progress of the player. Pass it to the editor, and the author can reset cards to play them again.
 * The records are those that [NarrativeRunner] reports, in the same order.
 *
 * A runner does not see the changes, so a game has to make a new one after the editor was open.
 */
interface NarrativeProgress {
    suspend fun load(): List<NarrativeRecord>

    /** Replaces everything [load] returns, all at once: after a failure the old records have to stay. */
    suspend fun save(history: List<NarrativeRecord>)
}

/** The [history] as if the player had never passed the card, see [NarrativeReset.of]. */
fun resetProgress(project: NarrativeProject, history: List<NarrativeRecord>, cardId: String): List<NarrativeRecord> =
    NarrativeReset.of(project, history, cardId).after

/** What happens to the progress when the card [cardId] is reset, see [of]. */
internal class NarrativeReset private constructor(
    val cardId: String,
    val before: List<NarrativeRecord>,
    val after: List<NarrativeRecord>,
    /** Cards that are no longer passed, or are passed fewer times, in the order the player came to them. */
    val cards: Set<String>,
    val relations: List<RelationReset>,
    val items: List<ItemReset>,
    val next: Next
) {
    class RelationReset(val characterId: String, val relationId: String, val from: Int, val to: Int)

    /** The player gets [amount] of the item back, or loses them if the number is below zero. */
    class ItemReset(val itemId: String, val amount: Int)

    /** What the card does when the game goes on. */
    enum class Next { OPENS, WAITS, UNKNOWN }

    val isEmpty: Boolean get() = before == after

    companion object {
        /**
         * Takes back all the times the player passed the card, and everything that could not have happened without them:
         * - the cards it led to, unless the player also came to them by a way that stays;
         * - changes of relations by the answers in all these cards, and the cards that opened only thanks to those changes;
         * - items that these cards gave or took;
         * - cards that would now lead somewhere else because of those changes, otherwise that place would open out of nowhere;
         * - counts of the events of these cards, otherwise the first meeting would never happen again.
         *   A count stays if a card that is still passed uses the same event, unless the number of the event matters to a reset card;
         * - items taken from the map, if the count of [NarrativeEventId.found] goes: they lie there again, otherwise nobody could find them.
         *
         * To find this out, the history is played twice side by side: as it was and without the steps taken back.
         */
        fun of(project: NarrativeProject, history: List<NarrativeRecord>, cardId: String): NarrativeReset {
            val old = NarrativeRunner(project)
            val new = NarrativeRunner(project)
            val links = project.graph.tabs.flatMap { it.links }.groupBy { it.from }
            val starts = project.graph.tabs.mapTo(HashSet()) { it.start }
            /** Cards that the steps lead to by links, whatever the conditions are. */
            val oldTargets = HashSet<String>()
            val newTargets = HashSet<String>()

            fun stays(id: String): Boolean {
                val card = project.cards[id]
                return when {
                    id == cardId -> false
                    card == null -> true
                    old.isExpected(id) -> new.isExpected(id)
                    // The author has changed the cards since then, so only the links can tell.
                    else -> id in starts || card.separateStart || id in newTargets || id !in oldTargets
                }
            }

            val kept = ArrayList<NarrativeRecord>()
            val removed = LinkedHashSet<String>()
            val lost = ArrayList<NarrativeRelationChange>()
            fun keep(record: NarrativeRecord) {
                new.replay(record)
                kept += record
            }

            val lostItems = ArrayList<NarrativeItemChange>()
            val changes = ArrayList<NarrativeRelationChange>()
            val itemChanges = ArrayList<NarrativeItemChange>()
            for (record in history) when (record) {
                is NarrativeEventCount -> kept += record
                is NarrativeRelationChange -> {
                    old.replay(record)
                    changes += record
                }
                is NarrativeItemChange -> itemChanges += record
                is NarrativeStep -> {
                    val own = if (record.outcome == null) 0 else changes.ownCount()
                    changes.dropLast(own).forEach(::keep)
                    val [ownItems, otherItems] = itemChanges.partition { it.cardId == record.cardId }
                    otherItems.forEach(::keep)
                    val isKept = stays(record.cardId) && old.nextAfter(record).containsAll(new.nextAfter(record, changes.takeLast(own)))
                    if (isKept) {
                        changes.takeLast(own).forEach(::keep)
                        ownItems.forEach(::keep)
                        keep(record)
                    } else {
                        lost += changes.takeLast(own)
                        lostItems += ownItems
                        removed += record.cardId
                    }
                    changes.clear()
                    itemChanges.clear()
                    old.replay(record)
                    for (link in links[record.cardId].orEmpty()) if (link.outcome == null || link.outcome == record.outcome) {
                        oldTargets += link.to
                        if (isKept) newTargets += link.to
                    }
                }
            }
            changes.forEach(::keep)
            itemChanges.forEach(::keep)

            val after = withoutCounts(project, kept, removed + cardId)
            lostItems += kept.filterIsInstance<NarrativeItemChange>() - after.filterIsInstance<NarrativeItemChange>().toSet()
            val relations = lost.map { it.characterId to it.relationId }.distinct().mapNotNull { [character, relation] ->
                val from = old.relation(character, relation) ?: return@mapNotNull null
                RelationReset(character, relation, from, new.relation(character, relation) ?: from).takeIf { it.from != it.to }
            }
            val items = lostItems.groupBy { it.itemId }.map { [item, list] -> ItemReset(item, -list.sumOf { it.amount }) }.filter { it.amount != 0 }
            val game = NarrativeRunner(project, after)
            val next = when {
                game.isOpen(cardId) -> Next.OPENS
                project.cards[cardId]?.eventId.orEmpty().isNotEmpty() && game.isExpected(cardId) -> Next.WAITS
                else -> Next.UNKNOWN
            }
            return NarrativeReset(cardId, history, after, removed, relations, items, next)
        }

        /** An answer changes every relation of one character at most once, right before its step. */
        private fun List<NarrativeRelationChange>.ownCount(): Int {
            val seen = HashSet<String>()
            return asReversed().takeWhile { it.characterId == last().characterId && seen.add(it.relationId) }.size
        }

        private fun withoutCounts(project: NarrativeProject, history: List<NarrativeRecord>, reset: Set<String>): List<NarrativeRecord> {
            val inUse = history.mapNotNullTo(HashSet()) { (it as? NarrativeStep)?.let { step -> project.cards[step.cardId]?.eventId } }
            val cards = reset.mapNotNull { project.cards[it] }.filter { it.eventId.isNotEmpty() }
            val numbered = cards.filter { it.meetings.isNotEmpty() }.mapTo(HashSet()) { it.eventId }
            val dropped = numbered + cards.map { it.eventId }.filter { it !in inUse }
            // Without a record the count would be restored from the steps that stay.
            val stays = history.filter {
                when (it) {
                    is NarrativeEventCount -> it.eventId !in dropped
                    is NarrativeItemChange -> it.mapItemId == null || NarrativeEventId.found(it.itemId) !in dropped
                    else -> true
                }
            }
            return stays + numbered.filter { it in inUse }.map { NarrativeEventCount(it, 0) }
        }
    }
}
