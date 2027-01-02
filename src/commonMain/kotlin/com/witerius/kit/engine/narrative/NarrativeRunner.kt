package com.witerius.kit.engine.narrative

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import com.witerius.kit.engine.items.MapItem

/** One line of the progress of the player. The game saves them in the order they come. */
sealed interface NarrativeRecord

/** The player passed the card [cardId] of the tab [tab], with the answer [outcome] if the card has answers. */
data class NarrativeStep(val tab: String, val cardId: String, val outcome: String? = null) : NarrativeRecord

/** The value [relationId] of the character changed by [amount]. */
data class NarrativeRelationChange(val characterId: String, val relationId: String, val amount: Int) : NarrativeRecord

/**
 * The card gave the player [amount] of the item, or took them if the number is below zero. Comes right before the step of the card.
 * The game decides what to do if the player has too few.
 *
 * The player also takes items from the map, see [NarrativeRunner.take]. Then there is no step, and [mapItemId] tells the place.
 *
 * @param cardId keep it as it is, whatever is in it
 */
data class NarrativeItemChange(val cardId: String, val itemId: String, val amount: Int) : NarrativeRecord {
    /** The id of the [MapItem], or null if a card changed the number. */
    val mapItemId: String? get() = cardId.takeIf { it.startsWith(MAP) }?.removePrefix(MAP)

    internal companion object {
        // No id of a card can have a colon.
        private const val MAP = "map:"

        fun of(item: MapItem) = NarrativeItemChange(MAP + item.id, item.item, item.amount)
    }
}

/** The event happened [count] times by now. Only the last record of every event is needed, its place among the others does not matter. */
data class NarrativeEventCount(val eventId: String, val count: Long) : NarrativeRecord

/** A card in the game: on the screen or waiting for its event. */
class NarrativeRunningCard internal constructor(val tab: String, val id: String, val data: NarrativeCardData)

/**
 * Plays the cards in the game. The game tells what happened with [emit], shows [current] and answers with [choose].
 *
 * - An event opens the cards with its id: starts that the player has not passed yet, and cards that a passed card leads to.
 * - A passed card opens all the cards it leads to, by the link of the chosen answer and by the link of the card itself.
 *   A card with an event id waits for the event instead.
 * - A repeatable card is not used up: once the story has come to it, its event opens it again and again, with all that follows.
 *   It opens only if the event opens no other card. Of several ones, it is the last that the story came to and whose requirements are met.
 * - Every event is counted, see [count]. A start that tells meetings apart leads to the card for this number of the event,
 *   or to the one for all the other numbers. The latter gives way to other cards with the same event, as a repeatable card does.
 * - A waiting card of the type [NarrativeCardType.ACTION] is a task for the player, see [tasks].
 * - A card with nothing to show passes by itself. A task without a narration, a line and answers does so when its event happens.
 *
 * - An answer changes relations of the character of the card. A card whose requirements are not met does not open:
 *   a linked one is skipped, and one with an event waits for the event to happen again. A task checks them when it is given.
 * - A card and its answers may give items and take them, see [NarrativeItemChange].
 * - Items on the map are taken with [take], which sends the event [NarrativeEventId.found]. The player may find a thing before
 *   being asked for it. So a card that waits for this event opens at once if the player still has one that no card has waited for.
 * - A fallback card opens only if none of the other cards after the same answer does. Cards that wait for their events do not count.
 *
 * Not thread-safe, use it on the UI thread. [current], [tasks], [items] and [relation] are Compose state.
 *
 * @param history what [onRecord] reported before, in the same order. Everything else is restored from it
 * @param onRecord save the record here
 */
class NarrativeRunner(
    project: NarrativeProject,
    history: List<NarrativeRecord> = emptyList(),
    private val onRecord: (NarrativeRecord) -> Unit = {}
) {
    private val cards = LinkedHashMap<String, NarrativeRunningCard>()
    private val starts = HashSet<String>()
    private val links = HashMap<String, List<NarrativeLink>>()
    private val passedIds = HashSet<String>()
    /** Empty if relations are off. */
    private val relations = project.relations.takeIf { it.isEnabled }?.parameters.orEmpty().associateBy { it.id }
    /** By ids of the character and of the relation. */
    private val values = mutableStateMapOf<Pair<String, String>, Int>()

    private val opened = mutableStateListOf<NarrativeRunningCard>()
    private val waiting = mutableStateListOf<NarrativeRunningCard>()

    private val counts = mutableStateMapOf<String, Long>()

    private val amounts = mutableStateMapOf<String, Int>()

    /**
     * How many of each item the player has, by what the cards gave and took and by what was taken from the map.
     * Items that the game itself gave or spent are not counted.
     */
    val items: Map<String, Int> get() = amounts

    /** Ids of the items on the map that the player has taken. */
    private val taken = HashSet<String>()

    /** How many times the events [NarrativeEventId.found] happened and no card has passed because of them yet. */
    private val unclaimed = HashMap<String, Int>()

    /** Repeatable cards that the story has come to, the latest at the end. */
    private val repeated = LinkedHashSet<NarrativeRunningCard>()

    /** Cards that the steps of the history lead to. They open or begin to wait when all of it is restored. */
    private val expected = LinkedHashSet<NarrativeRunningCard>()

    /** The card to show, or null if there is none. */
    val current: NarrativeRunningCard? get() = opened.firstOrNull()

    /** What the player has to do now. */
    val tasks: List<NarrativeRunningCard> get() = waiting.filter { it.data.type == NarrativeCardType.ACTION }

    init {
        for (tab in project.graph.tabs) {
            for (place in tab.cards) {
                val card = NarrativeRunningCard(tab.name, place.id, project.cards.getValue(place.id))
                cards[place.id] = card
                if (place.id == tab.start || card.data.separateStart) {
                    if (card.data.repeats) repeated += card else starts += place.id
                }
            }
            links += tab.links.groupBy { it.from }
        }
        history.forEach(::replay)
        // The progress may be older than the counts.
        val opened = history.mapNotNull { (it as? NarrativeStep)?.let { step -> cards[step.cardId] }?.data?.eventId }.filter { it.isNotEmpty() }
        for ([eventId, count] in opened.groupingBy { it }.eachCount()) if (eventId !in counts) counts[eventId] = count.toLong()
        follow(expected.toList(), HashSet())
    }

    /** Repeats what happened before. Nothing opens, see [isExpected]. */
    internal fun replay(record: NarrativeRecord) {
        when (record) {
            is NarrativeEventCount -> counts[record.eventId] = record.count
            is NarrativeRelationChange -> change(record.characterId, record.relationId, record.amount)
            is NarrativeItemChange -> receive(record)
            is NarrativeStep -> {
                // Cards may have been deleted since the steps were saved.
                val card = cards[record.cardId] ?: return
                claim(card)
                passedIds += card.id
                expected -= card
                expected += withoutRepeated(nextOf(card, record.outcome))
            }
        }
    }

    /** Ids of the cards that the step would lead to right after the [changes]. Nothing is replayed. */
    internal fun nextAfter(step: NarrativeStep, changes: List<NarrativeRelationChange> = emptyList()): Set<String> {
        val card = cards[step.cardId] ?: return emptySet()
        val old = values.toMap()
        changes.forEach(::replay)
        val next = nextOf(card, step.outcome).mapTo(HashSet()) { it.id }
        values.clear()
        values.putAll(old)
        return next
    }

    /** After the steps in [replay] the player could pass this card. */
    internal fun isExpected(cardId: String): Boolean {
        val card = cards[cardId] ?: return false
        return card in expected || card in repeated || cardId in starts && cardId !in passedIds
    }

    internal fun isOpen(cardId: String): Boolean = opened.any { it.id == cardId }

    /** How many times the event has happened, whether or not any card waited for it. */
    fun count(eventId: String): Long = counts[eventId] ?: 0

    /** Tells that something happened in the game. Returns true if some card was waiting for it. */
    fun emit(eventId: String): Boolean {
        if (eventId.isEmpty()) return false
        val number = count(eventId) + 1
        counts[eventId] = number
        onRecord(NarrativeEventCount(eventId, number))
        // The list is ready before the first card opens: one event does not open two cards of a chain in a row.
        val once = cards.values.filter {
            it.data.eventId == eventId && it !in opened && (it in waiting || it.id in starts && it.id !in passedIds || it in repeated && number in it.data.meetings) &&
                (it in waiting && it.data.type == NarrativeCardType.ACTION || meetsRequirements(it)) && leadsOn(it, number)
        }
        val found = once.ifEmpty {
            listOfNotNull(repeated.lastOrNull { it.data.eventId == eventId && it !in opened && meetsRequirements(it) && leadsOn(it, number) })
        }
        waiting -= found.toSet()
        for (card in found) open(card, HashSet())
        return found.isNotEmpty()
    }

    /** The player has taken this item from the map, in this game or before it was saved. */
    fun isTaken(item: MapItem): Boolean = item.id in taken

    /** Gives the player an item from the map and sends [NarrativeEventId.found]. Returns false if it was taken before. */
    fun take(item: MapItem): Boolean {
        if (isTaken(item)) return false
        val change = NarrativeItemChange.of(item)
        receive(change)
        onRecord(change)
        emit(NarrativeEventId.found(item.item))
        return true
    }

    private fun receive(change: NarrativeItemChange) {
        // Nobody can give away more than they have.
        amounts[change.itemId] = ((amounts[change.itemId] ?: 0).toLong() + change.amount).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
        if (amounts[change.itemId] == 0) amounts -= change.itemId
        if (taken.add(change.mapItemId ?: return)) NarrativeEventId.found(change.itemId).let { unclaimed[it] = (unclaimed[it] ?: 0) + 1 }
    }

    private fun claim(card: NarrativeRunningCard) {
        unclaimed[card.data.eventId]?.let { unclaimed[card.data.eventId] = (it - 1).coerceAtLeast(0) }
    }

    /** What the card waits for has happened already: the player found the item before and has not given it away. */
    private fun isFound(card: NarrativeRunningCard): Boolean {
        val item = NarrativeEventId.foundItem(card.data.eventId) ?: return false
        return (unclaimed[card.data.eventId] ?: 0) > 0 && item in amounts && (card.data.type == NarrativeCardType.ACTION || meetsRequirements(card))
    }

    /** Passes the [current] card with one of its answers, or without one if it has none. */
    fun choose(outcome: String? = null) {
        val card = checkNotNull(current) { "There is no open card" }
        require(if (outcome == null) card.data.outcomes.isEmpty() else outcome in card.data.outcomes) { "Card ${card.id} has no answer $outcome" }
        // Before the step, so that the requirements of the next cards see the same values when everything is restored.
        for (effect in card.data.effects[outcome].orEmpty()) changeRelation(card.data.speakerId, effect.relation, effect.amount)
        opened.removeAt(0)
        pass(card, outcome, HashSet())
    }

    /** How the character feels about the main character. Null if there is no such relation or relations are off. */
    fun relation(characterId: String, relationId: String): Int? {
        val relation = relations[relationId] ?: return null
        return values[characterId to relationId] ?: relation.start
    }

    /** Adds [amount] and stays within the limits of the relation. Does nothing if there is no such relation or relations are off. */
    fun changeRelation(characterId: String, relationId: String, amount: Int) {
        if (characterId.isEmpty()) return
        val changed = change(characterId, relationId, amount)
        if (changed != 0) onRecord(NarrativeRelationChange(characterId, relationId, changed))
    }

    /** Returns how much the value really changed. */
    private fun change(characterId: String, relationId: String, amount: Int): Int {
        val old = relation(characterId, relationId) ?: return 0
        val limits = relations.getValue(relationId)
        val new = (old.toLong() + amount).coerceIn(limits.min.toLong(), limits.max.toLong()).toInt()
        values[characterId to relationId] = new
        return new - old
    }

    private fun meetsRequirements(card: NarrativeRunningCard): Boolean = card.data.speakerId.isEmpty() ||
        card.data.requirements.all { requirement -> relation(card.data.speakerId, requirement.relation)?.let(requirement::isMetBy) ?: true }

    private fun open(card: NarrativeRunningCard, silent: MutableSet<String>) {
        if (card.data.meetings.isNotEmpty()) pass(card, card.data.exitAt(count(card.data.eventId)), silent)
        else if (!card.data.isSilent) opened += card
        // Silent cards may lead to each other in a circle.
        else if (silent.add(card.id)) pass(card, null, silent)
    }

    private fun pass(card: NarrativeRunningCard, outcome: String?, silent: MutableSet<String>) {
        passedIds += card.id
        claim(card)
        for (change in itemChanges(card, outcome)) {
            receive(change)
            onRecord(change)
        }
        onRecord(NarrativeStep(card.tab, card.id, outcome))
        follow(nextOf(card, outcome), silent)
    }

    private fun itemChanges(card: NarrativeRunningCard, outcome: String?): List<NarrativeItemChange> {
        if (card.data.meetings.isNotEmpty()) return emptyList()
        val all = card.data.itemChanges + card.data.outcomeItems[outcome].orEmpty()
        return all.groupBy { it.item }.map { [item, changes] -> NarrativeItemChange(card.id, item, changes.sumOf { it.amount }) }.filter { it.amount != 0 }
    }

    private fun follow(next: Collection<NarrativeRunningCard>, silent: MutableSet<String>) {
        for (card in withoutRepeated(next)) {
            if (card in opened || card in waiting) continue
            if (card.data.eventId.isEmpty() || isFound(card)) open(card, silent) else waiting += card
        }
    }

    /** Repeatable cards do not open or wait like the others, the story only remembers that it has come to them. */
    private fun withoutRepeated(next: Collection<NarrativeRunningCard>): List<NarrativeRunningCard> {
        val [repeatable, others] = next.partition { it.data.repeats }
        repeated -= repeatable.toSet()
        repeated += repeatable
        return others
    }

    private fun nextOf(card: NarrativeRunningCard, outcome: String?): List<NarrativeRunningCard> {
        val own = links[card.id].orEmpty()
        val chosen = if (outcome == null) emptyList() else own.filter { it.outcome == outcome }
        val fitting = (chosen + own.filter { it.outcome == null }).mapNotNull { cards[it.to] }.distinct()
            // A card with an event checks its requirements when the event happens.
            .filter { it.data.waitsForEvent || meetsRequirements(it) }
        val needsFallback = fitting.all { it.data.waitsForEvent || it.data.isFallback }
        return if (needsFallback) fitting else fitting.filter { it.data.waitsForEvent || !it.data.isFallback }
    }

    /** A start that tells meetings apart may have no card for this one. */
    private fun leadsOn(card: NarrativeRunningCard, number: Long): Boolean =
        card.data.meetings.isEmpty() || card.data.exitAt(number).let { exit -> links[card.id].orEmpty().any { it.outcome == null || it.outcome == exit } }

    /** There is nothing to show in any language. The text of a task is shown while it waits. */
    private val NarrativeCardData.isSilent: Boolean
        get() = outcomes.isEmpty() && texts.values.all { it.speech.isBlank() && it.description.isBlank() }
}
