package com.witerius.kit.engine.narrative

import androidx.compose.runtime.mutableStateListOf

/** The player passed the card [cardId] of the tab [tab], with the answer [outcome] if the card has answers. */
data class NarrativeStep(val tab: String, val cardId: String, val outcome: String? = null)

/** A card in the game: on the screen or waiting for its event. */
class NarrativeRunningCard internal constructor(val tab: String, val id: String, val data: NarrativeCardData)

/**
 * Plays the cards in the game. The game tells what happened with [emit], shows [current] and answers with [choose].
 *
 * - An event opens the cards with its id: starts that the player has not passed yet, and cards that a passed card leads to.
 * - A passed card opens all the cards it leads to, by the link of the chosen answer and by the link of the card itself.
 *   A card with an event id waits for the event instead.
 * - A waiting card of the type [NarrativeCardType.ACTION] is a task for the player, see [tasks].
 * - A card with nothing to show passes by itself. A task without a line and answers does so when its event happens.
 *
 * Not thread-safe, use it on the UI thread. [current] and [tasks] are Compose state.
 *
 * @param passed what [onPass] reported before, in the same order. Everything else is restored from it
 * @param onPass save the step here
 */
class NarrativeRunner(
    project: NarrativeProject,
    passed: List<NarrativeStep> = emptyList(),
    private val onPass: (NarrativeStep) -> Unit = {}
) {
    private val cards = LinkedHashMap<String, NarrativeRunningCard>()
    private val starts = HashSet<String>()
    private val links = HashMap<String, List<NarrativeLink>>()
    private val passedIds = HashSet<String>()

    private val opened = mutableStateListOf<NarrativeRunningCard>()
    private val waiting = mutableStateListOf<NarrativeRunningCard>()

    /** The card to show, or null if there is none. */
    val current: NarrativeRunningCard? get() = opened.firstOrNull()

    /** What the player has to do now. */
    val tasks: List<NarrativeRunningCard> get() = waiting.filter { it.data.type == NarrativeCardType.ACTION }

    init {
        for (tab in project.graph.tabs) {
            for (place in tab.cards) {
                val card = NarrativeRunningCard(tab.name, place.id, project.cards.getValue(place.id))
                cards[place.id] = card
                if (place.id == tab.start || card.data.separateStart) starts += place.id
            }
            links += tab.links.groupBy { it.from }
        }
        // Cards may have been deleted since the steps were saved.
        val next = LinkedHashSet<NarrativeRunningCard>()
        for (step in passed) {
            val card = cards[step.cardId] ?: continue
            passedIds += card.id
            next -= card
            next += nextOf(card, step.outcome)
        }
        follow(next, HashSet())
    }

    /** Tells that something happened in the game. Returns true if some card was waiting for it. */
    fun emit(eventId: String): Boolean {
        if (eventId.isEmpty()) return false
        // The list is ready before the first card opens: one event does not open two cards of a chain in a row.
        val found = cards.values.filter {
            it.data.eventId == eventId && it !in opened && (it in waiting || it.id in starts && it.id !in passedIds)
        }
        waiting -= found.toSet()
        for (card in found) open(card, HashSet())
        return found.isNotEmpty()
    }

    /** Passes the [current] card with one of its answers, or without one if it has none. */
    fun choose(outcome: String? = null) {
        val card = checkNotNull(current) { "There is no open card" }
        require(if (outcome == null) card.data.outcomes.isEmpty() else outcome in card.data.outcomes) { "Card ${card.id} has no answer $outcome" }
        opened.removeAt(0)
        pass(card, outcome, HashSet())
    }

    private fun open(card: NarrativeRunningCard, silent: MutableSet<String>) {
        if (!card.data.isSilent) opened += card
        // Silent cards may lead to each other in a circle.
        else if (silent.add(card.id)) pass(card, null, silent)
    }

    private fun pass(card: NarrativeRunningCard, outcome: String?, silent: MutableSet<String>) {
        passedIds += card.id
        onPass(NarrativeStep(card.tab, card.id, outcome))
        follow(nextOf(card, outcome), silent)
    }

    private fun follow(next: Collection<NarrativeRunningCard>, silent: MutableSet<String>) {
        for (card in next) {
            if (card in opened || card in waiting) continue
            if (card.data.eventId.isEmpty()) open(card, silent) else waiting += card
        }
    }

    private fun nextOf(card: NarrativeRunningCard, outcome: String?): List<NarrativeRunningCard> {
        val own = links[card.id].orEmpty()
        val chosen = if (outcome == null) emptyList() else own.filter { it.outcome == outcome }
        return (chosen + own.filter { it.outcome == null }).mapNotNull { cards[it.to] }.distinct()
    }

    /** There is nothing to show in any language. The description of a task is shown while it waits. */
    private val NarrativeCardData.isSilent: Boolean
        get() = outcomes.isEmpty() && texts.values.all {
            it.speech.isBlank() && (type == NarrativeCardType.ACTION || it.description.isBlank())
        }
}
