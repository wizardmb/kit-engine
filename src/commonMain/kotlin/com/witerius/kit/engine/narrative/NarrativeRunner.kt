package com.witerius.kit.engine.narrative

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf

/** One line of the progress of the player. The game saves them in the order they come. */
sealed interface NarrativeRecord

/** The player passed the card [cardId] of the tab [tab], with the answer [outcome] if the card has answers. */
data class NarrativeStep(val tab: String, val cardId: String, val outcome: String? = null) : NarrativeRecord

/** The value [relationId] of the character changed by [amount]. */
data class NarrativeRelationChange(val characterId: String, val relationId: String, val amount: Int) : NarrativeRecord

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
 * - A fallback card opens only if none of the other cards after the same answer does. Cards that wait for their events do not count.
 *
 * Not thread-safe, use it on the UI thread. [current], [tasks] and [relation] are Compose state.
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

    /** Repeatable cards that the story has come to, the latest at the end. */
    private val repeated = LinkedHashSet<NarrativeRunningCard>()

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
        // Cards may have been deleted since the steps were saved.
        val next = LinkedHashSet<NarrativeRunningCard>()
        // The progress may be older than the counts.
        val opened = HashMap<String, Long>()
        for (record in history) when (record) {
            is NarrativeEventCount -> counts[record.eventId] = record.count
            is NarrativeRelationChange -> change(record.characterId, record.relationId, record.amount)
            is NarrativeStep -> {
                val card = cards[record.cardId] ?: continue
                passedIds += card.id
                if (card.data.eventId.isNotEmpty()) opened[card.data.eventId] = (opened[card.data.eventId] ?: 0) + 1
                next -= card
                next += withoutRepeated(nextOf(card, record.outcome))
            }
        }
        for ([eventId, count] in opened) if (eventId !in counts) counts[eventId] = count
        follow(next, HashSet())
    }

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
        onRecord(NarrativeStep(card.tab, card.id, outcome))
        follow(nextOf(card, outcome), silent)
    }

    private fun follow(next: Collection<NarrativeRunningCard>, silent: MutableSet<String>) {
        for (card in withoutRepeated(next)) {
            if (card in opened || card in waiting) continue
            if (card.data.eventId.isEmpty()) open(card, silent) else waiting += card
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
