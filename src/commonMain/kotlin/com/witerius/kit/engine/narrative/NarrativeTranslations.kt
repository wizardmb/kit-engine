package com.witerius.kit.engine.narrative

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable

/** A language the game is translated to, `languages.json`. [code] is a tag such as `pt` or `pt-BR`. */
@Serializable
data class NarrativeLanguage(val code: String, val name: String)

/** Everything on a card that is translated. [outcomes] maps ids to texts. */
@Serializable
data class NarrativeCardText(
    val description: String = "",
    val speakerName: String = "",
    val speech: String = "",
    val outcomes: Map<String, String> = emptyMap(),
    /** See [NarrativeCard.task]. */
    val task: String = ""
)

/** Details of one card in all languages. [texts] are by codes of languages. */
data class NarrativeCardData(
    /** The same in all languages, because files of the card are named after it. */
    val title: String = "",
    val type: NarrativeCardType = NarrativeCardType.DIALOGUE,
    val separateStart: Boolean = false,
    /** For the authors, not for the player, so there is no translation. */
    val startCondition: String = "",
    /** See [NarrativeCard.eventId]. */
    val eventId: String = "",
    val speakerId: String = "",
    val outcomes: List<String> = emptyList(),
    val characters: List<String> = emptyList(),
    val items: List<String> = emptyList(),
    val locations: List<String> = emptyList(),
    val texts: Map<String, NarrativeCardText> = emptyMap(),
    /** By ids of outcomes, see [NarrativeOutcome.effects]. */
    val effects: Map<String, List<NarrativeEffect>> = emptyMap(),
    /** See [NarrativeCard.requirements]. */
    val requirements: List<NarrativeRequirement> = emptyList(),
    /** See [NarrativeCard.isFallback]. */
    val isFallback: Boolean = false,
    /** See [NarrativeCard.isRepeatable]. */
    val isRepeatable: Boolean = false,
    /** See [NarrativeCard.meetings]. */
    val meetings: List<Long> = emptyList(),
    val itemChanges: List<NarrativeItemAmount> = emptyList(),
    /** By ids of outcomes, see [NarrativeOutcome.itemChanges]. */
    val outcomeItems: Map<String, List<NarrativeItemAmount>> = emptyMap()
) {
    fun references(kind: NarrativeKind): List<String> = when (kind) {
        NarrativeKind.CHARACTER -> (listOf(speakerId) + characters).filter { it.isNotEmpty() }.distinct()
        NarrativeKind.ITEM -> items
        NarrativeKind.LOCATION -> locations
    }

    /** The speaker leaves the card if the id is not in [ids]. */
    fun withReferences(kind: NarrativeKind, ids: List<String>): NarrativeCardData = when (kind) {
        NarrativeKind.CHARACTER -> (if (speakerId.isEmpty() || speakerId in ids) this else withoutSpeaker()).copy(characters = ids)
        NarrativeKind.ITEM -> copy(items = ids)
        NarrativeKind.LOCATION -> copy(locations = ids)
    }

    /** The card mentions the entry, gives it or takes it. */
    internal fun uses(kind: NarrativeKind, id: String): Boolean =
        id in references(kind) || kind == NarrativeKind.ITEM && (itemChanges + outcomeItems.values.flatten()).any { it.item == id }

    internal fun without(kind: NarrativeKind, id: String): NarrativeCardData {
        val card = withReferences(kind, references(kind) - id)
        return if (kind != NarrativeKind.ITEM) card else card.copy(
            itemChanges = itemChanges.filter { it.item != id },
            outcomeItems = outcomeItems.mapValues { [_, list] -> list.filter { it.item != id } }.filterValues { it.isNotEmpty() }
        )
    }

    /** Fills the id and the name of the speaker in all languages at once. The previous speaker leaves the card. */
    internal fun withSpeaker(entry: NarrativeEntryData): NarrativeCardData = copy(
        speakerId = entry.id, characters = characters - setOf(speakerId, entry.id),
        texts = (texts.keys + entry.texts.keys).associateWith { code ->
            (texts[code] ?: NarrativeCardText()).copy(speakerName = entry.texts[code]?.name.orEmpty())
        }
    )

    internal fun withoutSpeaker(): NarrativeCardData = copy(
        speakerId = "", characters = characters - speakerId, texts = texts.mapValues { [_, text] -> text.copy(speakerName = "") }
    )

    /** The name follows the catalog, unless the card has a name of its own, such as "Stranger". */
    internal fun withRenamedSpeaker(old: NarrativeEntryData, new: NarrativeEntryData): NarrativeCardData {
        if (speakerId != new.id) return this
        val names = new.texts.filter { [code, text] ->
            val shown = texts[code]?.speakerName.orEmpty()
            shown == old.texts[code]?.name.orEmpty() && shown != text.name
        }
        return copy(texts = texts + names.mapValues { [code, text] -> (texts[code] ?: NarrativeCardText()).copy(speakerName = text.name) })
    }

    internal fun hasRelation(id: String): Boolean = requirements.any { it.relation == id } || effects.values.any { list -> list.any { it.relation == id } }

    internal fun withoutRelations(ids: Set<String>): NarrativeCardData = copy(
        effects = effects.mapValues { [_, list] -> list.filter { it.relation !in ids } }.filterValues { it.isNotEmpty() },
        requirements = requirements.filter { it.relation !in ids }
    )

    /** The card in the language [code]. A text without a translation comes from the first of [fallbacks] that has it. */
    fun inLanguage(code: String, fallbacks: List<String> = emptyList()): NarrativeCard {
        val sources = (listOf(code) + fallbacks).mapNotNull { texts[it] }
        fun text(of: (NarrativeCardText) -> String?) = sources.firstNotNullOfOrNull { source -> of(source)?.takeIf { it.isNotBlank() } }.orEmpty()
        val dialogue = NarrativeDialogue(text { it.speakerName }, speakerId, text { it.speech })
        return NarrativeCard(
            title, type, separateStart, startCondition, eventId, text { it.description },
            dialogue.takeIf { it != NarrativeDialogue() },
            outcomes.map { id -> NarrativeOutcome(id, text { it.outcomes[id] }, effects[id].orEmpty(), outcomeItems[id].orEmpty()) },
            characters, items, locations, text { it.task }, requirements, isFallback, isRepeatable, meetings, itemChanges
        )
    }

    /** Takes the texts of [card] as the language [code] and the rest as common. The other languages stay. */
    fun with(code: String, card: NarrativeCard): NarrativeCardData {
        val ids = card.outcomes.map { it.id }
        val text = NarrativeCardText(
            card.description, card.dialogue?.speakerName.orEmpty(), card.dialogue?.text.orEmpty(),
            card.outcomes.filter { it.text.isNotBlank() }.associate { it.id to it.text }, card.task
        )
        val others = texts.mapValues { [_, other] -> other.copy(outcomes = other.outcomes.filterKeys { it in ids }) } - code
        return NarrativeCardData(
            card.title, card.type, card.separateStart, card.startCondition, card.eventId, card.dialogue?.speakerId.orEmpty(), ids,
            card.characters, card.items, card.locations, if (text == NarrativeCardText()) others else others + (code to text),
            card.outcomes.filter { it.effects.isNotEmpty() }.associate { it.id to it.effects }, card.requirements, card.isFallback, card.isRepeatable, card.meetings,
            card.itemChanges, card.outcomes.filter { it.itemChanges.isNotEmpty() }.associate { it.id to it.itemChanges }
        )
    }
}

@Serializable
data class NarrativeEntryText(
    val name: String = "",
    val description: String = "",
    /** The picture for this language only. Null means the common one, [NarrativeEntryData.picture]. */
    val picture: String? = null
)

/** A character, an item or a location in all languages. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class NarrativeEntryData(
    val id: String,
    /** Path of the picture for all languages that have none of their own, see [NarrativeFiles.readPicture]. Empty if there is none. */
    val picture: String = "",
    val pictureType: NarrativePictureType = NarrativePictureType.SPRITE,
    /** Only for characters, see [NarrativeEntry.isUnique]. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val isUnique: Boolean = false,
    val texts: Map<String, NarrativeEntryText> = emptyMap()
) {
    fun inLanguage(code: String, fallbacks: List<String> = emptyList()): NarrativeEntry {
        val sources = (listOf(code) + fallbacks).mapNotNull { texts[it] }
        return NarrativeEntry(
            id, sources.map { it.name }.firstOrNull { it.isNotBlank() }.orEmpty(),
            sources.map { it.description }.firstOrNull { it.isNotBlank() }.orEmpty(),
            texts[code]?.picture ?: picture, pictureType, isUnique
        )
    }

    fun with(code: String, text: NarrativeEntryText): NarrativeEntryData =
        copy(texts = if (text == NarrativeEntryText()) texts - code else texts + (code to text))
}

/** Characters, items and locations that cards refer to, `catalog.json`. */
@Serializable
data class NarrativeCatalogData(
    val characters: List<NarrativeEntryData> = emptyList(),
    val items: List<NarrativeEntryData> = emptyList(),
    val locations: List<NarrativeEntryData> = emptyList()
) {
    fun entries(kind: NarrativeKind): List<NarrativeEntryData> = when (kind) {
        NarrativeKind.CHARACTER -> characters
        NarrativeKind.ITEM -> items
        NarrativeKind.LOCATION -> locations
    }

    fun find(kind: NarrativeKind, id: String): NarrativeEntryData? = entries(kind).find { it.id == id }

    fun with(kind: NarrativeKind, entries: List<NarrativeEntryData>): NarrativeCatalogData = when (kind) {
        NarrativeKind.CHARACTER -> copy(characters = entries)
        NarrativeKind.ITEM -> copy(items = entries)
        NarrativeKind.LOCATION -> copy(locations = entries)
    }

    fun inLanguage(code: String, fallbacks: List<String> = emptyList()): NarrativeCatalog {
        fun List<NarrativeEntryData>.translated() = map { it.inLanguage(code, fallbacks) }
        return NarrativeCatalog(characters.translated(), items.translated(), locations.translated())
    }
}
