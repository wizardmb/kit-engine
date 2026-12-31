package com.witerius.kit.engine.narrative

import kotlin.random.Random
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The folder with the narrative. Paths are relative and use `/`. */
interface NarrativeFiles {
    /** Returns null if there is no such file. */
    fun read(path: String): ByteArray?
    /** Replaces the file as a whole, so that a failure leaves the old one. */
    fun write(path: String, bytes: ByteArray)
    /** Deletes a file or a folder with everything in it. */
    fun delete(path: String)
    /** Renames a file or a folder. Fails if [to] is taken. */
    fun move(from: String, to: String)
    /** Names of files and folders in the folder [path]. They only help to restore what is missing, so an empty list will do. */
    fun list(path: String): List<String> = emptyList()

    /** Reads a picture by the path that an entry keeps. Such paths may start from a folder of their own. */
    fun readPicture(path: String): ByteArray? = read(path)
    /** Turns what the user typed or picked into the path to keep. Copies the picture if the game cannot reach it. */
    fun importPicture(path: String): String = path
    /** The path to keep for a picture that lies at [path] in the narrative folder. */
    fun pictureInside(path: String): String = path
}

class NarrativeFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

class NarrativeProject(
    val graph: NarrativeGraph,
    val cards: Map<String, NarrativeCardData>,
    val catalog: NarrativeCatalogData,
    /** Never empty. */
    val languages: List<NarrativeLanguage>,
    /** Something was missing or is in an old format, so everything should be saved again. */
    val isOutdated: Boolean = false,
    /** Cards whose files are gone. They are empty now. */
    val recreated: Set<String> = emptySet(),
    /** Cards that still lie in the folder of the old format. */
    internal val oldCards: List<String> = emptyList()
)

/**
 * Reads and writes the narrative as JSON:
 * - `graph.json`: names of the tabs in their order
 * - `tabs/<name>/tab.json`: places of the cards and links of one tab
 * - `tabs/<name>/cards/<id>/card.json`: everything on a card that is common to all languages
 * - `tabs/<name>/cards/<id>/<id>_<title>_<language>.json`: texts of the card in one language
 * - `languages.json`: languages of the game
 * - `catalog.json`: characters, items and locations with paths of their pictures
 */
class NarrativeStore(private val files: NarrativeFiles) {

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
        encodeDefaults = true
        explicitNulls = false
    }

    /**
     * Returns null if there is no narrative yet. Writes nothing.
     * Missing files are replaced with new content, and links stay. If a file is there but is damaged,
     * throws [NarrativeFormatException], because the next save would lose its content for good.
     */
    fun load(): NarrativeProject? = Loader().load()

    private inner class Loader {
        private val cards = LinkedHashMap<String, NarrativeCardData>()
        /** Cards from before the translations. */
        private val untranslated = HashMap<String, NarrativeCard>()
        private val recreated = LinkedHashSet<String>()
        private val oldCards = ArrayList<String>()
        /** Codes that the cards mention. */
        private val mentioned = LinkedHashSet<String>()
        private var isOutdated = false

        fun load(): NarrativeProject? {
            val graphFile = readJson(GRAPH)
            val saved = read(LANGUAGES, ListSerializer(NarrativeLanguage.serializer()))
            if (saved != null) {
                if (saved.isEmpty()) throw NarrativeFormatException("$LANGUAGES: there are no languages")
                if (saved.distinctBy { it.code }.size != saved.size) throw NarrativeFormatException("$LANGUAGES: a language is listed twice")
            }
            val codes = (saved ?: DEFAULT_LANGUAGES).map { it.code }
            val hasOldGraph = graphFile != null && isOldGraph(graphFile)
            val tabs = when {
                graphFile == null -> {
                    isOutdated = true
                    files.list(TABS).filter(NarrativeNames::isValid).ifEmpty { return null }.map(::readTab)
                }
                hasOldGraph -> oldTabs(decode(GRAPH, OldGraph.serializer(), graphFile))
                else -> {
                    val names = decode(GRAPH, TabList.serializer(), graphFile).tabs
                    for (name in names) if (!NarrativeNames.isValid(name)) damaged("a tab cannot have the name \"$name\"")
                    if (names.distinctBy { it.lowercase() }.size != names.size) damaged("two tabs have the same name")
                    names.map(::readTab)
                }
            }
            if (tabs.isEmpty()) damaged("there are no tabs")
            val whole = tabs.map(::withMissingPlaces)
            for (tab in whole) for (place in tab.cards) {
                if (place.id in cards) damaged("card ${place.id} is listed twice")
                val isStart = place.id == tab.start
                val card = if (hasOldGraph) oldCard(place.id, isStart, codes) else card(tab.name, place.id, isStart, codes)
                // A link starts from an answer, so the answer has to be there.
                val lost = tab.links.filter { it.from == place.id }.mapNotNull { it.outcome }.distinct() - card.outcomes.toSet()
                if (lost.isNotEmpty()) isOutdated = true
                cards[place.id] = card.copy(outcomes = card.outcomes + lost)
            }
            val catalog = catalog()
            if (saved == null) isOutdated = true
            return NarrativeProject(
                NarrativeGraph(whole), cards, catalog, saved ?: foundLanguages(hasOldGraph), isOutdated, recreated, oldCards
            )
        }

        private fun readTab(name: String): NarrativeTab {
            val file = read(tabPath(name), TabFile.serializer())
            if (file != null) return NarrativeTab(name, file.start, file.cards, file.links)
            isOutdated = true
            // Places and links are lost, but the cards may be there.
            val ids = files.list("${tabFolder(name)}/cards").filter(::isValidId).ifEmpty { listOf(newId()) }
            return NarrativeTab(name, ids.first(), ids.mapIndexed { i, id -> NarrativePlacement(id, i * NEXT_CARD, 0) })
        }

        private fun oldTabs(graph: OldGraph): List<NarrativeTab> {
            isOutdated = true
            val names = ArrayList<String>()
            return graph.tabs.map { tab ->
                val name = NarrativeNames.unique(NarrativeNames.clean(tab.name).ifEmpty { "Tab" }, names).also(names::add)
                NarrativeTab(name, tab.start, tab.cards, tab.links)
            }
        }

        /** Puts the start and the ends of the links on the board if they are not there. */
        private fun withMissingPlaces(tab: NarrativeTab): NarrativeTab {
            val places = LinkedHashMap<String, NarrativePlacement>()
            for (place in tab.cards) if (places.put(place.id, place) != null) damaged("card ${place.id} is listed twice")
            if (tab.start !in places) places[tab.start] = NarrativePlacement(tab.start, 0, 0)
            for (link in tab.links) {
                val near = places[link.from] ?: places[link.to] ?: places.getValue(tab.start)
                for (id in listOf(link.from, link.to)) if (id !in places) places[id] = NarrativePlacement(id, near.x + NEXT_CARD, near.y)
            }
            places.keys.find { !isValidId(it) }?.let { damaged("invalid card id \"$it\"") }
            if (places.size != tab.cards.size) isOutdated = true
            return tab.copy(cards = places.values.toList())
        }

        private fun card(tab: String, id: String, isStart: Boolean, codes: List<String>): NarrativeCardData {
            val folder = cardFolder(tab, id)
            val file = read("$folder/$CARD", CardFile.serializer()) ?: return rescued(folder, id) ?: empty(id, isStart)
            mentioned += file.languages
            val texts = LinkedHashMap<String, NarrativeCardText>()
            for (code in (codes + file.languages).distinct()) {
                val text = read(textPath(folder, id, file.title, code), NarrativeCardText.serializer())
                if (text == null) isOutdated = true else texts[code] = text
            }
            return file.toData(texts)
        }

        /** Without `card.json` the texts and the title are still in the other files. */
        private fun rescued(folder: String, id: String): NarrativeCardData? {
            val found = files.list(folder).filter { it.startsWith("${id}_") && it.endsWith(".json") }
            if (found.isEmpty()) return null
            isOutdated = true
            val texts = found.associate { name ->
                val code = name.removeSuffix(".json").substringAfterLast('_')
                code to checkNotNull(read("$folder/$name", NarrativeCardText.serializer()))
            }
            mentioned += texts.keys
            val title = found.first().removeSuffix(".json").substringBeforeLast('_').removePrefix(id).removePrefix("_")
            return CardFile(title, outcomes = texts.values.flatMap { it.outcomes.keys }.distinct()).toData(texts)
        }

        private fun empty(id: String, isStart: Boolean): NarrativeCardData {
            isOutdated = true
            recreated += id
            return NarrativeCardData(type = if (isStart) NarrativeCardType.EVENT else NarrativeCardType.DIALOGUE)
        }

        /** Reads `cards/<id>/card.json` of the old formats, with texts in all languages or in a single one. */
        private fun oldCard(id: String, isStart: Boolean, codes: List<String>): NarrativeCardData {
            oldCards += id
            val path = "cards/$id/$CARD"
            val file = readJson(path) ?: return empty(id, isStart)
            return checked(path) {
                val texts = file.jsonObject["texts"]?.jsonObject
                if (texts == null) {
                    val card = json.decodeFromJsonElement(NarrativeCard.serializer(), file)
                    untranslated[id] = card
                    return@checked NarrativeCardData(outcomes = card.outcomes.map { it.id })
                }
                mentioned += texts.keys
                // Every language had a title of its own. The first language that has one gives it to the card.
                val title = (codes + texts.keys).firstNotNullOfOrNull { code ->
                    texts[code]?.jsonObject?.get("title")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                }
                json.decodeFromJsonElement(CardFile.serializer(), JsonObject(file.jsonObject - "texts")).copy(title = title.orEmpty())
                    .toData(texts.mapValues { json.decodeFromJsonElement(NarrativeCardText.serializer(), JsonObject(it.value.jsonObject - "title")) })
            }
        }

        private fun catalog(): NarrativeCatalogData {
            val saved = readJson(CATALOG)
            val file = saved?.let(::withPictures)
            val hasOldCatalog = file != null && isOldCatalog(file)
            val oldCatalog = if (hasOldCatalog) decode(CATALOG, NarrativeCatalog.serializer(), file) else NarrativeCatalog()
            if (file != saved || hasOldCatalog) isOutdated = true

            // Texts of old files do not say what language they are in.
            val code = if (isRussian(untranslated.values, oldCatalog)) "ru" else "en"
            for ([id, card] in untranslated) {
                val lost = cards.getValue(id).outcomes - card.outcomes.map { it.id }.toSet()
                cards[id] = NarrativeCardData().with(code, card).let { it.copy(outcomes = it.outcomes + lost) }
            }
            return when {
                file == null -> NarrativeCatalogData()
                hasOldCatalog -> NarrativeKind.entries.fold(NarrativeCatalogData()) { data, kind ->
                    data.with(kind, oldCatalog.entries(kind).map {
                        NarrativeEntryData(it.id, it.picture).with(code, NarrativeEntryText(it.name, it.description))
                    })
                }
                else -> decode(CATALOG, NarrativeCatalogData.serializer(), file)
            }
        }

        private fun foundLanguages(withDefault: Boolean): List<NarrativeLanguage> {
            val extra = mentioned.filter { code -> DEFAULT_LANGUAGES.none { it.code == code } }
            val usual = DEFAULT_LANGUAGES.filter { withDefault || mentioned.isEmpty() || it.code in mentioned }
            if (extra.isEmpty()) return usual
            val known = knownLanguages("en")
            return usual + extra.map { code -> NarrativeLanguage(code, known.find { it.codes.any { it.code == code } }?.name ?: code) }
        }
    }

    private fun damaged(reason: String): Nothing = throw NarrativeFormatException("$GRAPH: $reason")

    /** Saves the order of the tabs. */
    fun saveTabs(names: List<String>) = write(GRAPH, TabList.serializer(), TabList(names))

    /** Saves places and links, but not the cards. */
    fun saveTab(tab: NarrativeTab) = write(tabPath(tab.name), TabFile.serializer(), TabFile(tab.start, tab.cards, tab.links))

    /** Moves the folder of the tab. The list of the tabs is saved apart. */
    fun renameTab(from: String, to: String) = files.move(tabFolder(from), tabFolder(to))

    /** Deletes the tab with all its cards. */
    fun deleteTab(name: String) = files.delete(tabFolder(name))

    /** There may be a folder that no tab of the graph has. */
    fun tabFolders(): List<String> = files.list(TABS)

    /**
     * Saves the card with a file for every code of [languages], even if there are no texts yet.
     * [oldTitle] is the title the files have now.
     */
    fun saveCard(tab: String, id: String, card: NarrativeCardData, languages: List<String>, oldTitle: String = card.title) {
        val folder = cardFolder(tab, id)
        val codes = (languages + card.texts.keys).distinct()
        val renamed = codes.associate { textPath(folder, id, oldTitle, it) to textPath(folder, id, card.title, it) }.filter { [old, new] -> old != new }
        // To Windows these are the same files, so there is nothing to delete later.
        val sameFiles = renamed.filter { [old, new] -> old.equals(new, ignoreCase = true) }
        for ([old, new] in sameFiles) if (files.read(old) != null) files.move(old, new)
        for (code in codes) saveText(tab, id, card, code)
        write("$folder/$CARD", CardFile.serializer(), CardFile(card, codes))
        for (old in renamed.keys - sameFiles.keys) files.delete(old)
    }

    /** Saves only the texts in one language. */
    fun saveText(tab: String, id: String, card: NarrativeCardData, code: String) {
        val text = card.texts[code] ?: NarrativeCardText()
        // Empty answers show a translator what is to be filled in.
        val complete = text.copy(outcomes = card.outcomes.associateWith { text.outcomes[it].orEmpty() })
        write(textPath(cardFolder(tab, id), id, card.title, code), NarrativeCardText.serializer(), complete)
    }

    fun deleteCard(tab: String, id: String) = files.delete(cardFolder(tab, id))

    fun saveLanguages(languages: List<NarrativeLanguage>) {
        require(languages.isNotEmpty())
        write(LANGUAGES, ListSerializer(NarrativeLanguage.serializer()), languages)
    }

    /** Writes everything, except the pictures, in the current format. Files of the old one go last. */
    fun saveAll(project: NarrativeProject) {
        val codes = project.languages.map { it.code }
        for (tab in project.graph.tabs) {
            for (place in tab.cards) saveCard(tab.name, place.id, project.cards.getValue(place.id), codes)
            saveTab(tab)
        }
        saveCatalog(project.catalog)
        saveLanguages(project.languages)
        saveTabs(project.graph.tabs.map { it.name })
        for (id in project.oldCards) files.delete("cards/$id")
    }

    /** It used to hold whole tabs instead of their names. */
    private fun isOldGraph(file: JsonElement) = ((file as? JsonObject)?.get("tabs") as? JsonArray)?.any { it is JsonObject } == true

    /** Entries used to have an `icon` inside the narrative folder instead of a `picture`. */
    private fun withPictures(file: JsonElement): JsonElement {
        if (file !is JsonObject) return file
        return JsonObject(file.mapValues { [_, list] ->
            if (list !is JsonArray) list else JsonArray(list.map { entry ->
                val icon = (entry as? JsonObject)?.get("icon") as? JsonPrimitive
                if (icon == null) entry
                else JsonObject(entry - "icon" + ("picture" to JsonPrimitive(icon.contentOrNull?.let(files::pictureInside).orEmpty())))
            })
        })
    }

    private fun isOldCatalog(file: JsonElement) = file is JsonObject && file.values.any { list ->
        list is JsonArray && list.any { it is JsonObject && "texts" !in it }
    }

    private fun isRussian(cards: Collection<NarrativeCard>, catalog: NarrativeCatalog): Boolean {
        fun has(text: String?) = text != null && text.any { it in 'а'..'я' || it in 'А'..'Я' }
        return cards.any { card ->
            has(card.title) || has(card.description) || has(card.dialogue?.speakerName) || has(card.dialogue?.text) ||
                card.outcomes.any { has(it.text) }
        } || NarrativeKind.entries.any { kind -> catalog.entries(kind).any { has(it.name) || has(it.description) } }
    }

    fun saveCatalog(catalog: NarrativeCatalogData) = write(CATALOG, NarrativeCatalogData.serializer(), catalog)

    fun readPicture(path: String): ByteArray? = files.readPicture(path)

    fun importPicture(path: String): String = if (path.isBlank()) "" else files.importPicture(path)

    private fun tabFolder(name: String): String {
        require(NarrativeNames.isValid(name)) { "A tab cannot have the name \"$name\"" }
        return "$TABS/$name"
    }

    private fun tabPath(name: String) = "${tabFolder(name)}/tab.json"

    private fun cardFolder(tab: String, id: String): String {
        require(isValidId(id))
        return "${tabFolder(tab)}/cards/$id"
    }

    private fun textPath(folder: String, id: String, title: String, code: String): String {
        val name = NarrativeNames.clean(title)
        return "$folder/${if (name.isEmpty()) id else "${id}_$name"}_$code.json"
    }

    private fun <T> read(path: String, serializer: KSerializer<T>): T? = readJson(path)?.let { decode(path, serializer, it) }

    private fun readJson(path: String): JsonElement? {
        val bytes = files.read(path) ?: return null
        return checked(path) { json.parseToJsonElement(bytes.decodeToString().removePrefix("\uFEFF")) }
    }

    private fun <T> decode(path: String, serializer: KSerializer<T>, element: JsonElement): T =
        checked(path) { json.decodeFromJsonElement(serializer, element) }

    private inline fun <T> checked(path: String, action: () -> T): T = try {
        action()
    } catch (e: IllegalArgumentException) { // Also the parent of SerializationException.
        throw NarrativeFormatException("$path: ${e.message}", e)
    }

    private fun <T> write(path: String, serializer: KSerializer<T>, value: T) =
        files.write(path, (json.encodeToString(serializer, value) + "\n").encodeToByteArray())

    @Serializable
    private class TabList(val tabs: List<String>)

    @Serializable
    private class TabFile(val start: String, val cards: List<NarrativePlacement>, val links: List<NarrativeLink> = emptyList())

    @Serializable
    private class OldGraph(val tabs: List<OldTab>)

    @Serializable
    private class OldTab(
        val id: String, val name: String, val start: String, val cards: List<NarrativePlacement>, val links: List<NarrativeLink> = emptyList()
    )

    @Serializable
    private data class CardFile(
        val title: String = "",
        val type: NarrativeCardType = NarrativeCardType.DIALOGUE,
        val separateStart: Boolean = false,
        val startCondition: String = "",
        val speakerId: String = "",
        val outcomes: List<String> = emptyList(),
        val characters: List<String> = emptyList(),
        val items: List<String> = emptyList(),
        val locations: List<String> = emptyList(),
        /** Codes that have files, including the languages that were taken off the list. */
        val languages: List<String> = emptyList()
    ) {
        constructor(card: NarrativeCardData, languages: List<String>) : this(
            card.title, card.type, card.separateStart, card.startCondition, card.speakerId, card.outcomes,
            card.characters, card.items, card.locations, languages
        )

        fun toData(texts: Map<String, NarrativeCardText>) = NarrativeCardData(
            title, type, separateStart, startCondition, speakerId, outcomes, characters, items, locations,
            texts.mapValues { [_, text] -> text.copy(outcomes = text.outcomes.filter { it.key in outcomes && it.value.isNotBlank() }) }
                .filterValues { it != NarrativeCardText() }
        )
    }

    companion object {
        private const val GRAPH = "graph.json"
        private const val TABS = "tabs"
        private const val CARD = "card.json"
        private const val CATALOG = "catalog.json"
        private const val LANGUAGES = "languages.json"
        /** From a card to the one created next to it. */
        private const val NEXT_CARD = 400

        /** A new narrative starts with these. */
        val DEFAULT_LANGUAGES = listOf(NarrativeLanguage("en", "English"), NarrativeLanguage("ru", "Русский"))

        /** Ids become names of files and folders. */
        fun isValidId(id: String): Boolean =
            id.isNotEmpty() && id.length <= 64 && id.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' || it == '-' }

        /** Random, so that cards added in two git branches do not collide. */
        internal fun newId(isTaken: (String) -> Boolean = { false }): String {
            while (true) {
                val id = Random.nextInt().toUInt().toString(16).padStart(8, '0')
                if (!isTaken(id)) return id
            }
        }
    }
}
