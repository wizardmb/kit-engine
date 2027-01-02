package com.witerius.kit.engine.narrative

import com.witerius.kit.engine.controls.PlaySettings
import com.witerius.kit.engine.hud.HudSettings
import com.witerius.kit.engine.items.ItemSettings
import com.witerius.kit.engine.items.MapItem
import com.witerius.kit.engine.items.problem
import com.witerius.kit.engine.world.DifficultySettings
import com.witerius.kit.engine.world.WorldSettings
import kotlin.random.Random
import kotlin.time.Clock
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
    /** Names of files and folders in the folder [path]. Reading intact files works without it, renaming and repair do not. */
    fun list(path: String): List<String>

    /** Reads a picture by the path that an entry keeps. Such paths may start from a folder of their own. */
    fun readPicture(path: String): ByteArray? = read(path)
    /** Turns what the user typed or picked into the path to keep. Returns null if the game cannot reach the picture there. */
    fun picturePath(path: String): String? = path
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
    val eventParts: NarrativeEventParts = NarrativeEventParts(),
    val relations: NarrativeRelations = NarrativeRelations(),
    /** Something was missing or is in an old format, so everything should be saved again. */
    val isOutdated: Boolean = false,
    /** Cards whose files are gone. They are empty now. */
    val recreated: Set<String> = emptySet(),
    /** Cards that still lie in the folder of the old format. */
    internal val oldCards: List<String> = emptyList()
)

/** A narrative for the first start, see [NarrativeStore.startWith]. Null [items] leave the standard settings of items. */
class NarrativeExample(val project: NarrativeProject, val items: ItemSettings? = null, val mapItems: List<MapItem> = emptyList())

/**
 * Reads and writes the narrative as JSON:
 * - `graph.json`: names of the tabs in their order
 * - `tabs/<name>/tab.json`: places of the cards and links of one tab
 * - `tabs/<name>/cards/<title>_<id>/card.json`: everything on a card that is common to all languages
 * - `tabs/<name>/cards/<title>_<id>/<title>_<id>_<language>.json`: texts of the card in one language
 * - `languages.json`: languages of the game
 * - `catalog.json`: characters, items and locations with paths of their pictures
 * - `events.json`: parts to build event ids from
 * - `relations.json`: what characters may feel for the main character
 * - `world.json`: biomes and the map of the planet, only after the author has changed them
 * - `seed.json`: the seed of the world, made at the first start of the game
 * - `hud.json`: how the interface of the game looks, only after the author has changed it
 * - `play.json`: modes of control and the fog of war, only after the author has changed them
 * - `difficulty.json`: levels of difficulty, only after the author has changed them
 * - `items.json`: kinds of items, their properties and who can use them, only after the author has changed something
 * - `map-items.json`: items that lie on the map, only after there is one
 * - `characters`, `items`, `locations`: copies of pictures from outside the game, see [PictureCopies]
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

    /**
     * Saves the [example] if the folder has no narrative yet, so that a new user has something to open and to change. Call it at every
     * start: what the author has changed or deleted afterwards stays as it is. Does nothing if the folder cannot be written.
     *
     * @return true if the example was saved
     */
    fun startWith(example: () -> NarrativeExample): Boolean {
        if (listOf(GRAPH, CATALOG).any { files.read(it) != null } || files.list(TABS).isNotEmpty()) return false
        val made = example()
        return try {
            if (made.items != null && files.read(ITEMS) == null) saveItems(made.items)
            if (made.mapItems.isNotEmpty()) saveMapItems(made.mapItems)
            // Goes last. Until the first of these files is there, the next start tries again.
            saveAll(made.project)
            true
        } catch (_: Exception) {
            false
        }
    }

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
            for (tab in whole) {
                val folders = if (hasOldGraph) emptyList() else files.list(cardsFolder(tab.name))
                for (place in tab.cards) {
                    if (place.id in cards) damaged("card ${place.id} is listed twice")
                    val isStart = place.id == tab.start
                    val card = if (hasOldGraph) oldCard(place.id, isStart, codes) else card(tab.name, place, folders, isStart, codes)
                    // A link starts from an answer, so the answer has to be there.
                    val lost = tab.links.filter { it.from == place.id }.mapNotNull { it.outcome }.distinct() - card.exits.toSet()
                    if (lost.isNotEmpty()) isOutdated = true
                    cards[place.id] = card.copy(outcomes = card.outcomes + lost)
                }
            }
            val catalog = catalog()
            if (saved == null) isOutdated = true
            return NarrativeProject(
                NarrativeGraph(whole), cards, catalog, saved ?: foundLanguages(hasOldGraph),
                read(EVENTS, NarrativeEventParts.serializer()) ?: NarrativeEventParts(), relations(), isOutdated, recreated, oldCards
            )
        }

        private fun relations(): NarrativeRelations {
            val relations = read(RELATIONS, NarrativeRelations.serializer()) ?: return NarrativeRelations()
            relations.parameters.find { !it.isValid }?.let { throw NarrativeFormatException("$RELATIONS: \"${it.id}\" has a wrong id or limits") }
            if (relations.parameters.distinctBy { it.id }.size != relations.parameters.size) throw NarrativeFormatException("$RELATIONS: an id is listed twice")
            return relations
        }

        private fun readTab(name: String): NarrativeTab {
            val file = read(tabPath(name), TabFile.serializer())
            if (file != null) return NarrativeTab(name, file.start, file.cards, file.links)
            isOutdated = true
            // Places and links are lost, but the cards may be there.
            val places = files.list(cardsFolder(name)).associateBy { it.substringAfterLast('_') }.filterKeys(::isValidId)
                .ifEmpty { newId().let { mapOf(it to it) } }.entries
                .mapIndexed { i, [id, folder] -> NarrativePlacement(id, i * NEXT_CARD, 0, folder) }
            return NarrativeTab(name, places.first().id, places)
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

        private fun card(tab: String, place: NarrativePlacement, folders: List<String>, isStart: Boolean, codes: List<String>): NarrativeCardData {
            val id = place.id
            val name = place.folder.takeIf { it in folders } ?: folders.folderOf(id) ?: place.folder.takeIf { isNameOf(id, it) } ?: id
            val folder = "${cardsFolder(tab)}/$name"
            val file = read("$folder/$CARD", CardFile.serializer())
                ?: return rescued(folder, id) ?: empty(id, isStart, if (name == id) "" else name.removeSuffix("_$id"))
            if (name != nameOf(id, file.title) || name != place.folder) isOutdated = true
            mentioned += file.languages
            val texts = LinkedHashMap<String, NarrativeCardText>()
            // Files are looked for only if one is not where it should be.
            val others by lazy(LazyThreadSafetyMode.NONE) { files.list(folder).associateBy { languageOf(id, it) } }
            for (code in (codes + file.languages).distinct()) {
                val text = readText("$folder/${textFile(id, file.title, code)}", file.type)
                if (text == null) isOutdated = true
                val found = text ?: others[code]?.let { readText("$folder/$it", file.type) }
                if (found != null) texts[code] = found
            }
            return file.toData(texts)
        }

        /** Texts of tasks used to be in the description. Files without `task` are from that time. */
        private fun readText(path: String, type: NarrativeCardType): NarrativeCardText? {
            val file = readJson(path) ?: return null
            val text = decode(path, NarrativeCardText.serializer(), file)
            val isOld = type == NarrativeCardType.ACTION && "task" !in file.jsonObject
            return if (isOld) text.copy(description = "", task = text.description) else text
        }

        /** Without `card.json` the texts and the title are still in the other files. */
        private fun rescued(folder: String, id: String): NarrativeCardData? {
            val found = files.list(folder).filter { languageOf(id, it) != null }
            if (found.isEmpty()) return null
            isOutdated = true
            val texts = found.associate { checkNotNull(languageOf(id, it)) to checkNotNull(read("$folder/$it", NarrativeCardText.serializer())) }
            mentioned += texts.keys
            val name = found.first().substringBeforeLast('_')
            val title = if (name == id) "" else if (name.endsWith("_$id")) name.removeSuffix("_$id") else name.removePrefix("${id}_")
            return CardFile(title, outcomes = texts.values.flatMap { it.outcomes.keys }.distinct()).toData(texts)
        }

        /** The name of the folder may still tell the [title]. */
        private fun empty(id: String, isStart: Boolean, title: String = ""): NarrativeCardData {
            isOutdated = true
            recreated += id
            return NarrativeCardData(title, if (isStart) NarrativeCardType.EVENT else NarrativeCardType.DIALOGUE)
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

    /** Saves the card with its texts. The folder and the files take the name after the title. */
    fun saveCard(tab: String, id: String, card: NarrativeCardData, languages: List<String>) =
        saveCard(tab, id, card, languages, files.list(cardsFolder(tab)))

    private fun saveCard(tab: String, id: String, card: NarrativeCardData, languages: List<String>, folders: List<String>) {
        val folder = cardFolder(tab, id, card.title)
        val old = folders.folderOf(id)?.let { "${cardsFolder(tab)}/$it" }
        if (old != null && old != folder) files.move(old, folder)
        // Texts in the languages that were taken off the list follow the title too.
        val present = if (old == null) mutableListOf() else files.list(folder).toMutableList()
        for (name in present.toList()) {
            val target = textFile(id, card.title, languageOf(id, name) ?: continue)
            if (name == target) continue
            present -= name
            // To Windows names that differ only in case are the same file.
            if (present.any { it.equals(target, ignoreCase = true) }) files.delete("$folder/$name")
            else files.move("$folder/$name", "$folder/$target")
            present += target
        }
        val codes = (languages + card.texts.keys).distinct()
        for (code in codes) saveText(tab, id, card, code)
        write("$folder/$CARD", CardFile.serializer(), CardFile(card, codes))
    }

    /** Saves only the texts in one language. */
    fun saveText(tab: String, id: String, card: NarrativeCardData, code: String) {
        val text = card.texts[code] ?: NarrativeCardText()
        // Empty answers show a translator what is to be filled in.
        val complete = text.copy(outcomes = card.outcomes.associateWith { text.outcomes[it].orEmpty() })
        write("${cardFolder(tab, id, card.title)}/${textFile(id, card.title, code)}", NarrativeCardText.serializer(), complete)
    }

    fun deleteCard(tab: String, id: String) {
        require(isValidId(id))
        files.list(cardsFolder(tab)).folderOf(id)?.let { files.delete("${cardsFolder(tab)}/$it") }
    }

    fun saveLanguages(languages: List<NarrativeLanguage>) {
        require(languages.isNotEmpty())
        write(LANGUAGES, ListSerializer(NarrativeLanguage.serializer()), languages)
    }

    /** Writes everything, except the pictures, in the current format. Files of the old one go last. */
    fun saveAll(project: NarrativeProject) {
        val codes = project.languages.map { it.code }
        for (tab in project.graph.tabs) {
            val folders = files.list(cardsFolder(tab.name))
            for (place in tab.cards) saveCard(tab.name, place.id, project.cards.getValue(place.id), codes, folders)
            saveTab(tab.copy(cards = tab.cards.map { it.copy(folder = nameOf(it.id, project.cards.getValue(it.id).title)) }))
        }
        saveCatalog(project.catalog)
        saveLanguages(project.languages)
        saveEventParts(project.eventParts)
        saveRelations(project.relations)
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

    fun saveEventParts(parts: NarrativeEventParts) = write(EVENTS, NarrativeEventParts.serializer(), parts)

    fun saveRelations(relations: NarrativeRelations) = write(RELATIONS, NarrativeRelations.serializer(), relations)

    /** Returns null if the world was never set up. Throws [NarrativeFormatException] if the file is damaged. */
    fun loadWorld(): WorldSettings? {
        val world = read(WORLD, WorldSettings.serializer()) ?: return null
        val problem = world.problem() ?: world.biomes.find { !isValidId(it.id) }?.let { "invalid biome id \"${it.id}\"" }
        if (problem != null) throw NarrativeFormatException("$WORLD: $problem")
        return world
    }

    fun saveWorld(world: WorldSettings) = write(WORLD, WorldSettings.serializer(), world)

    /** Returns null if the game has not started yet. Throws [NarrativeFormatException] if the file is damaged. */
    fun loadSeed(): Long? = read(SEED, SeedFile.serializer())?.seed

    fun saveSeed(seed: Long) = write(SEED, SeedFile.serializer(), SeedFile(seed))

    /**
     * The world for the game to build: the one of the author, or [standard] until there is one, with its seed.
     * At the first start the seed is made from the current time and saved, so later the world is the same.
     * If the folder cannot be written, for example in resources of a built game, the seed stays 0: otherwise every start
     * would give another world.
     */
    fun openWorld(standard: WorldSettings): WorldSettings {
        val world = loadWorld() ?: standard
        val seed = loadSeed() ?: newSeed().let { made ->
            try {
                saveSeed(made)
                made
            } catch (_: Exception) {
                0
            }
        }
        return world.copy(seed = seed)
    }

    /** Returns null if the interface was never set up. Throws [NarrativeFormatException] if the file is damaged. */
    fun loadHud(): HudSettings? {
        val hud = read(HUD, HudSettings.serializer()) ?: return null
        hud.problem()?.let { throw NarrativeFormatException("$HUD: $it") }
        return hud
    }

    fun saveHud(hud: HudSettings) = write(HUD, HudSettings.serializer(), hud)

    /** Returns null if the rules of playing were never set up. Throws [NarrativeFormatException] if the file is damaged. */
    fun loadPlay(): PlaySettings? {
        val play = read(PLAY, PlaySettings.serializer()) ?: return null
        play.problem()?.let { throw NarrativeFormatException("$PLAY: $it") }
        return play
    }

    fun savePlay(play: PlaySettings) = write(PLAY, PlaySettings.serializer(), play)

    /** Returns null if levels of difficulty were never set up. Throws [NarrativeFormatException] if the file is damaged. */
    fun loadDifficulty(): DifficultySettings? {
        val difficulty = read(DIFFICULTY, DifficultySettings.serializer()) ?: return null
        val problem = difficulty.problem() ?: difficulty.levels.find { !isValidId(it.id) }?.let { "invalid level id \"${it.id}\"" }
        if (problem != null) throw NarrativeFormatException("$DIFFICULTY: $problem")
        return difficulty
    }

    fun saveDifficulty(difficulty: DifficultySettings) = write(DIFFICULTY, DifficultySettings.serializer(), difficulty)

    /** Returns null if items were never set up. Throws [NarrativeFormatException] if the file is damaged. */
    fun loadItems(): ItemSettings? {
        val items = read(ITEMS, ItemSettings.serializer()) ?: return null
        val ids = items.categories.map { it.id } + items.groups.map { it.id } + items.properties.map { it.id } + items.items.keys
        val problem = items.problem() ?: ids.find { !isValidId(it) }?.let { "invalid id \"$it\"" }
        if (problem != null) throw NarrativeFormatException("$ITEMS: $problem")
        return items
    }

    fun saveItems(items: ItemSettings) = write(ITEMS, ItemSettings.serializer(), items)

    /** Items that lie on the map, for MapItems. Throws [NarrativeFormatException] if the file is damaged. */
    fun loadMapItems(): List<MapItem> {
        val items = read(MAP_ITEMS, ListSerializer(MapItem.serializer())) ?: return emptyList()
        val problem = items.problem() ?: items.find { !isValidId(it.id) }?.let { "invalid id \"${it.id}\"" }
        if (problem != null) throw NarrativeFormatException("$MAP_ITEMS: $problem")
        return items
    }

    fun saveMapItems(items: List<MapItem>) = write(MAP_ITEMS, ListSerializer(MapItem.serializer()), items)

    fun readPicture(path: String): ByteArray? = files.readPicture(path)

    internal val pictures = PictureCopies(files)

    private fun tabFolder(name: String): String {
        require(NarrativeNames.isValid(name)) { "A tab cannot have the name \"$name\"" }
        return "$TABS/$name"
    }

    private fun tabPath(name: String) = "${tabFolder(name)}/tab.json"

    private fun cardsFolder(tab: String) = "${tabFolder(tab)}/cards"

    private fun cardFolder(tab: String, id: String, title: String): String {
        require(isValidId(id))
        return "${cardsFolder(tab)}/${nameOf(id, title)}"
    }

    private fun textFile(id: String, title: String, code: String) = "${nameOf(id, title)}_$code.json"

    /** Cards are told apart by ids, so the folder is found even if the title in its name is another one. */
    private fun List<String>.folderOf(id: String): String? = find { it == id } ?: find { isNameOf(id, it) }

    /** The language of the file with texts of the card, or null if it is something else. The id used to go before the title. */
    private fun languageOf(id: String, file: String): String? {
        if (!file.endsWith(".json") || '_' !in file) return null
        val name = file.substringBeforeLast('_')
        return if (isNameOf(id, name) || name.startsWith("${id}_")) file.removeSuffix(".json").substringAfterLast('_') else null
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
    private class SeedFile(val seed: Long)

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
        val eventId: String = "",
        val speakerId: String = "",
        val outcomes: List<String> = emptyList(),
        val characters: List<String> = emptyList(),
        val items: List<String> = emptyList(),
        val locations: List<String> = emptyList(),
        val effects: Map<String, List<NarrativeEffect>> = emptyMap(),
        val requirements: List<NarrativeRequirement> = emptyList(),
        val isFallback: Boolean = false,
        val isRepeatable: Boolean = false,
        val meetings: List<Long> = emptyList(),
        val itemChanges: List<NarrativeItemAmount> = emptyList(),
        val outcomeItems: Map<String, List<NarrativeItemAmount>> = emptyMap(),
        /** Codes that have files, including the languages that were taken off the list. */
        val languages: List<String> = emptyList()
    ) {
        constructor(card: NarrativeCardData, languages: List<String>) : this(
            card.title, card.type, card.separateStart, card.startCondition, card.eventId, card.speakerId, card.outcomes,
            card.characters, card.items, card.locations, card.effects, card.requirements, card.isFallback, card.isRepeatable, card.meetings,
            card.itemChanges, card.outcomeItems,
            languages
        )

        fun toData(texts: Map<String, NarrativeCardText>) = NarrativeCardData(
            title, type, separateStart, startCondition, eventId, speakerId, outcomes, characters, items, locations,
            texts.mapValues { [_, text] -> text.copy(outcomes = text.outcomes.filter { it.key in outcomes && it.value.isNotBlank() }) }
                .filterValues { it != NarrativeCardText() },
            effects.filter { [id, list] -> id in outcomes && list.isNotEmpty() }, requirements, isFallback, isRepeatable, meetings,
            itemChanges, outcomeItems.filter { [id, list] -> id in outcomes && list.isNotEmpty() }
        )
    }

    companion object {
        private const val GRAPH = "graph.json"
        private const val TABS = "tabs"
        private const val CARD = "card.json"
        private const val EVENTS = "events.json"
        private const val RELATIONS = "relations.json"
        private const val WORLD = "world.json"
        private const val SEED = "seed.json"
        private const val HUD = "hud.json"
        private const val PLAY = "play.json"
        private const val DIFFICULTY = "difficulty.json"
        private const val ITEMS = "items.json"
        private const val MAP_ITEMS = "map-items.json"
        private const val CATALOG = "catalog.json"
        private const val LANGUAGES = "languages.json"
        /** From a card to the one created next to it. */
        private const val NEXT_CARD = 400

        /** A new narrative starts with these. */
        val DEFAULT_LANGUAGES = listOf(NarrativeLanguage("en", "English"), NarrativeLanguage("ru", "Русский"))

        /** Another seed of the world every millisecond. */
        internal fun newSeed(): Long = Clock.System.now().toEpochMilliseconds()

        /** Ids become names of files and folders. */
        fun isValidId(id: String): Boolean =
            id.isNotEmpty() && id.length <= 64 && id.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' || it == '-' }

        /** What the folder of the card and the beginnings of its files are called. */
        internal fun nameOf(id: String, title: String): String {
            val name = NarrativeNames.clean(title)
            return if (name.isEmpty()) id else "${name}_$id"
        }

        internal fun isNameOf(id: String, name: String) = name == id || name.endsWith("_$id")

        /** Random, so that cards added in two git branches do not collide. */
        internal fun newId(isTaken: (String) -> Boolean = { false }): String {
            while (true) {
                val id = Random.nextInt().toUInt().toString(16).padStart(8, '0')
                if (!isTaken(id)) return id
            }
        }
    }
}
