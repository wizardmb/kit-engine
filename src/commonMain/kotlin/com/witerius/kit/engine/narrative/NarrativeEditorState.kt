package com.witerius.kit.engine.narrative

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.decodeToImageBitmap
import com.witerius.kit.engine.controls.PlaySettings
import com.witerius.kit.engine.hud.HudSettings
import com.witerius.kit.engine.items.ItemDetails
import com.witerius.kit.engine.items.ItemSettings
import com.witerius.kit.engine.items.MapItem
import com.witerius.kit.engine.world.DifficultySettings
import com.witerius.kit.engine.world.WorldSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext

/** What the next click on the board does. */
internal sealed interface BoardMode {
    data object Browse : BoardMode
    data object Placing : BoardMode
    data class Linking(val from: CardNode, val outcome: String?) : BoardMode
    /** A frame chooses cards to copy. */
    data object Copying : BoardMode
    /** Shows what the reset of a card takes back, until the author agrees. */
    data class Resetting(val reset: NarrativeReset) : BoardMode
}

/** From a card to the next one on the right, when the editor places it. */
private const val NEXT_COLUMN = 340f

/** From a pasted card to the one it would cover. */
private val PASTE_SHIFT = Offset(40f, 40f)

internal enum class TabNameCheck { FREE, INVALID, TAKEN }

/**
 * The opened narrative. Every change goes to disk at once, so there is nothing to lose on exit.
 * The files are written in such an order that a failure in between leaves them readable.
 */
internal class NarrativeEditorState(
    private val store: NarrativeStore, project: NarrativeProject, languageCode: String, world: WorldSettings? = null, hud: HudSettings? = null,
    play: PlaySettings? = null, items: ItemSettings? = null, seed: Long? = null,
    mapItems: List<MapItem> = emptyList(), difficulty: DifficultySettings? = null
) {

    /** Languages the game is translated to, at least one. They have nothing to do with the language of the editor. */
    var languages by mutableStateOf(project.languages)
        private set
    /** The one the board shows now. */
    var language by mutableStateOf(languages.pick(languageCode))
        private set

    /** Null if the game does not let the author reset cards. */
    var progress by mutableStateOf<NarrativeProgress?>(null)
    /** The last reset, while it can be taken back. */
    var lastReset by mutableStateOf<NarrativeReset?>(null)

    /** Grows with every change of a board, which is not observable by itself. */
    var revision by mutableIntStateOf(0)
        private set
    var boards by mutableStateOf(project.graph.tabs.map { NarrativeBoard(it, project.cards, codes(), project.relations) })
        private set
    var board by mutableStateOf(boards.first())
        private set
    private var catalogData by mutableStateOf(project.catalog)
    /** In the current language. Texts without a translation are in another one. */
    var catalog by mutableStateOf(translatedCatalog())
        private set
    /** Buttons of the editor of event ids. */
    var eventParts by mutableStateOf(project.eventParts)
        private set
    var relations by mutableStateOf(project.relations)
        private set
    /** Null until the author changes the world of the game. */
    var world by mutableStateOf(world)
        private set
    /** What the world grows from. Null until the first start of the game. */
    var seed by mutableStateOf(seed)
        private set
    /** Null until the author changes the levels of difficulty. */
    var difficulty by mutableStateOf(difficulty)
        private set
    /** Null until the author changes the interface of the game. */
    var hud by mutableStateOf(hud)
        private set
    /** Null until the author changes the rules of playing. */
    var play by mutableStateOf(play)
        private set
    /** Null until the author changes something about items. */
    private var savedItems by mutableStateOf(items)
    var itemTools by mutableStateOf(ItemTools())
    /** Kinds of items and rules for them. Names and pictures of the items are in the catalog. */
    val items: ItemSettings get() = savedItems ?: itemTools.standard
    /** What lies on the map, in the order it was put there. */
    var mapItems by mutableStateOf(mapItems)
        private set
    var mode by mutableStateOf<BoardMode>(BoardMode.Browse)
    /** What [paste] adds to the board. */
    var copied by mutableStateOf<CopiedCards?>(null)
        private set
    /** The last write that failed. */
    var error by mutableStateOf<String?>(null)
        private set

    /** The last write failed because of the program itself, not because of the files. */
    var needsRestart by mutableStateOf(false)
        private set

    fun errorText(strings: NarrativeStrings): String? = error?.let {
        if (needsRestart) "${strings.saveFailed}. ${strings.needsRestart} ($it)" else "${strings.saveFailed}: $it"
    }

    /** How many cards had lost their files and are empty now. The user closes the message about it. */
    var recreated by mutableIntStateOf(project.recreated.size)

    /** What the game draws with code. */
    var arts by mutableStateOf(emptyList<NarrativeArt>())

    /** Null if the game does not let the author set up its world. */
    var worldTools by mutableStateOf<WorldTools?>(null)

    /** Null if the game does not let the author set up its interface. */
    var hudTools by mutableStateOf<HudTools?>(null)

    /** The rules of playing until the author changes them. Null if the game does not let the author do it. */
    var standardPlay by mutableStateOf<PlaySettings?>(null)

    /** The levels of difficulty until the author changes them. Null if the game does not let the author do it. */
    var standardDifficulty by mutableStateOf<DifficultySettings?>(null)

    /** What the game tells about its characters. */
    var gameEvents by mutableStateOf(emptyList<NarrativeGameEvent>())

    /** Small copies of the pictures by their paths. Null stands for a file that is missing or is not a picture. */
    private val pictures = mutableStateMapOf<String, ImageBitmap?>()
    private val requested = HashSet<String>()
    private val requests = Channel<String>(Channel.UNLIMITED)

    fun changed() {
        revision++
    }

    fun select(board: NarrativeBoard) {
        // The reset may reach other tabs.
        if (mode !is BoardMode.Resetting) mode = BoardMode.Browse
        this.board = board
    }

    fun find(cardId: String): Pair<NarrativeBoard, CardNode>? = boards.firstNotNullOfOrNull { board -> board[cardId]?.let { board to it } }

    fun lookAt(cardId: String) {
        val [board, node] = find(cardId) ?: return
        select(board)
        board.camera = node.bounds.center
        changed()
    }

    /** Shows what the reset of the card would do. Returns false if there is nothing to reset. Errors of [progress] go to the caller. */
    suspend fun planReset(cardId: String): Boolean {
        val history = progress?.load() ?: return false
        val project = project()
        val reset = withContext(Dispatchers.Default) { NarrativeReset.of(project, history, cardId) }
        if (!reset.isEmpty) mode = BoardMode.Resetting(reset)
        return !reset.isEmpty
    }

    suspend fun reset(reset: NarrativeReset) {
        progress?.save(reset.after)
        lastReset = reset
        if ((mode as? BoardMode.Resetting)?.reset === reset) mode = BoardMode.Browse
    }

    suspend fun undoReset() {
        progress?.save((lastReset ?: return).before)
        lastReset = null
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
        val saved = write {
            // The languages go last. Without that file the new ones of the cards are not in use yet.
            for (board in boards) for (node in board.cards) store.saveText(board.name, node.id, node.data, language.code)
            store.saveLanguages(updated)
        }
        if (!saved) return false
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

    /**
     * Finds entries by a part of the id or of the name in any language. Those that begin with [query] come first.
     * The result is in the language [code].
     */
    fun search(kind: NarrativeKind, query: String, code: String): List<NarrativeEntry> {
        val text = query.trim()
        fun NarrativeEntryData.has(test: (String) -> Boolean) = test(id) || texts.values.any { test(it.name) }
        return catalogData.entries(kind)
            .filter { entry -> entry.has { it.contains(text, ignoreCase = true) } }
            .sortedBy { entry -> !entry.has { it.startsWith(text, ignoreCase = true) } }
            .map { it.inLanguage(code, codes(code)) }
    }

    /** What the player finds on the map. There is an event for every item that lies there. */
    fun foundEvents(name: String): List<NarrativeGameEvent> = if (!itemTools.hasMap) emptyList() else
        catalog.items.filter { item -> mapItems.any { it.item == item.id } }.map { NarrativeGameEvent(NarrativeEventId.found(it.id), it.id, name, it.name.ifBlank { it.id }) }

    /** Finds [gameEvents] and [foundEvents] by the name, the id or the character. Events of the character [first] go first. */
    fun searchEvents(query: String, first: String, foundName: String): List<NarrativeGameEvent> {
        val text = query.trim()
        fun NarrativeGameEvent.fits() = listOf(id, name, characterName).any { it.contains(text, ignoreCase = true) } ||
            catalogData.find(NarrativeKind.CHARACTER, characterId)?.texts.orEmpty().values.any { it.name.contains(text, ignoreCase = true) }
        return (gameEvents + foundEvents(foundName)).filter { it.fits() }.sortedBy { it.characterId != first }
    }

    /** Tabs with [query] in the name, by the alphabet. The files keep the order in which the tabs were added. */
    fun tabsByName(query: String = ""): List<NarrativeBoard> {
        // Otherwise the Russian letter would come after all the others.
        fun String.key() = lowercase().replace('ё', 'е')
        val text = query.trim().key()
        return boards.filter { text in it.name.key() }.sortedBy { it.name.key() }
    }

    private fun translatedCatalog() = catalogIn(language.code)

    fun addCard(position: Offset): CardNode? {
        val id = NarrativeStore.newId { id -> boards.any { it[id] != null } }
        val card = NarrativeCardData()
        if (!write { store.saveCard(board.name, id, card, codes()) }) return null
        val node = board.add(id, card, position)
        saveGraph()
        return node
    }

    /**
     * Returns false if the card could not be written. Then nothing changes.
     *
     * @param meetingTitle the title of a new card for an exit, see [NarrativeMeetings]
     */
    fun saveCard(node: CardNode, data: NarrativeCardData, meetingTitle: (exit: String) -> String = { "" }): Boolean {
        if (data.meetings != node.data.meetings) return saveMeetings(node, data, meetingTitle)
        val outcomes = data.exits.toSet()
        val lost = node.outgoing.map { it.link }.filterTo(HashSet()) { it.outcome != null && it.outcome !in outcomes }
        val saved = write {
            if (lost.isNotEmpty()) store.saveTab(board.toTab(without = lost))
            store.saveCard(board.name, node.id, data, codes())
        }
        if (!saved) return false
        val isRenamed = data.title != node.data.title
        board.update(node.id, data)
        // The card is safe already. Places keep the name of its folder.
        if (isRenamed) saveGraph() else changed()
        return true
    }

    /**
     * Adds cards for the new exits of a start. When it begins to tell meetings apart, all it shows and leads to goes to the first of them.
     * When it stops, it leads to the card of the first meeting, and the others stay without a link.
     * The board changes even if it cannot be written. The error offers to write everything again.
     */
    private fun saveMeetings(node: CardNode, data: NarrativeCardData, title: (String) -> String): Boolean {
        val board = boards.first { it[node.id] === node }
        val begins = node.data.meetings.isEmpty()
        val added = ArrayList<CardNode>()
        fun add(exit: String, card: NarrativeCardData): CardNode {
            val id = NarrativeStore.newId { id -> boards.any { it[id] != null } }
            // Far below, so that they do not push each other out of place.
            return board.add(id, card, node.position + Offset(NEXT_COLUMN, 100_000f * (added.size + 1))).also {
                added += it
                board.connect(NarrativeLink(node.id, id, exit))
            }
        }
        if (data.meetings.isEmpty()) {
            val first = node.outgoing.map { it.link }.filter { it.outcome == NarrativeMeetings.FIRST }
            board.update(node.id, data)
            for (link in first) board.connect(link.copy(outcome = null))
        } else {
            val known = if (begins) emptySet() else node.data.exits.toSet()
            val links = if (begins) node.outgoing.map { it.link } else emptyList()
            if (links.isNotEmpty()) for (card in board.cards) {
                // Room for the new column.
                if (card.position.x > node.position.x + CardLayout.WIDTH / 2) board.move(card, card.position + Offset(NEXT_COLUMN, 0f))
            }
            for (link in links) board.disconnect(link)
            board.update(node.id, if (begins) data.withoutContent() else data)
            for (exit in data.exits - known) {
                val isContent = begins && added.isEmpty()
                val card = add(exit, if (isContent) data.contentOnly(title(exit)) else data.sameSpeaker(title(exit)))
                if (isContent) for (link in links) if (link.outcome == null || link.outcome in data.outcomes) board.connect(link.copy(from = card.id))
            }
            for (card in added) {
                board.move(card, node.position + Offset(NEXT_COLUMN, 0f))
                board.moveToFreePlace(card)
            }
        }
        changed()
        write {
            for (card in added) store.saveCard(board.name, card.id, card.data, codes())
            store.saveCard(board.name, node.id, node.data, codes())
            store.saveTab(board.toTab())
        }
        return true
    }

    fun deleteCard(node: CardNode) {
        board.remove(node.id)
        if (saveGraph()) write { store.deleteCard(board.name, node.id) }
    }

    fun copy(nodes: Collection<CardNode>) {
        if (nodes.isNotEmpty()) copied = CopiedCards.of(nodes, board.startId)
    }

    /**
     * Adds the copied cards to the open tab. The top-left corner of the group is at the mouse,
     * or its middle is in the middle of the screen if the mouse is not over the board.
     * Returns null if there is nothing to paste or it could not be written. Then nothing changes.
     */
    fun paste(at: Offset? = board.pointer): CopiedCards? {
        val group = copied ?: return null
        var corner = at ?: (board.camera - group.middle)
        // Pasted twice without moving the mouse, the cards would hide each other.
        while (group.cards.any { card -> isCovered(corner + card.offset) }) corner += PASTE_SHIFT
        val ids = HashMap<String, String>()
        for (card in group.cards) ids[card.id] = NarrativeStore.newId { id -> id in ids.values || boards.any { it[id] != null } }
        if (!write { for (card in group.cards) store.saveCard(board.name, ids.getValue(card.id), card.data, codes()) }) return null
        for (card in group.cards) board.add(ids.getValue(card.id), card.data, corner + card.offset)
        for (link in group.links) board.connect(link.copy(from = ids.getValue(link.from), to = ids.getValue(link.to)))
        saveGraph()
        return group
    }

    private fun isCovered(corner: Offset) =
        board.cardsIn(Rect(corner, PASTE_SHIFT.x)).any { (it.position - corner).getDistance() < PASTE_SHIFT.x / 2 }

    fun connect(from: CardNode, outcome: String?, to: CardNode) {
        if (board.connect(NarrativeLink(from.id, to.id, outcome))) saveGraph()
    }

    fun disconnect(link: NarrativeLink) {
        board.disconnect(link)
        saveGraph()
    }

    fun addTab(name: String, startTitle: String): Boolean {
        val cardId = NarrativeStore.newId { id -> boards.any { it[id] != null } }
        val card = startCard(startTitle)
        val added = NarrativeBoard(NarrativeTab(name, cardId, listOf(NarrativePlacement(cardId, 0, 0))), mapOf(cardId to card), codes(), relations)
        val saved = write {
            store.saveCard(name, cardId, card, codes())
            store.saveTab(added.toTab())
            store.saveTabs(boards.map { it.name } + name)
        }
        if (!saved) return false
        boards = boards + added
        select(added)
        return true
    }

    /** Moves the folder of the tab. If it is in use by another program, the name stays. */
    fun renameTab(board: NarrativeBoard, name: String): Boolean {
        val old = board.name
        if (name == old) return true
        val saved = write {
            store.renameTab(old, name)
            try {
                store.saveTabs(boards.map { if (it === board) name else it.name })
            } catch (e: Throwable) {
                store.renameTab(name, old)
                throw e
            }
        }
        if (saved) board.name = name
        changed()
        return saved
    }

    /** A name becomes a folder, so not every one will do. [board] is the tab to rename or null for a new one. */
    fun checkTabName(name: String, board: NarrativeBoard?): TabNameCheck {
        if (!NarrativeNames.isValid(name)) return TabNameCheck.INVALID
        val taken = boards.map { it.name } + store.tabFolders()
        return if (taken.any { it.equals(name, ignoreCase = true) && !it.equals(board?.name, ignoreCase = true) }) TabNameCheck.TAKEN else TabNameCheck.FREE
    }

    /** The last tab stays. */
    fun deleteTab(removed: NarrativeBoard) {
        if (boards.size == 1) return
        val index = tabsByName().indexOf(removed)
        boards = boards - removed
        if (board === removed) select(tabsByName()[index.coerceAtMost(boards.lastIndex)])
        changed()
        write {
            store.saveTabs(boards.map { it.name })
            store.deleteTab(removed.name)
        }
    }

    /** Saves places and links of the open tab. */
    fun saveGraph(): Boolean {
        changed()
        return write { store.saveTab(board.toTab()) }
    }

    /** Writes everything again after a failure. */
    fun saveAll() {
        write {
            store.saveAll(project())
            world?.let(store::saveWorld)
            hud?.let(store::saveHud)
            play?.let(store::savePlay)
            difficulty?.let(store::saveDifficulty)
            savedItems?.let(store::saveItems)
            if (mapItems.isNotEmpty()) store.saveMapItems(mapItems)
        }
    }

    private fun project() = NarrativeProject(
        NarrativeGraph(boards.map { it.toTab() }), boards.flatMap { it.cards }.associate { it.id to it.data }, catalogData, languages, eventParts, relations
    )

    /** Returns false if there is such a part in the group or it could not be written. */
    fun addEventPart(group: NarrativePartGroup, text: String): Boolean {
        val part = NarrativeEventId.cleanPart(text.trim())
        val parts = eventParts.of(group)
        if (part.isEmpty() || parts.any { it.equals(part, ignoreCase = true) }) return false
        return saveEventParts(eventParts.with(group, parts + part))
    }

    /** Ids that are already on cards keep the part. */
    fun deleteEventPart(group: NarrativePartGroup, part: String): Boolean = saveEventParts(eventParts.with(group, eventParts.of(group) - part))

    private fun saveEventParts(updated: NarrativeEventParts): Boolean {
        if (!write { store.saveEventParts(updated) }) return false
        eventParts = updated
        return true
    }

    /** The form of a card has fields for relations. */
    val usesRelations: Boolean get() = relations.isEnabled && relations.parameters.isNotEmpty()

    /** In the current language. */
    fun relationName(id: String): String = relations.parameters.find { it.id == id }?.name(codes()) ?: id

    fun cardsWithRelation(id: String): Int = boards.sumOf { board -> board.cards.count { it.data.hasRelation(id) } }

    /** Deleted relations leave the cards too. */
    fun saveRelations(updated: NarrativeRelations): Boolean {
        val deleted = relations.parameters.map { it.id }.toSet() - updated.parameters.map { it.id }.toSet()
        val saved = write {
            if (deleted.isNotEmpty()) for (board in boards) for (node in board.cards) {
                val card = node.data.withoutRelations(deleted)
                if (card == node.data) continue
                store.saveCard(board.name, node.id, card, codes())
                board.update(node.id, card)
            }
            store.saveRelations(updated)
        }
        if (saved) {
            copied = copied?.map { it.withoutRelations(deleted) }
            relations = updated
            for (board in boards) board.translate(codes(), updated)
        }
        changed()
        return saved
    }

    fun saveHud(updated: HudSettings): Boolean {
        if (!write { store.saveHud(updated) }) return false
        hud = updated
        return true
    }

    fun savePlay(updated: PlaySettings): Boolean {
        if (!write { store.savePlay(updated) }) return false
        play = updated
        return true
    }

    fun saveDifficulty(updated: DifficultySettings): Boolean {
        if (!write { store.saveDifficulty(updated) }) return false
        difficulty = updated
        return true
    }

    fun saveWorld(updated: WorldSettings): Boolean {
        if (!write { store.saveWorld(updated) }) return false
        world = updated
        return true
    }

    fun saveSeed(updated: Long): Boolean {
        if (!write { store.saveSeed(updated) }) return false
        seed = updated
        return true
    }

    /** Writes nothing if nothing has changed. */
    fun saveItems(updated: ItemSettings): Boolean {
        if (updated == items) return true
        if (!write { store.saveItems(updated) }) return false
        savedItems = updated
        return true
    }

    /** Saves an item of the catalog along with its [details] and [places]. They go first: without an entry they do no harm. */
    fun saveItem(entry: NarrativeEntryData, details: ItemDetails, places: List<MapItem> = mapItems.filter { it.item == entry.id }): Boolean =
        (details == items.details(entry.id) || saveItems(items.with(entry.id, details))) && savePlaces(entry.id, places) && saveEntry(NarrativeKind.ITEM, entry)

    /** Puts the item only in these [places]. Writes nothing if nothing has changed. */
    private fun savePlaces(itemId: String, places: List<MapItem>): Boolean {
        val known = places.associateBy { it.id }
        val old = mapItems.filter { it.item == itemId }.mapTo(HashSet()) { it.id }
        val updated = mapItems.mapNotNull { if (it.item == itemId) known[it.id] else it } + places.filter { it.id !in old }
        if (updated == mapItems) return true
        if (!write { store.saveMapItems(updated) }) return false
        mapItems = updated
        return true
    }

    /** Everybody and everything that can use items, with names in the language [code]: what the game knows, then the rest of the catalog. */
    fun itemTargets(code: String): List<ItemTarget> {
        val catalog = catalogIn(code)
        fun nameOf(kind: NarrativeKind, id: String) = catalog.find(kind, id)?.name?.takeIf { it.isNotBlank() }
        val known = itemTools.targets.map { ItemTarget(it.entityId, nameOf(NarrativeKind.CHARACTER, it.entityId) ?: it.name, it.flags) }
        val ids = known.mapTo(HashSet()) { it.entityId }
        return known + catalog.characters.filter { it.id !in ids }.map { ItemTarget(it.id, it.name.ifBlank { it.id }, emptySet()) } +
            catalog.items.filter { it.id !in ids }.map { ItemTarget(it.id, it.name.ifBlank { it.id }, items.item(it.id).flags) }
    }

    /** Other cards that wait for the same event, with the names of their tabs. */
    fun cardsWithEvent(eventId: String, except: CardNode): List<Pair<String, NarrativeCardData>> =
        if (eventId.isEmpty()) emptyList()
        else boards.flatMap { board -> board.cards.filter { it !== except && it.data.eventId == eventId }.map { board.name to it.data } }

    /**
     * Adds the entry or replaces the one with the same id. Pictures the game cannot reach are copied to it,
     * and the copies that the entry no longer uses are deleted.
     */
    fun saveEntry(kind: NarrativeKind, entry: NarrativeEntryData): Boolean {
        val old = catalogData.find(kind, entry.id)
        val saved = write {
            val imported = store.pictures.import(kind, entry, old, languages.map { it.code })
            val data = imported.entry
            val entries = catalogData.entries(kind)
            try {
                saveCatalog(catalogData.with(kind, if (old == null) entries + data else entries.map { if (it.id == data.id) data else it }))
            } catch (e: Throwable) {
                imported.undo()
                throw e
            }
            if (kind == NarrativeKind.CHARACTER && old != null) for (board in boards) for (node in board.cards) {
                val card = node.data.withRenamedSpeaker(old, data)
                if (card == node.data) continue
                store.saveCard(board.name, node.id, card, codes())
                board.update(node.id, card)
            }
            if (kind == NarrativeKind.CHARACTER && old != null) copied = copied?.map { it.withRenamedSpeaker(old, data) }
            // The files may have changed since they were read.
            for (path in data.texts.values.mapNotNull { it.picture } + data.picture) forgetPicture(path)
        }
        // The entry is safe already. A picture that is open in another program may stay.
        if (saved && old != null) write { store.pictures.deleteUnused(kind, old, catalogData) }
        forgetTexts()
        return saved
    }

    private fun forgetPicture(path: String) {
        requested -= path
        pictures -= path
    }

    fun entry(kind: NarrativeKind, id: String): NarrativeEntryData? = catalogData.find(kind, id)

    private fun saveCatalog(updated: NarrativeCatalogData) {
        store.saveCatalog(updated)
        catalogData = updated
        catalog = translatedCatalog()
    }

    fun cardsWith(kind: NarrativeKind, id: String): Int =
        boards.sumOf { board -> board.cards.count { it.data.uses(kind, id) } }

    /** Copies of pictures go with the entry. A picture of the game stays, because it may be in use elsewhere. */
    fun deleteEntry(kind: NarrativeKind, entry: NarrativeEntry) {
        val old = catalogData.find(kind, entry.id)
        val saved = write {
            for (board in boards) for (node in board.cards) {
                if (!node.data.uses(kind, entry.id)) continue
                val card = node.data.without(kind, entry.id)
                store.saveCard(board.name, node.id, card, codes())
                board.update(node.id, card)
            }
            saveCatalog(catalogData.with(kind, catalogData.entries(kind).filter { it.id != entry.id }))
            copied = copied?.map { it.without(kind, entry.id) }
        }
        if (saved && old != null) write { store.pictures.deleteUnused(kind, old, catalogData) }
        if (saved && kind == NarrativeKind.ITEM) {
            saveItems(items.withoutItem(entry.id))
            savePlaces(entry.id, emptyList())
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

    /** Reads the file or draws the art anew. Returns null if it is missing or is not a picture. */
    suspend fun loadPicture(path: String): ImageBitmap? = withContext(Dispatchers.Default) {
        try {
            val artId = NarrativeArt.idOf(path)
            if (artId != null) arts.find { it.id == artId }?.render()
            else store.readPicture(path)?.decodeToImageBitmap()?.shrunk(PREVIEW_SIDE)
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

    /**
     * Errors are caught too: a class is not found if the game was built again while it is running.
     * Then the user has to know that nothing is saved, and the changes have to stay on the screen.
     */
    private inline fun write(action: () -> Unit): Boolean = try {
        action()
        error = null
        needsRestart = false
        true
    } catch (e: Throwable) {
        error = e.message ?: e.toString()
        needsRestart = e !is Exception
        false
    }

    companion object {
        /** Enough for the largest preview. Screenshots in full size would take too much memory. */
        private const val PREVIEW_SIDE = 960

        private fun List<NarrativeLanguage>.pick(code: String) =
            find { it.code == code } ?: find { it.code.substringBefore('-') == code.substringBefore('-') } ?: first()

        private fun startCard(title: String) = NarrativeCardData(title, NarrativeCardType.EVENT)

        /** Opens the narrative or creates one with a single start card. The board shows [languageCode] if the game has it. */
        fun open(store: NarrativeStore, languageCode: String): NarrativeEditorState {
            val strings = NarrativeStrings.of(languageCode)
            val project = store.load()?.let { found ->
                if (!found.isOutdated) return@let found
                val starts = found.graph.tabs.map { it.start }.filter { it in found.recreated }
                NarrativeProject(
                    found.graph, found.cards + starts.associateWith { found.cards.getValue(it).let { card -> card.copy(title = card.title.ifBlank { strings.startTitle }) } },
                    found.catalog, found.languages, found.eventParts, found.relations, recreated = found.recreated, oldCards = found.oldCards
                ).also(store::saveAll)
            } ?: run {
                val id = NarrativeStore.newId()
                val tab = NarrativeTab(strings.firstTab, id, listOf(NarrativePlacement(id, 0, 0)))
                NarrativeProject(
                    NarrativeGraph(listOf(tab)), mapOf(id to startCard(strings.startTitle)), NarrativeCatalogData(), NarrativeStore.DEFAULT_LANGUAGES
                ).also(store::saveAll)
            }
            val catalog = try {
                store.pictures.adoptOld(project.catalog, project.languages.map { it.code }, store::saveCatalog)
            } catch (_: Exception) {
                project.catalog // The pictures are fine where they are.
            }
            return NarrativeEditorState(
                store, NarrativeProject(project.graph, project.cards, catalog, project.languages, project.eventParts, project.relations, recreated = project.recreated), languageCode,
                store.loadWorld(), store.loadHud(), store.loadPlay(), store.loadItems(), store.loadSeed(), store.loadMapItems(), store.loadDifficulty()
            )
        }
    }
}
