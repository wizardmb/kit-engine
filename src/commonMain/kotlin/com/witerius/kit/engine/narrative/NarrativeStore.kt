package com.witerius.kit.engine.narrative

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** The folder with the narrative. Paths are relative and use `/`. */
interface NarrativeFiles {
    /** Returns null if there is no such file. */
    fun read(path: String): ByteArray?
    /** Replaces the file as a whole, so that a failure leaves the old one. */
    fun write(path: String, bytes: ByteArray)
    /** Deletes a file or a folder with everything in it. */
    fun delete(path: String)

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
    /** Some files are from before the translations and should be saved again. */
    val isOutdated: Boolean = false
)

/**
 * Reads and writes the narrative as JSON:
 * - `graph.json`: tabs, places of the cards and all links
 * - `cards/<id>/card.json`: details of a card with its texts in all languages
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
     * Returns null if there is no narrative yet.
     * Throws [NarrativeFormatException] on damaged data instead of dropping it, because the next save would lose it for good.
     */
    fun load(): NarrativeProject? {
        val graph = read(GRAPH, NarrativeGraph.serializer()) ?: return null
        if (graph.tabs.isEmpty()) damaged("there are no tabs")
        if (graph.tabs.distinctBy { it.id }.size != graph.tabs.size) damaged("two tabs have the same id")
        val old = HashMap<String, NarrativeCard>()
        val cards = HashMap<String, NarrativeCardData>()
        for (tab in graph.tabs) loadTab(tab, cards, old)
        val savedCatalog = readJson(CATALOG)
        val catalogFile = savedCatalog?.let(::withPictures)
        val hasOldCatalog = catalogFile != null && isOldCatalog(catalogFile)
        val oldCatalog = if (hasOldCatalog) decode(CATALOG, NarrativeCatalog.serializer(), catalogFile) else NarrativeCatalog()

        // Texts of old files do not say what language they are in.
        val code = if (isRussian(old.values, oldCatalog)) "ru" else "en"
        for ([id, card] in old) cards[id] = NarrativeCardData().with(code, card)
        val catalog = when {
            catalogFile == null -> NarrativeCatalogData()
            hasOldCatalog -> NarrativeKind.entries.fold(NarrativeCatalogData()) { data, kind ->
                data.with(kind, oldCatalog.entries(kind).map { 
                    NarrativeEntryData(it.id, it.picture).with(code, NarrativeEntryText(it.name, it.description))
                })
            }
            else -> decode(CATALOG, NarrativeCatalogData.serializer(), catalogFile)
        }
        val languages = read(LANGUAGES, ListSerializer(NarrativeLanguage.serializer()))
        if (languages != null) {
            if (languages.isEmpty()) throw NarrativeFormatException("$LANGUAGES: there are no languages")
            if (languages.distinctBy { it.code }.size != languages.size) throw NarrativeFormatException("$LANGUAGES: a language is listed twice")
        }
        return NarrativeProject(
            graph, cards, catalog, languages ?: DEFAULT_LANGUAGES, isOutdated = languages == null || old.isNotEmpty() || catalogFile != savedCatalog || hasOldCatalog
        )
    }

    private fun loadTab(tab: NarrativeTab, cards: MutableMap<String, NarrativeCardData>, old: MutableMap<String, NarrativeCard>) {
        val own = HashSet<String>()
        for (place in tab.cards) {
            if (!isValidId(place.id)) damaged("invalid card id \"${place.id}\"")
            if (place.id in cards) damaged("card ${place.id} is listed twice")
            val path = cardPath(place.id)
            val file = readJson(path) ?: throw NarrativeFormatException("$path is missing, but $GRAPH refers to it")
            if (file is JsonObject && "texts" !in file) {
                val card = decode(path, NarrativeCard.serializer(), file)
                old[place.id] = card
                cards[place.id] = NarrativeCardData(outcomes = card.outcomes.map { it.id })
            } else {
                cards[place.id] = decode(path, NarrativeCardData.serializer(), file)
            }
            own.add(place.id)
        }
        if (tab.start !in own) damaged("tab \"${tab.name}\" has no start card ${tab.start}")
        for (link in tab.links) {
            val name = "link ${link.from} -> ${link.to}"
            if (link.from !in own || link.to !in own) damaged("$name refers to a missing card")
            if (link.outcome != null && cards.getValue(link.from).outcomes.none { it == link.outcome }) {
                damaged("$name refers to a missing outcome ${link.outcome}")
            }
        }
    }

    private fun damaged(reason: String): Nothing = throw NarrativeFormatException("$GRAPH: $reason")

    fun saveGraph(graph: NarrativeGraph) = write(GRAPH, NarrativeGraph.serializer(), graph)

    fun saveCard(id: String, card: NarrativeCardData) = write(cardPath(id), NarrativeCardData.serializer(), card)

    fun saveLanguages(languages: List<NarrativeLanguage>) {
        require(languages.isNotEmpty())
        write(LANGUAGES, ListSerializer(NarrativeLanguage.serializer()), languages)
    }

    /** Writes everything, except the pictures, in the current format. */
    fun saveAll(project: NarrativeProject) {
        for ([id, card] in project.cards) saveCard(id, card)
        saveCatalog(project.catalog)
        saveLanguages(project.languages)
        saveGraph(project.graph)
    }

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

    fun deleteCard(id: String) {
        require(isValidId(id))
        files.delete("cards/$id")
    }

    fun saveCatalog(catalog: NarrativeCatalogData) = write(CATALOG, NarrativeCatalogData.serializer(), catalog)

    fun readPicture(path: String): ByteArray? = files.readPicture(path)

    fun importPicture(path: String): String = if (path.isBlank()) "" else files.importPicture(path)

    private fun cardPath(id: String): String {
        require(isValidId(id))
        return "cards/$id/card.json"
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
    } catch (e: SerializationException) {
        throw NarrativeFormatException("$path: ${e.message}", e)
    }

    private fun <T> write(path: String, serializer: KSerializer<T>, value: T) =
        files.write(path, (json.encodeToString(serializer, value) + "\n").encodeToByteArray())

    companion object {
        private const val GRAPH = "graph.json"
        private const val CATALOG = "catalog.json"
        private const val LANGUAGES = "languages.json"

        /** A new narrative starts with these. */
        val DEFAULT_LANGUAGES = listOf(NarrativeLanguage("en", "English"), NarrativeLanguage("ru", "Русский"))

        /** Ids become names of files and folders. */
        fun isValidId(id: String): Boolean =
            id.isNotEmpty() && id.length <= 64 && id.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' || it == '-' }
    }
}
