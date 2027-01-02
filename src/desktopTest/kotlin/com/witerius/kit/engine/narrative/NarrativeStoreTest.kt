package com.witerius.kit.engine.narrative

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.items.ItemCategory
import com.witerius.kit.engine.items.ItemDetails
import com.witerius.kit.engine.items.ItemProperty
import com.witerius.kit.engine.items.ItemSettings
import com.witerius.kit.engine.items.ItemText
import com.witerius.kit.engine.items.ItemUsers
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
import org.jetbrains.skia.Surface

/** Takes the texts as the language of the board. */
internal fun NarrativeEditorState.saveCard(node: CardNode, card: NarrativeCard) = saveCard(node, node.data.with(language.code, card))

class NarrativeStoreTest {
    private val folder: File = createTempDirectory("kit-narrative").toFile()
    private val store = NarrativeStore(NarrativeFolder(folder))

    @AfterTest
    fun cleanUp() {
        folder.deleteRecursively()
    }

    private fun open() = NarrativeEditorState.open(store, "en")

    @Test
    fun newNarrativeHasOneStartCard() {
        assertNull(store.load())
        val state = open()
        assertEquals(1, state.board.cards.size)
        assertEquals(state.board.startId, assertNotNull(store.load()).graph.tabs.single().start)
    }

    @Test
    fun itemsSurviveReopening() {
        open()
        assertNull(store.loadItems())
        val items = ItemSettings.Standard.with(ItemCategory("potion", mapOf("ru" to ItemText("Зелья")), "consumable")).with(ItemProperty("heal"))
            .with("tea", ItemDetails("potion", true, mapOf("heal" to "5"), setOf("hot"), ItemUsers(setOf("npc_rhino")), ItemUsers(groups = setOf("device"))))
        store.saveItems(items)
        assertEquals(items, store.loadItems())

        store.saveItems(items.with("tea", ItemDetails("nowhere")))
        assertFailsWith<NarrativeFormatException> { store.loadItems() }
        store.saveItems(items.with("the tea", ItemDetails()))
        assertFailsWith<NarrativeFormatException> { store.loadItems() }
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
        val tripod = NarrativeEntryData("TRIPOD", "sprites/tripod.png", texts = mapOf("en" to NarrativeEntryText("Треног", "На костылях")))
        state.saveEntry(NarrativeKind.CHARACTER, tripod)
        state.connect(start, null, node)
        state.connect(node, "b", start)
        state.addTab("Строительство", "Старт")

        val project = assertNotNull(store.load())
        assertEquals(listOf("Story", "Строительство"), project.graph.tabs.map { it.name })
        assertEquals(card, project.cards.getValue(node.id).inLanguage("en"))
        assertEquals(
            listOf(NarrativeLink(start.id, node.id), NarrativeLink(node.id, start.id, "b")), project.graph.tabs.first().links
        )
        assertEquals(tripod, project.catalog.characters.single())
        val cardFolder = File(folder, "tabs/Story/cards/Встреча_${node.id}")
        assertEquals(setOf("card.json", "Встреча_${node.id}_en.json", "Встреча_${node.id}_ru.json"), cardFolder.list()!!.toSet())
        assertTrue("Строительство" in File(folder, "graph.json").readText() && start.id !in File(folder, "graph.json").readText())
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
        assertEquals(listOf("Start_${story.startId}"), File(folder, "tabs/Story/cards").list()!!.toList())
        assertTrue(assertNotNull(store.load()).graph.tabs.single().links.isEmpty())

        state.addTab("Other", "Start")
        state.deleteTab(state.board)
        assertEquals(listOf("Story"), File(folder, "tabs").list()!!.toList())
        assertTrue(state.board === story)
        state.deleteTab(story)
        assertEquals(1, state.boards.size)
    }

    @Test
    fun deletedEntryLeavesCards() {
        File(folder, "key.png").writeBytes(png())
        val state = open()
        val start = state.board.start
        state.saveEntry(NarrativeKind.ITEM, NarrativeEntryData("key", "key.png"))
        state.saveCard(start, start.card.copy(items = listOf("key")))
        assertEquals(1, state.cardsWith(NarrativeKind.ITEM, "key"))
        state.deleteEntry(NarrativeKind.ITEM, state.catalog.items.single())
        val project = assertNotNull(store.load())
        assertTrue(project.cards.getValue(start.id).items.isEmpty())
        assertTrue(project.catalog.items.isEmpty())
        assertTrue(File(folder, "key.png").exists(), "the game may use the sprite elsewhere")
    }

    @Test
    fun damagedDataIsReportedAndLeftAsIs() {
        val state = open()
        val path = "tabs/Story/cards/Start_${state.board.startId}/card.json"
        File(folder, path).writeText("{ \"title\": ")
        assertTrue(path in assertFailsWith<NarrativeFormatException> { store.load() }.message!!)
        assertEquals("{ \"title\": ", File(folder, path).readText())
    }

    @Test
    fun failedWriteIsReported() {
        val files = object : NarrativeFiles by NarrativeFolder(folder) {
            override fun write(path: String, bytes: ByteArray) = throw java.io.IOException("Disk is full")
        }
        open()
        val project = assertNotNull(store.load())
        val state = NarrativeEditorState(NarrativeStore(files), project, "en")
        val start = state.board.start
        assertFalse(state.saveCard(start, start.card.copy(title = "New")))
        assertEquals("Disk is full", state.error)
        assertEquals(project.cards.getValue(start.id), start.data)
    }

    @Test
    fun pathsStayInsideTheFolder() {
        val files = NarrativeFolder(folder)
        assertFailsWith<IllegalArgumentException> { files.write("../outside.json", ByteArray(0)) }
        assertFailsWith<IllegalArgumentException> { files.delete("") }
        assertFailsWith<IllegalArgumentException> { store.saveCard("Story", "../a", NarrativeCardData(), listOf("en")) }
        assertFailsWith<IllegalArgumentException> { store.saveTab(NarrativeTab("../a", "x", emptyList())) }
    }

}

internal fun png(width: Int = 16, height: Int = 16): ByteArray =
    Surface.makeRasterN32Premul(width, height).makeImageSnapshot().encodeToData()!!.bytes
