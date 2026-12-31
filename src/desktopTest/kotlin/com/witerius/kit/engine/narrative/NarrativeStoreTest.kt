package com.witerius.kit.engine.narrative

import androidx.compose.ui.geometry.Offset
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jetbrains.skia.Image
import org.jetbrains.skia.Surface

class NarrativeStoreTest {
    private val folder: File = createTempDirectory("kit-narrative").toFile()
    private val store = NarrativeStore(NarrativeFolder(folder))

    @AfterTest
    fun cleanUp() {
        folder.deleteRecursively()
    }

    private fun open() = NarrativeEditorState.open(store, NarrativeStrings.English)

    @Test
    fun newNarrativeHasOneStartCard() {
        assertNull(store.load())
        val state = open()
        assertEquals(1, state.board.cards.size)
        assertEquals(state.board.startId, assertNotNull(store.load()).graph.tabs.single().start)
    }

    @Test
    fun everythingSurvivesReopening() {
        val state = open()
        val start = state.board.start
        val card = NarrativeCard(
            title = "Встреча", type = NarrativeCardType.ACTION, separateStart = true, startCondition = "Есть ключ",
            description = "Описание\nв две строки", dialogue = NarrativeDialogue("Треног", "TRIPOD", "Стой!"),
            outcomes = listOf(NarrativeOutcome("a", "Бежать"), NarrativeOutcome("b", "Остаться")), characters = listOf("TRIPOD")
        )
        val node = assertNotNull(state.addCard(Offset(400f, 20f)))
        assertTrue(state.saveCard(node, card))
        state.saveEntry(NarrativeKind.CHARACTER, NarrativeEntry("TRIPOD", "Треног", "На костылях"), png())
        state.connect(start, null, node)
        state.connect(node, "b", start)
        state.addTab("Строительство", "Старт")

        val project = assertNotNull(store.load())
        assertEquals(listOf("Story", "Строительство"), project.graph.tabs.map { it.name })
        assertEquals(card, project.cards[node.id])
        assertEquals(
            listOf(NarrativeLink(start.id, node.id), NarrativeLink(node.id, start.id, "b")), project.graph.tabs.first().links
        )
        val entry = project.catalog.characters.single()
        assertEquals("icons/character-TRIPOD.png", entry.icon)
        assertTrue(File(folder, "cards/${node.id}/card.json").isFile)
        assertTrue(folder.walk().none { it.name.endsWith(".tmp") })
    }

    @Test
    fun removedOutcomeLosesItsLinks() {
        val state = open()
        val start = state.board.start
        val node = assertNotNull(state.addCard(Offset(400f, 0f)))
        state.saveCard(start, start.card.copy(outcomes = listOf(NarrativeOutcome("a"), NarrativeOutcome("b"))))
        state.connect(start, "a", node)
        state.connect(start, "b", node)
        state.saveCard(start, start.card.copy(outcomes = listOf(NarrativeOutcome("b"))))
        assertEquals(listOf(NarrativeLink(start.id, node.id, "b")), assertNotNull(store.load()).graph.tabs.single().links)
    }

    @Test
    fun deletedCardAndTabLeaveNoFiles() {
        val state = open()
        val story = state.board
        val node = assertNotNull(state.addCard(Offset(400f, 0f)))
        state.connect(story.start, null, node)
        state.deleteCard(node)
        assertFalse(File(folder, "cards/${node.id}").exists())
        assertTrue(assertNotNull(store.load()).graph.tabs.single().links.isEmpty())

        state.addTab("Other", "Start")
        val other = state.board.startId
        state.deleteTab(state.board)
        assertFalse(File(folder, "cards/$other").exists())
        assertTrue(state.board === story)
        state.deleteTab(story)
        assertEquals(1, state.boards.size)
    }

    @Test
    fun deletedEntryLeavesCards() {
        val state = open()
        val start = state.board.start
        state.saveEntry(NarrativeKind.ITEM, NarrativeEntry("key", "Key"), png())
        state.saveCard(start, start.card.copy(items = listOf("key")))
        assertEquals(1, state.cardsWith(NarrativeKind.ITEM, "key"))
        state.deleteEntry(NarrativeKind.ITEM, state.catalog.items.single())
        val project = assertNotNull(store.load())
        assertTrue(project.cards.getValue(start.id).items.isEmpty())
        assertTrue(project.catalog.items.isEmpty())
        assertFalse(File(folder, "icons/item-key.png").exists())
    }

    @Test
    fun damagedDataIsReportedAndLeftAsIs() {
        val state = open()
        val path = "cards/${state.board.startId}/card.json"
        File(folder, path).writeText("{ \"title\": ")
        assertTrue(path in assertFailsWith<NarrativeFormatException> { store.load() }.message!!)
        assertEquals("{ \"title\": ", File(folder, path).readText())
        File(folder, path).delete()
        assertTrue("missing" in assertFailsWith<NarrativeFormatException> { store.load() }.message!!)
    }

    @Test
    fun failedWriteIsReported() {
        val files = object : NarrativeFiles by NarrativeFolder(folder) {
            override fun write(path: String, bytes: ByteArray) = throw java.io.IOException("Disk is full")
        }
        open()
        val project = assertNotNull(store.load())
        val state = NarrativeEditorState(NarrativeStore(files), project)
        val start = state.board.start
        assertFalse(state.saveCard(start, start.card.copy(title = "New")))
        assertEquals("Disk is full", state.error)
        assertEquals(project.cards.getValue(start.id), start.card)
    }

    @Test
    fun pathsStayInsideTheFolder() {
        val files = NarrativeFolder(folder)
        assertFailsWith<IllegalArgumentException> { files.write("../outside.json", ByteArray(0)) }
        assertFailsWith<IllegalArgumentException> { files.delete("") }
        assertFailsWith<IllegalArgumentException> { store.saveCard("../a", NarrativeCard()) }
    }

    @Test
    fun bigIconShrinks() {
        val icon = Image.makeFromEncoded(iconPng(png(1000, 500)))
        assertEquals(256 to 128, icon.width to icon.height)
    }

    private fun png(width: Int = 16, height: Int = 16): ByteArray =
        Surface.makeRasterN32Premul(width, height).makeImageSnapshot().encodeToData()!!.bytes
}
