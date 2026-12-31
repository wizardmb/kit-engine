package com.witerius.kit.engine.narrative

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.decodeToImageBitmap
import kotlin.random.Random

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
internal class NarrativeEditorState(private val store: NarrativeStore, project: NarrativeProject) {

    /** Grows with every change of a board, which is not observable by itself. */
    var revision by mutableIntStateOf(0)
        private set
    var boards by mutableStateOf(project.graph.tabs.map { NarrativeBoard(it, project.cards) })
        private set
    var board by mutableStateOf(boards.first())
        private set
    var catalog by mutableStateOf(project.catalog)
        private set
    var mode by mutableStateOf<BoardMode>(BoardMode.Browse)
    /** The last write that failed. */
    var error by mutableStateOf<String?>(null)
        private set

    private val icons = HashMap<String, ImageBitmap?>()

    fun changed() {
        revision++
    }

    fun select(board: NarrativeBoard) {
        mode = BoardMode.Browse
        this.board = board
    }

    fun addCard(position: Offset): CardNode? {
        val id = newId { id -> boards.any { it[id] != null } }
        val card = NarrativeCard()
        if (!write { store.saveCard(id, card) }) return null
        val node = board.add(id, card, position)
        saveGraph()
        return node
    }

    /** Returns false if the card could not be written. Then nothing changes. */
    fun saveCard(node: CardNode, card: NarrativeCard): Boolean {
        val outcomes = card.outcomes.mapTo(HashSet()) { it.id }
        val lost = node.outgoing.map { it.link }.filterTo(HashSet()) { it.outcome != null && it.outcome !in outcomes }
        val saved = write {
            if (lost.isNotEmpty()) store.saveGraph(graph(without = lost))
            store.saveCard(node.id, card)
        }
        if (!saved) return false
        board.update(node.id, card)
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
        val card = NarrativeCard(title = startTitle, type = NarrativeCardType.EVENT)
        if (!write { store.saveCard(cardId, card) }) return false
        val tab = NarrativeTab(newId { id -> boards.any { it.id == id } }, name, cardId, listOf(NarrativePlacement(cardId, 0, 0)))
        val added = NarrativeBoard(tab, mapOf(cardId to card))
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

    /** Adds the entry or replaces the one with the same id. [png] is a new icon, if there is one. */
    fun saveEntry(kind: NarrativeKind, entry: NarrativeEntry, png: ByteArray?): Boolean {
        val saved = write {
            val complete = if (png == null) entry else entry.copy(icon = store.saveIcon(kind, entry.id, png))
            val old = catalog.entries(kind)
            val entries = if (old.any { it.id == entry.id }) old.map { if (it.id == entry.id) complete else it } else old + complete
            val updated = catalog.with(kind, entries)
            store.saveCatalog(updated)
            catalog = updated
            complete.icon?.let(icons::remove)
        }
        forgetTexts()
        return saved
    }

    fun cardsWith(kind: NarrativeKind, id: String): Int =
        boards.sumOf { board -> board.cards.count { id in it.card.references(kind) } }

    fun deleteEntry(kind: NarrativeKind, entry: NarrativeEntry) {
        write {
            for (board in boards) for (node in board.cards) {
                val ids = node.card.references(kind)
                if (entry.id !in ids) continue
                val card = node.card.withReferences(kind, ids - entry.id)
                store.saveCard(node.id, card)
                board.update(node.id, card)
            }
            val updated = catalog.with(kind, catalog.entries(kind).filter { it.id != entry.id })
            store.saveCatalog(updated)
            catalog = updated
            entry.icon?.let {
                icons.remove(it)
                store.deleteIcon(it)
            }
        }
        forgetTexts()
    }

    fun icon(entry: NarrativeEntry?): ImageBitmap? {
        val path = entry?.icon ?: return null
        return icons.getOrPut(path) {
            try {
                store.readIcon(path)?.decodeToImageBitmap()
            } catch (_: Exception) {
                null
            }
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
        /** Opens the narrative or creates one with a single start card. */
        fun open(store: NarrativeStore, strings: NarrativeStrings): NarrativeEditorState {
            val project = store.load() ?: run {
                val id = newId { false }
                val card = NarrativeCard(title = strings.startTitle, type = NarrativeCardType.EVENT)
                val tab = NarrativeTab(newId { false }, strings.firstTab, id, listOf(NarrativePlacement(id, 0, 0)))
                val graph = NarrativeGraph(listOf(tab))
                store.saveCard(id, card)
                store.saveGraph(graph)
                NarrativeProject(graph, mapOf(id to card), NarrativeCatalog())
            }
            return NarrativeEditorState(store, project)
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
