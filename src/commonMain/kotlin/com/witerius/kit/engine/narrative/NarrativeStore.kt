package com.witerius.kit.engine.narrative

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** The folder with the narrative. Paths are relative and use `/`. */
interface NarrativeFiles {
    /** Returns null if there is no such file. */
    fun read(path: String): ByteArray?
    /** Replaces the file as a whole, so that a failure leaves the old one. */
    fun write(path: String, bytes: ByteArray)
    /** Deletes a file or a folder with everything in it. */
    fun delete(path: String)
}

class NarrativeFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

class NarrativeProject(
    val graph: NarrativeGraph,
    val cards: Map<String, NarrativeCard>,
    val catalog: NarrativeCatalog
)

/**
 * Reads and writes the narrative as JSON:
 * - `graph.json`: tabs, places of the cards and all links
 * - `cards/<id>/card.json`: details of a card
 * - `catalog.json` and `icons`: characters, items and locations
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
        val cards = HashMap<String, NarrativeCard>()
        for (tab in graph.tabs) loadTab(tab, cards)
        return NarrativeProject(graph, cards, read(CATALOG, NarrativeCatalog.serializer()) ?: NarrativeCatalog())
    }

    private fun loadTab(tab: NarrativeTab, cards: MutableMap<String, NarrativeCard>) {
        val own = HashSet<String>()
        for (place in tab.cards) {
            if (!isValidId(place.id)) damaged("invalid card id \"${place.id}\"")
            if (place.id in cards) damaged("card ${place.id} is listed twice")
            val path = cardPath(place.id)
            cards[place.id] = read(path, NarrativeCard.serializer())
                ?: throw NarrativeFormatException("$path is missing, but $GRAPH refers to it")
            own.add(place.id)
        }
        if (tab.start !in own) damaged("tab \"${tab.name}\" has no start card ${tab.start}")
        for (link in tab.links) {
            val name = "link ${link.from} -> ${link.to}"
            if (link.from !in own || link.to !in own) damaged("$name refers to a missing card")
            if (link.outcome != null && cards.getValue(link.from).outcomes.none { it.id == link.outcome }) {
                damaged("$name refers to a missing outcome ${link.outcome}")
            }
        }
    }

    private fun damaged(reason: String): Nothing = throw NarrativeFormatException("$GRAPH: $reason")

    fun saveGraph(graph: NarrativeGraph) = write(GRAPH, NarrativeGraph.serializer(), graph)

    fun saveCard(id: String, card: NarrativeCard) = write(cardPath(id), NarrativeCard.serializer(), card)

    fun deleteCard(id: String) {
        require(isValidId(id))
        files.delete("cards/$id")
    }

    fun saveCatalog(catalog: NarrativeCatalog) = write(CATALOG, NarrativeCatalog.serializer(), catalog)

    /** Saves a PNG and returns its path for [NarrativeEntry.icon]. */
    fun saveIcon(kind: NarrativeKind, id: String, png: ByteArray): String {
        require(isValidId(id))
        return "icons/${kind.name.lowercase()}-$id.png".also { files.write(it, png) }
    }

    fun readIcon(path: String): ByteArray? = files.read(path)

    fun deleteIcon(path: String) = files.delete(path)

    private fun cardPath(id: String): String {
        require(isValidId(id))
        return "cards/$id/card.json"
    }

    private fun <T> read(path: String, serializer: KSerializer<T>): T? {
        val bytes = files.read(path) ?: return null
        return try {
            json.decodeFromString(serializer, bytes.decodeToString().removePrefix("\uFEFF"))
        } catch (e: SerializationException) {
            throw NarrativeFormatException("$path: ${e.message}", e)
        }
    }

    private fun <T> write(path: String, serializer: KSerializer<T>, value: T) =
        files.write(path, (json.encodeToString(serializer, value) + "\n").encodeToByteArray())

    companion object {
        private const val GRAPH = "graph.json"
        private const val CATALOG = "catalog.json"

        /** Ids become names of files and folders. */
        fun isValidId(id: String): Boolean =
            id.isNotEmpty() && id.length <= 64 && id.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' || it == '-' }
    }
}
