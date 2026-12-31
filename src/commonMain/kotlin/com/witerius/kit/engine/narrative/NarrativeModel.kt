package com.witerius.kit.engine.narrative

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class NarrativeCardType {
    @SerialName("dialogue") DIALOGUE,
    @SerialName("action") ACTION,
    @SerialName("event") EVENT
}

/** Details of one card, `cards/<id>/card.json`. The lists of people, items and locations hold ids from [NarrativeCatalog]. */
@Serializable
data class NarrativeCard(
    val title: String = "",
    val type: NarrativeCardType = NarrativeCardType.DIALOGUE,
    /** Starts a chain of its own when [startCondition] comes true. The main start is [NarrativeTab.start]. */
    val separateStart: Boolean = false,
    val startCondition: String = "",
    val description: String = "",
    val dialogue: NarrativeDialogue? = null,
    val outcomes: List<NarrativeOutcome> = emptyList(),
    val characters: List<String> = emptyList(),
    val items: List<String> = emptyList(),
    val locations: List<String> = emptyList()
) {
    fun references(kind: NarrativeKind): List<String> = when (kind) {
        NarrativeKind.CHARACTER -> characters
        NarrativeKind.ITEM -> items
        NarrativeKind.LOCATION -> locations
    }

    fun withReferences(kind: NarrativeKind, ids: List<String>): NarrativeCard = when (kind) {
        NarrativeKind.CHARACTER -> copy(characters = ids)
        NarrativeKind.ITEM -> copy(items = ids)
        NarrativeKind.LOCATION -> copy(locations = ids)
    }
}

@Serializable
data class NarrativeDialogue(val speakerName: String = "", val speakerId: String = "", val text: String = "")

/** An answer in a dialogue or a result of an action. Each one can lead to its own cards. */
@Serializable
data class NarrativeOutcome(val id: String, val text: String = "")

/** Leads from a card, or from one of its outcomes, to another card. */
@Serializable
data class NarrativeLink(val from: String, val to: String, val outcome: String? = null)

/** Where the top-left corner of a card is on the board. */
@Serializable
data class NarrativePlacement(val id: String, val x: Int, val y: Int)

/** A board of its own, such as the story, construction or upgrades. Links stay within a tab. */
@Serializable
data class NarrativeTab(
    val id: String,
    val name: String,
    /** The card this tab begins with. */
    val start: String,
    val cards: List<NarrativePlacement>,
    val links: List<NarrativeLink> = emptyList()
)

/** All tabs with the places of their cards and all links, `graph.json`. A card id is unique across the tabs. */
@Serializable
data class NarrativeGraph(val tabs: List<NarrativeTab>)

enum class NarrativeKind { CHARACTER, ITEM, LOCATION }

@Serializable
data class NarrativeEntry(
    val id: String,
    val name: String = "",
    val description: String = "",
    /** Path of the picture inside the narrative folder. */
    val icon: String? = null
)

/** Characters, items and locations that cards refer to, `catalog.json`. */
@Serializable
data class NarrativeCatalog(
    val characters: List<NarrativeEntry> = emptyList(),
    val items: List<NarrativeEntry> = emptyList(),
    val locations: List<NarrativeEntry> = emptyList()
) {
    fun entries(kind: NarrativeKind): List<NarrativeEntry> = when (kind) {
        NarrativeKind.CHARACTER -> characters
        NarrativeKind.ITEM -> items
        NarrativeKind.LOCATION -> locations
    }

    fun find(kind: NarrativeKind, id: String): NarrativeEntry? = entries(kind).find { it.id == id }

    fun with(kind: NarrativeKind, entries: List<NarrativeEntry>): NarrativeCatalog = when (kind) {
        NarrativeKind.CHARACTER -> copy(characters = entries)
        NarrativeKind.ITEM -> copy(items = entries)
        NarrativeKind.LOCATION -> copy(locations = entries)
    }
}
