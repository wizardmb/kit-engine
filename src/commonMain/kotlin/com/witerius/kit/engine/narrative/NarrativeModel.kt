package com.witerius.kit.engine.narrative

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class NarrativeCardType {
    @SerialName("dialogue") DIALOGUE,
    @SerialName("action") ACTION,
    @SerialName("event") EVENT
}

/** A card in one language, see [NarrativeCardData.inLanguage]. The lists of people, items and locations hold ids from [NarrativeCatalog]. */
@Serializable
data class NarrativeCard(
    val title: String = "",
    val type: NarrativeCardType = NarrativeCardType.DIALOGUE,
    /** Starts a chain of its own when its event happens. The main start is [NarrativeTab.start]. */
    val separateStart: Boolean = false,
    /** What has to happen for the card to start, in the words of the author. */
    val startCondition: String = "",
    /** The same for the code of the game, see [NarrativeEventId]. Several cards may wait for one event. */
    val eventId: String = "",
    /** What the narrator tells the player before the line of a character. */
    val description: String = "",
    val dialogue: NarrativeDialogue? = null,
    val outcomes: List<NarrativeOutcome> = emptyList(),
    /** Files made before cards had one character may list more of them. The editor does not add any. */
    val characters: List<String> = emptyList(),
    val items: List<String> = emptyList(),
    val locations: List<String> = emptyList(),
    /** What the player has to do. Only for [NarrativeCardType.ACTION]. */
    val task: String = "",
    /** The card opens only if all of them are met. They are about its character. */
    val requirements: List<NarrativeRequirement> = emptyList(),
    /** Opens only if no other card opens after the same answer. A card that waits for its event does not count and cannot be a fallback. */
    val isFallback: Boolean = false,
    /** Opens every time its event happens, not once. Only for a card that waits for an event, see [NarrativeRunner]. */
    val isRepeatable: Boolean = false,
    /**
     * Numbers of meetings with cards of their own, usually only the first one. Empty if the start does not tell meetings apart.
     * Otherwise it shows nothing by itself: every time its event happens, it opens the card for this number or the one for all the other numbers.
     */
    val meetings: List<Long> = emptyList(),
    /** What the player gets or gives away when the card is passed, with any answer. A start that tells meetings apart does not do it. */
    val itemChanges: List<NarrativeItemAmount> = emptyList()
) {
    fun references(kind: NarrativeKind): List<String> = when (kind) {
        NarrativeKind.CHARACTER -> (listOf(dialogue?.speakerId.orEmpty()) + characters).filter { it.isNotEmpty() }.distinct()
        NarrativeKind.ITEM -> items
        NarrativeKind.LOCATION -> locations
    }

    fun withReferences(kind: NarrativeKind, ids: List<String>): NarrativeCard = when (kind) {
        NarrativeKind.CHARACTER -> copy(characters = ids)
        NarrativeKind.ITEM -> copy(items = ids)
        NarrativeKind.LOCATION -> copy(locations = ids)
    }
}

/** A card has one character, who says the line. An answer of somebody else is the next card. */
@Serializable
data class NarrativeDialogue(val speakerName: String = "", val speakerId: String = "", val text: String = "")

/** An answer in a dialogue or a result of an action. Each one can lead to its own cards. */
@Serializable
data class NarrativeOutcome(
    val id: String,
    val text: String = "",
    /** What the answer changes in the character of the card. */
    val effects: List<NarrativeEffect> = emptyList(),
    /** What the player gets or gives away with the answer. */
    val itemChanges: List<NarrativeItemAmount> = emptyList()
)

/** The player gets [amount] of the item, or gives it away if the number is below zero. */
@Serializable
data class NarrativeItemAmount(val item: String, val amount: Int = 1)

/** Leads from a card, or from one of its outcomes, to another card. */
@Serializable
data class NarrativeLink(val from: String, val to: String, val outcome: String? = null)

/** Where the top-left corner of a card is on the board. */
@Serializable
data class NarrativePlacement(
    val id: String,
    val x: Int,
    val y: Int,
    /** Name of the folder of the card. A game cannot list its resources, so it finds the card by this name. */
    val folder: String = id
)

/** A board of its own, such as the story, construction or upgrades. Links stay within a tab. */
@Serializable
data class NarrativeTab(
    /** Unique. It is also the name of the folder of the tab. */
    val name: String,
    /** The card this tab begins with. */
    val start: String,
    val cards: List<NarrativePlacement>,
    val links: List<NarrativeLink> = emptyList()
)

/** All tabs with the places of their cards and all links. A card id is unique across the tabs. */
@Serializable
data class NarrativeGraph(val tabs: List<NarrativeTab>)

enum class NarrativeKind { CHARACTER, ITEM, LOCATION }

/** What the picture of an entry is. A location usually has a screenshot instead of a sprite. */
@Serializable
enum class NarrativePictureType {
    @SerialName("sprite") SPRITE,
    @SerialName("screenshot") SCREENSHOT
}

@Serializable
data class NarrativeEntry(
    val id: String,
    val name: String = "",
    val description: String = "",
    /** Path of the picture, see [NarrativeFiles.readPicture]. Empty if there is none. */
    val picture: String = "",
    val pictureType: NarrativePictureType = NarrativePictureType.SPRITE,
    /** The only one of its kind in the world. A mark for the game: the editor and the runner do not use it. */
    val isUnique: Boolean = false
)

/** Characters, items and locations in one language, see [NarrativeCatalogData.inLanguage]. */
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
