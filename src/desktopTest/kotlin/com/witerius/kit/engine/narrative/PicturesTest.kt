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
            assertEquals("drawable/tripod.png", files.importPicture(typed))
        }
        // The author may write the path before the picture is drawn.
        assertEquals("drawable/later.png", files.importPicture("drawable/later.png"))
        assertFalse(File(folder, "images").exists())
    }

    @Test
    fun pictureFromElsewhereIsCopied() {
        val state = open()
        val shot = put("desktop/mill.png")
        val mill = NarrativeEntryData("mill", shot.path, NarrativePictureType.SCREENSHOT)
        assertTrue(state.saveEntry(NarrativeKind.LOCATION, mill))
        assertEquals(mill.copy(picture = "files/narrative/images/mill.png"), saved(NarrativeKind.LOCATION))
        assertTrue(File(resources, "files/narrative/images/mill.png").isFile)

        assertEquals("files/narrative/images/mill.png", files.importPicture(shot.path), "the same picture is not copied twice")
        val other = put("other/mill.png", png(20, 20))
        assertEquals("files/narrative/images/mill-2.png", files.importPicture(other.path))

        assertFalse(state.saveEntry(NarrativeKind.LOCATION, mill.copy(picture = File(root, "desktop/none.png").path)))
        assertNotNull(state.error)
        assertEquals("files/narrative/images/mill.png", saved(NarrativeKind.LOCATION).picture)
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
    }
}
