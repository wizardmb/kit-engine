package com.witerius.kit.engine.narrative

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class PicturesTest {
    private val root: File = createTempDirectory("kit-pictures").toFile()
    private val resources = File(root, "resources")
    private val folder = File(resources, "files/narrative")
    private val files = NarrativeFolder(folder, resources)
    private val store = NarrativeStore(files)

    @AfterTest
    fun cleanUp() {
        root.deleteRecursively()
    }

    private fun open() = NarrativeEditorState.open(store, "ru")
    private fun put(path: String, bytes: ByteArray = png()) = File(root, path).apply { parentFile.mkdirs(); writeBytes(bytes) }
    private fun saved(kind: NarrativeKind) = assertNotNull(store.load()).catalog.entries(kind).single()

    @Test
    fun pictureOfTheGameIsKeptAsAPath() {
        val sprite = put("resources/drawable/tripod.png")
        for (typed in listOf("drawable/tripod.png", "drawable\\tripod.png", sprite.path, "\"${sprite.path}\"", " drawable/../drawable/tripod.png ")) {
            if ('\\' in typed && File.separatorChar != '\\') continue
            assertNotNull(files.readPicture(typed), typed)
            assertEquals("drawable/tripod.png", files.picturePath(typed))
        }
        // The author may write the path before the picture is drawn.
        assertEquals("drawable/later.png", files.picturePath("drawable/later.png"))
        assertTrue(open().saveEntry(NarrativeKind.ITEM, NarrativeEntryData("tripod", sprite.path)))
        assertEquals("drawable/tripod.png", saved(NarrativeKind.ITEM).picture)
        assertFalse(File(folder, "items").exists())
    }

    private fun copies() = NarrativeKind.entries.flatMap { kind ->
        File(folder, kind.name.lowercase() + "s").walk().filter { it.isFile }.map { it.relativeTo(folder).invariantSeparatorsPath }
    }.toSet()

    @Test
    fun entryOwnsItsCopies() {
        val state = open()
        val shot = put("desktop/mill.png")
        val mill = NarrativeEntryData("mill", shot.path, NarrativePictureType.SCREENSHOT).with("ru", NarrativeEntryText("Мельница: старая"))
        fun save(entry: NarrativeEntryData) = assertTrue(state.saveEntry(NarrativeKind.LOCATION, entry), state.error)
        save(mill)
        val name = "Мельница старая_mill"
        assertEquals(setOf("locations/$name/location_$name.png"), copies())
        assertEquals("files/narrative/locations/$name/location_$name.png", saved(NarrativeKind.LOCATION).picture)

        // Saving it again changes nothing.
        save(saved(NarrativeKind.LOCATION))
        assertEquals(setOf("locations/$name/location_$name.png"), copies())

        // One language gets a copy of its own, first of the common picture and then of another one.
        val common = saved(NarrativeKind.LOCATION)
        save(common.with("en", NarrativeEntryText("Mill", picture = common.picture)))
        val other = put("other/shot.PNG", png(20, 20))
        save(saved(NarrativeKind.LOCATION).with("en", NarrativeEntryText("Mill", picture = other.path)).copy(picture = other.path))
        // English is the first language of the game, so its name is in the files now.
        assertEquals(setOf("locations/Mill_mill/location_Mill_mill.png", "locations/Mill_mill/location_Mill_mill_en.png"), copies())
        for (picture in listOf("en", "ru").map { saved(NarrativeKind.LOCATION).inLanguage(it).picture }) {
            assertTrue(assertNotNull(files.readPicture(picture)).contentEquals(other.readBytes()))
        }

        // Only the case of the name changes, so the folder stays.
        save(saved(NarrativeKind.LOCATION).let { it.with("en", it.texts.getValue("en").copy(name = "MILL")) })
        assertNotNull(files.readPicture(saved(NarrativeKind.LOCATION).picture))
        assertEquals(2, copies().size)

        save(saved(NarrativeKind.LOCATION).copy(picture = "").with("en", NarrativeEntryText("Mill")))
        assertEquals(emptySet(), copies())
        assertFalse(File(folder, "locations").exists())
        save(mill)
        state.deleteEntry(NarrativeKind.LOCATION, state.catalog.locations.single())
        assertEquals(emptySet(), copies())
        assertTrue(shot.isFile && other.isFile, "originals stay")
    }

    @Test
    fun sameNameWithAnotherPictureReplacesTheCopy() {
        val state = open()
        val first = put("a/x.png")
        val second = put("b/x.png", png(20, 20))
        state.saveEntry(NarrativeKind.ITEM, NarrativeEntryData("key", first.path))
        val path = saved(NarrativeKind.ITEM).picture
        assertTrue(state.saveEntry(NarrativeKind.ITEM, NarrativeEntryData("key", second.path)))
        assertEquals(path, saved(NarrativeKind.ITEM).picture)
        assertTrue(assertNotNull(files.readPicture(path)).contentEquals(second.readBytes()))
        // Someone else's file with the same name is not overwritten.
        state.deleteEntry(NarrativeKind.ITEM, state.catalog.items.single())
        val foreign = put("resources/files/narrative/items/key/item_key.png", png(30, 30))
        assertTrue(state.saveEntry(NarrativeKind.ITEM, NarrativeEntryData("key", second.path)))
        assertEquals(setOf("items/key/item_key.png", "items/key/item_key-2.png"), copies())
        state.deleteEntry(NarrativeKind.ITEM, state.catalog.items.single())
        assertTrue(foreign.isFile)
        assertEquals(setOf("items/key/item_key.png"), copies())
    }

    /** Another entry may use the copy if its path was typed by hand. */
    @Test
    fun copyInUseIsNotDeleted() {
        val state = open()
        state.saveEntry(NarrativeKind.ITEM, NarrativeEntryData("key", put("a/x.png").path))
        val path = saved(NarrativeKind.ITEM).picture
        val catalog = File(folder, "catalog.json")
        catalog.writeText(catalog.readText().replace("\"locations\": []", "\"locations\": [{\"id\": \"mill\", \"picture\": \"$path\", \"texts\": {}}]"))
        val reopened = open()
        reopened.deleteEntry(NarrativeKind.ITEM, reopened.catalog.items.single())
        assertNotNull(files.readPicture(path))
        // Saving gives the second entry a copy of its own.
        reopened.saveEntry(NarrativeKind.LOCATION, NarrativeEntryData("mill", path))
        assertTrue("locations/mill/location_mill.png" in copies())
    }

    @Test
    fun failedSaveKeepsThePictures() {
        var failure: Throwable? = null
        val broken = object : NarrativeFiles by files {
            override fun write(path: String, bytes: ByteArray) {
                if (path == "catalog.json") failure?.let { throw it }
                files.write(path, bytes)
            }
        }
        val state = NarrativeEditorState.open(NarrativeStore(broken), "ru")
        val first = put("a/x.png")
        val second = put("b/x.png", png(20, 20))
        assertFalse(state.saveEntry(NarrativeKind.ITEM, NarrativeEntryData("key", File(root, "none.png").path)))
        assertTrue(state.saveEntry(NarrativeKind.ITEM, NarrativeEntryData("key", first.path)))
        val before = File(folder, "catalog.json").readText()
        // This is what happens if the game is built again while it is running.
        for (error in listOf(java.io.IOException("disk"), NoClassDefFoundError("a/B"))) {
            failure = error
            assertFalse(state.saveEntry(NarrativeKind.ITEM, NarrativeEntryData("key", second.path).with("ru", NarrativeEntryText(picture = second.path))))
            assertEquals(error is Error, NarrativeStrings.English.needsRestart in assertNotNull(state.errorText(NarrativeStrings.English)))
            assertEquals(before, File(folder, "catalog.json").readText())
            assertEquals(setOf("items/key/item_key.png"), copies())
            assertTrue(File(folder, "items/key/item_key.png").readBytes().contentEquals(first.readBytes()))
        }
        failure = null
        assertTrue(state.saveEntry(NarrativeKind.ITEM, NarrativeEntryData("key", second.path)))
        assertNull(state.errorText(NarrativeStrings.English))
    }

    /** Copies of all entries used to lie in one folder. */
    @Test
    fun oldCopiesMoveToTheirEntries() {
        open()
        val shared = put("resources/files/narrative/images/a.png")
        val unknown = put("resources/files/narrative/images/b.png", png(20, 20))
        put("resources/files/narrative/catalog.json", """{"characters": [
            {"id": "a", "picture": "files/narrative/images/a.png", "texts": {"ru": {"name": "Аня"}}},
            {"id": "b", "picture": "files/narrative/images/a.png", "texts": {"ru": {"picture": "files/narrative/images/gone.png"}}}]}""".encodeToByteArray())
        val state = open()
        assertNull(state.error)
        assertEquals(setOf("characters/Аня_a/character_Аня_a.png", "characters/b/character_b.png"), copies())
        assertEquals("files/narrative/characters/Аня_a/character_Аня_a.png", state.catalog.characters.first().picture)
        assertEquals("files/narrative/images/gone.png", state.catalog.characters.last().picture)
        assertFalse(shared.exists())
        assertTrue(unknown.isFile, "nobody knows whose it is")
    }

    @Test
    fun entriesAreFoundByAnyNameAndId() {
        val state = open()
        fun add(id: String, vararg names: Pair<String, String>) =
            state.saveEntry(NarrativeKind.CHARACTER, NarrativeEntryData(id, texts = names.associate { [code, name] -> code to NarrativeEntryText(name) }))
        add("npc_big_tripod", "ru" to "Старый треног")
        add("TRIPOD", "ru" to "Треног", "en" to "Tripod")
        add("ant", "en" to "Warrior ant")
        fun find(query: String) = state.search(NarrativeKind.CHARACTER, query, "ru").map { it.id }
        assertEquals(listOf("TRIPOD", "npc_big_tripod"), find("тре"))
        assertEquals(listOf("TRIPOD", "npc_big_tripod"), find(" tripod "))
        assertEquals(listOf("ant"), find("WARRIOR"))
        assertEquals(3, find("").size)
        assertEquals(emptyList(), find("zzz"))
        assertEquals("Warrior ant", state.search(NarrativeKind.CHARACTER, "ant", "ru").single().name)
    }

    @Test
    fun languageMayHaveItsOwnPicture() {
        val state = open()
        val sign = NarrativeEntryData("sign", "drawable/sign.png")
            .with("ru", NarrativeEntryText("Вывеска"))
            .with("en", NarrativeEntryText(picture = "drawable/sign-en.png"))
        state.saveEntry(NarrativeKind.ITEM, sign)
        val saved = saved(NarrativeKind.ITEM)
        assertEquals("drawable/sign.png", saved.inLanguage("ru").picture)
        assertEquals("drawable/sign.png", saved.inLanguage("de", listOf("en", "ru")).picture)
        assertEquals("drawable/sign-en.png", saved.inLanguage("en", listOf("ru")).picture)
        assertEquals("Вывеска", saved.inLanguage("en", listOf("ru")).name)
    }

    @Test
    fun oldIconsBecomePictures() {
        val state = open()
        val card = state.board.startId
        put("resources/files/narrative/icons/item-key.png")
        put("resources/files/narrative/catalog.json", """{"items": [{"id": "key", "name": "Ключ", "icon": "icons/item-key.png"}]}""".encodeToByteArray())
        val catalog = open().catalog
        assertEquals(NarrativeEntry("key", "Ключ", picture = "files/narrative/icons/item-key.png"), catalog.items.single())
        assertNotNull(files.readPicture(catalog.items.single().picture))
        assertFalse(assertNotNull(store.load()).isOutdated)
        assertEquals(card, state.board.startId)
    }

    @Test
    fun previewIsSmall() = runBlocking {
        put("resources/big.png", png(3000, 1500))
        put("resources/text.png", "not a picture".encodeToByteArray())
        val state = open()
        val preview = assertNotNull(state.loadPicture("big.png"))
        assertEquals(960 to 480, preview.width to preview.height)
        assertNull(state.loadPicture("text.png"))
        assertNull(state.loadPicture("none.png"))
        assertNull(state.loadPicture("a:b*?"))
    }

    @Test
    fun speakerIsFilledInAllLanguages() {
        val tripod = NarrativeEntryData("TRIPOD", texts = mapOf("ru" to NarrativeEntryText("Треног"), "en" to NarrativeEntryText("Tripod")))
        val card = NarrativeCardData().with("ru", NarrativeCard("Встреча", dialogue = NarrativeDialogue("Кто-то", "", "Стой!"))).withSpeaker(tripod)
        assertEquals(NarrativeDialogue("Треног", "TRIPOD", "Стой!"), card.inLanguage("ru").dialogue)
        assertEquals(NarrativeDialogue("Tripod", "TRIPOD", ""), card.inLanguage("en").dialogue)

        val ant = NarrativeEntryData("ANT", texts = mapOf("ru" to NarrativeEntryText("Муравей")))
        val next = card.copy(characters = listOf("TRIPOD", "RHINO")).withSpeaker(ant)
        assertEquals(listOf("ANT", "RHINO"), next.references(NarrativeKind.CHARACTER), "only the speaker is replaced")
        assertEquals(NarrativeDialogue("Муравей", "ANT", "Стой!"), next.inLanguage("ru").dialogue)
        val none = next.withReferences(NarrativeKind.CHARACTER, listOf("RHINO"))
        assertEquals(NarrativeDialogue("", "", "Стой!"), none.inLanguage("ru").dialogue)
    }

    @Test
    fun speakerFollowsCatalog() {
        val tripod = NarrativeEntryData("TRIPOD", texts = mapOf("ru" to NarrativeEntryText("Треног")))
        val state = open()
        state.saveEntry(NarrativeKind.CHARACTER, tripod)
        val node = state.board.start
        state.saveCard(node, node.data.withSpeaker(tripod))
        state.saveEntry(NarrativeKind.CHARACTER, tripod.with("ru", NarrativeEntryText("Костыль")))
        assertEquals("Костыль", node.card.dialogue?.speakerName)

        state.saveCard(node, node.card.copy(dialogue = NarrativeDialogue("Незнакомец", "TRIPOD")))
        state.saveEntry(NarrativeKind.CHARACTER, tripod)
        assertEquals("Незнакомец", node.card.dialogue?.speakerName, "a name of the card's own stays")
        state.deleteEntry(NarrativeKind.CHARACTER, state.catalog.characters.single())
        assertNull(node.card.dialogue)
    }
}
