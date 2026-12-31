package com.witerius.kit.engine.narrative

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.decodeToImageBitmap
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext

/** What the next click on the board does. */
internal sealed interface BoardMode {
    data object Browse : BoardMode
    data object Placing : BoardMode
    data class Linking(val from: CardNode, val outcome: String?) : BoardMode
}

/**
 * The opened narrative. Every change goes to disk at once, so there is nothing to lose on exit.
 * The files are written in such an order that a failure in between leaves them readable.
 */
internal class NarrativeEditorState(private val store: NarrativeStore, project: NarrativeProject, languageCode: String) {

    /** Languages the game is translated to, at least one. They have nothing to do with the language of the editor. */
    var languages by mutableStateOf(project.languages)
        private set
    /** The one the board shows now. */
    var language by mutableStateOf(languages.pick(languageCode))
        private set

    /** Grows with every change of a board, which is not observable by itself. */
    var revision by mutableIntStateOf(0)
        private set
    var boards by mutableStateOf(project.graph.tabs.map { NarrativeBoard(it, project.cards, codes()) })
        private set
    var board by mutableStateOf(boards.first())
        private set
    private var catalogData by mutableStateOf(project.catalog)
    /** In the current language. Texts without a translation are in another one. */
    var catalog by mutableStateOf(translatedCatalog())
        private set
    var mode by mutableStateOf<BoardMode>(BoardMode.Browse)
    /** The last write that failed. */
    var error by mutableStateOf<String?>(null)
        private set

    /** Small copies of the pictures by their paths. Null stands for a file that is missing or is not a picture. */
    private val pictures = mutableStateMapOf<String, ImageBitmap?>()
    private val requested = HashSet<String>()
    private val requests = Channel<String>(Channel.UNLIMITED)

    fun changed() {
        revision++
    }

    fun select(board: NarrativeBoard) {
        mode = BoardMode.Browse
        this.board = board
    }

    fun selectLanguage(language: NarrativeLanguage) {
        mode = BoardMode.Browse
        this.language = language
        for (board in boards) board.translate(codes())
        catalog = translatedCatalog()
        changed()
    }

    fun addLanguage(language: NarrativeLanguage): Boolean {
        val updated = languages + language
        if (!write { store.saveLanguages(updated) }) return false
        languages = updated
        selectLanguage(language)
        return true
    }

    /**
     * Takes the language off the list. Its texts stay in the files and come back if it is added again.
     * The last language stays.
     */
    fun deleteLanguage(removed: NarrativeLanguage) {
        val updated = languages - removed
        if (updated.isEmpty() || !write { store.saveLanguages(updated) }) return
        val index = languages.indexOf(removed)
        languages = updated
        selectLanguage(if (language == removed) updated[index.coerceAtMost(updated.lastIndex)] else language)
    }

    /** [first] goes first. The others stand in for missing translations. */
    fun codes(first: String = language.code): List<String> = listOf(first) + languages.map { it.code }.filter { it != first }

    fun catalogIn(code: String): NarrativeCatalog = catalogData.inLanguage(code, codes(code))

    private fun translatedCatalog() = catalogIn(language.code)

    fun addCard(position: Offset): CardNode? {
        val id = newId { id -> boards.any { it[id] != null } }
        val card = NarrativeCardData()
        if (!write { store.saveCard(id, card) }) return null
        val node = board.add(id, card, position)
        saveGraph()
        return node
    }

    /** Returns false if the card could not be written. Then nothing changes. */
    fun saveCard(node: CardNode, data: NarrativeCardData): Boolean {
        val outcomes = data.outcomes.toSet()
        val lost = node.outgoing.map { it.link }.filterTo(HashSet()) { it.outcome != null && it.outcome !in outcomes }
        val saved = write {
            if (lost.isNotEmpty()) store.saveGraph(graph(without = lost))
            store.saveCard(node.id, data)
        }
        if (!saved) return false
        board.update(node.id, data)
        changed()
        return true
    }

    fun deleteCard(node: CardNode) {
        board.remove(node.id)
        if (saveGraph()) write { store.deleteCard(node.id) }
    }

    fun connect(from: CardNode, outcome: String?, to: CardNode) {
        if (board.connect(NarrativeLink(from.id, to.id, outcome))) saveGraph()
    }

    fun disconnect(link: NarrativeLink) {
        board.disconnect(link)
        saveGraph()
    }

    fun addTab(name: String, startTitle: String): Boolean {
        val cardId = newId { id -> boards.any { it[id] != null } }
        val card = startCard(language.code, startTitle)
        if (!write { store.saveCard(cardId, card) }) return false
        val tab = NarrativeTab(newId { id -> boards.any { it.id == id } }, name, cardId, listOf(NarrativePlacement(cardId, 0, 0)))
        val added = NarrativeBoard(tab, mapOf(cardId to card), codes())
        boards = boards + added
        select(added)
        saveGraph()
        return true
    }

    fun renameTab(board: NarrativeBoard, name: String) {
        board.name = name
        saveGraph()
    }

    /** The last tab stays. */
    fun deleteTab(removed: NarrativeBoard) {
        if (boards.size == 1) return
        val index = boards.indexOf(removed)
        boards = boards - removed
        if (board === removed) select(boards[index.coerceAtMost(boards.lastIndex)])
        if (saveGraph()) write { removed.cards.forEach { store.deleteCard(it.id) } }
    }

    fun saveGraph(): Boolean {
        changed()
        return write { store.saveGraph(graph()) }
    }

    /** Adds the entry or replaces the one with the same id. Pictures the game cannot reach are copied to it. */
    fun saveEntry(kind: NarrativeKind, entry: NarrativeEntryData): Boolean {
        val saved = write {
            val data = entry.copy(
                picture = store.importPicture(entry.picture),
                texts = entry.texts.mapValues { [_, text] -> text.copy(picture = text.picture?.let(store::importPicture)) }
            )
            val old = catalogData.entries(kind)
            val entries = if (old.any { it.id == data.id }) old.map { if (it.id == data.id) data else it } else old + data
            saveCatalog(catalogData.with(kind, entries))
            // The files may have changed since they were read.
            for (path in data.texts.values.mapNotNull { it.picture } + data.picture) {
                requested -= path
                pictures -= path
            }
        }
        forgetTexts()
        return saved
    }

    fun entry(kind: NarrativeKind, id: String): NarrativeEntryData? = catalogData.find(kind, id)

    private fun saveCatalog(updated: NarrativeCatalogData) {
        store.saveCatalog(updated)
        catalogData = updated
        catalog = translatedCatalog()
    }

    fun cardsWith(kind: NarrativeKind, id: String): Int =
        boards.sumOf { board -> board.cards.count { id in it.data.references(kind) } }

    /** The picture stays, because it may be a sprite that the game uses elsewhere. */
    fun deleteEntry(kind: NarrativeKind, entry: NarrativeEntry) {
        write {
            for (board in boards) for (node in board.cards) {
                val ids = node.data.references(kind)
                if (entry.id !in ids) continue
                val card = node.data.withReferences(kind, ids - entry.id)
                store.saveCard(node.id, card)
                board.update(node.id, card)
            }
            saveCatalog(catalogData.with(kind, catalogData.entries(kind).filter { it.id != entry.id }))
        }
        forgetTexts()
    }

    /** Returns null at first and asks [loadPictures] for the picture. */
    fun picture(path: String?): ImageBitmap? {
        if (path.isNullOrBlank()) return null
        if (requested.add(path)) requests.trySend(path)
        return pictures[path]
    }

    /** Loads the pictures that were asked for. Works until it is cancelled. */
    suspend fun loadPictures() {
        for (path in requests) pictures[path] = loadPicture(path)
    }

    /** Reads the file anew. Returns null if it is missing or is not a picture. */
    suspend fun loadPicture(path: String): ImageBitmap? = withContext(Dispatchers.Default) {
        try {
            store.readPicture(path)?.decodeToImageBitmap()?.shrunk(PREVIEW_SIDE)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    private fun forgetTexts() {
        for (board in boards) for (node in board.cards) node.texts.clear()
        changed()
    }

    private fun graph(without: Set<NarrativeLink> = emptySet()) = NarrativeGraph(boards.map { it.toTab(without) })

    private inline fun write(action: () -> Unit): Boolean = try {
        action()
        error = null
        true
    } catch (e: Exception) {
        error = e.message ?: e.toString()
        false
    }

    companion object {
        /** Enough for the largest preview. Screenshots in full size would take too much memory. */
        private const val PREVIEW_SIDE = 960

        private fun List<NarrativeLanguage>.pick(code: String) =
            find { it.code == code } ?: find { it.code.substringBefore('-') == code.substringBefore('-') } ?: first()

        private fun startCard(code: String, title: String) =
            NarrativeCardData().with(code, NarrativeCard(title = title, type = NarrativeCardType.EVENT))

        /** Opens the narrative or creates one with a single start card. The board shows [languageCode] if the game has it. */
        fun open(store: NarrativeStore, languageCode: String): NarrativeEditorState {
            val project = store.load()?.also { if (it.isOutdated) store.saveAll(it) } ?: run {
                val languages = NarrativeStore.DEFAULT_LANGUAGES
                val code = languages.pick(languageCode).code
                val strings = NarrativeStrings.of(code)
                val id = newId { false }
                val card = startCard(code, strings.startTitle)
                val tab = NarrativeTab(newId { false }, strings.firstTab, id, listOf(NarrativePlacement(id, 0, 0)))
                val graph = NarrativeGraph(listOf(tab))
                NarrativeProject(graph, mapOf(id to card), NarrativeCatalogData(), languages).also(store::saveAll)
            }
            return NarrativeEditorState(store, project, languageCode)
        }

        /** Random, so that cards added in two git branches do not collide. */
        fun newId(isTaken: (String) -> Boolean): String {
            while (true) {
                val id = Random.nextInt().toUInt().toString(16).padStart(8, '0')
                if (!isTaken(id)) return id
            }
        }
    }
}
