package com.witerius.kit.engine.narrative

import androidx.compose.ui.geometry.Offset
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Folders and files of the narrative: how they are named, moved and restored. */
class LayoutTest {
    private val root: File = createTempDirectory("kit-layout").toFile()
    private val folder = File(root, "narrative")
    private val store = NarrativeStore(NarrativeFolder(folder))

    @AfterTest
    fun cleanUp() {
        root.deleteRecursively()
    }

    private fun open(store: NarrativeStore = this.store) = NarrativeEditorState.open(store, "ru")
    private fun write(path: String, text: String) = File(folder, path).apply { parentFile.mkdirs() }.writeText(text)
    private fun files(path: String) = File(folder, path).list().orEmpty().toSet()

    @Test
    fun filesFollowTheTitle() {
        val state = open()
        val node = state.board.start
        val cards = "tabs/Сюжет/cards"
        fun rename(title: String) {
            assertTrue(state.saveCard(node, node.card.copy(title = title, description = "Текст")), state.error)
            assertEquals("Текст", open().board.start.card.description)
            assertEquals(title, open().board.start.card.title)
            assertEquals(1, files(cards).size)
            assertFalse(assertNotNull(store.load()).isOutdated, title)
        }
        fun expect(name: String) {
            assertEquals(setOf(name), files(cards))
            assertEquals(setOf("card.json", "${name}_ru.json", "${name}_en.json"), files("$cards/$name"))
            assertEquals(name, assertNotNull(store.load()).graph.tabs.first().cards.single().folder)
        }
        rename("Встреча")
        expect("Встреча_${node.id}")
        rename("встреча")
        expect("встреча_${node.id}")
        rename("Кто там? a/b: \"да\"...")
        expect("Кто там a b да_${node.id}")
        rename("")
        expect(node.id)
        rename("Длинное ".repeat(30).trim())
        rename("a".repeat(39) + "😀😀")
        expect("a".repeat(39) + "_${node.id}")
    }

    @Test
    fun tabIsAFolder() {
        val state = open()
        assertTrue(state.addTab("Строительство", "Старт"))
        val tab = state.board
        for (name in listOf("", "a/b", "a?", "con", "NUL.txt", "точка.", "x".repeat(41), "..")) {
            assertEquals(TabNameCheck.INVALID, state.checkTabName(name, null), name)
        }
        assertEquals(TabNameCheck.TAKEN, state.checkTabName("сюжет", null))
        assertEquals(TabNameCheck.TAKEN, state.checkTabName("Сюжет", tab))
        assertEquals(TabNameCheck.FREE, state.checkTabName("строительство", tab))
        assertTrue(state.renameTab(tab, "строительство"), state.error)
        assertEquals(setOf("Сюжет", "строительство"), files("tabs"))
        assertTrue(state.renameTab(tab, "Развитие"), state.error)
        assertEquals(setOf("Сюжет", "Развитие"), files("tabs"))
        assertEquals(listOf("Сюжет", "Развитие"), open().boards.map { it.name })

        // A folder of something else is never taken over.
        write("tabs/Чужая/note.txt", "x")
        assertEquals(TabNameCheck.TAKEN, state.checkTabName("Чужая", null))
        assertFalse(state.renameTab(tab, "Чужая"))
        assertEquals("Развитие", tab.name)
        assertEquals(listOf("Сюжет", "Развитие"), open().boards.map { it.name })
    }

    /** Deletes every file and every folder in turn. The editor has to open and keep the rest. */
    @Test
    fun anyLossIsRepaired() {
        val state = open()
        val start = state.board.start
        state.addLanguage(NarrativeLanguage("kk", "Қазақ тілі"))
        val second = assertNotNull(state.addCard(Offset(400f, 0f)))
        for ([node, title] in listOf(start to "Первая", second to "Вторая")) {
            state.saveCard(node, node.card.copy(title = title, description = "Текст", outcomes = listOf(NarrativeOutcome("x$title", "Ответ"))))
        }
        state.connect(start, "xПервая", second)
        state.connect(second, "xВторая", start)
        state.addTab("Развитие", "Старт")
        val whole = assertNotNull(store.load())
        assertFalse(whole.isOutdated)
        val all = folder.walk().filter { it != folder }.map { it.relativeTo(folder).invariantSeparatorsPath }.toList()
        assertTrue(all.size > 15)
        for (lost in all) {
            val copy = File(root, "copy").also { it.deleteRecursively() }
            folder.copyRecursively(copy)
            File(copy, lost).deleteRecursively()
            val copyStore = NarrativeStore(NarrativeFolder(copy))
            open(copyStore)
            val project = assertNotNull(copyStore.load(), lost)
            assertFalse(project.isOutdated, "$lost is not repaired")
            assertEquals("kk" in whole.languages.map { it.code }, "kk" in project.languages.map { it.code }, lost)
            if (lost == "tabs") continue
            assertEquals(whole.graph.tabs.map { it.name }.toSet(), project.graph.tabs.map { it.name }.toSet(), lost)
            val tab = project.graph.tabs.first { it.name == "Сюжет" }
            if (lost != "tabs/Сюжет" && lost != "tabs/Сюжет/tab.json") assertEquals(whole.graph.tabs.first().links, tab.links, lost)
            for (id in listOf(start.id, second.id)) {
                if ("tabs/Сюжет".startsWith(lost) || lost == "tabs/Сюжет/cards" || id in lost) continue
                assertEquals(whole.cards[id], project.cards[id], lost)
            }
            if (lost.endsWith("${start.id}/card.json")) {
                val card = project.cards.getValue(start.id)
                assertEquals("Первая", card.title)
                assertEquals("Текст", card.inLanguage("kk").description)
            }
        }
    }

    /** The id used to go before the title, and the folder had only the id. */
    @Test
    fun idMovesAfterTheTitle() {
        val state = open()
        val start = state.board.start
        val second = assertNotNull(state.addCard(Offset(400f, 0f)))
        state.saveCard(start, start.card.copy(title = "Старт", description = "Текст"))
        state.connect(start, null, second)
        state.addLanguage(NarrativeLanguage("kk", "Қазақ тілі"))
        state.deleteLanguage(state.languages.last())
        val before = assertNotNull(store.load())
        val cards = File(folder, "tabs/Сюжет/cards")
        val card = File(cards, "Старт_${start.id}")
        for (code in listOf("ru", "en", "kk")) assertTrue(File(card, "Старт_${start.id}_$code.json").renameTo(File(card, "${start.id}_Старт_$code.json")))
        assertTrue(card.renameTo(File(cards, start.id)))
        val tab = File(folder, "tabs/Сюжет/tab.json")
        tab.writeText(tab.readText().replace(Regex(""",\s*"folder": "[^"]*""""), ""))
        assertFalse("folder" in tab.readText())

        assertEquals(0, open().recreated)
        val after = assertNotNull(store.load())
        assertFalse(after.isOutdated)
        assertEquals(before.cards, after.cards)
        assertEquals(before.graph, after.graph)
        assertEquals(setOf("Старт_${start.id}", second.id), files("tabs/Сюжет/cards"))
        assertEquals(
            setOf("card.json") + listOf("ru", "en", "kk").map { "Старт_${start.id}_$it.json" }, files("tabs/Сюжет/cards/Старт_${start.id}")
        )
    }

    /** A game reads its resources this way. */
    @Test
    fun cardsAreReadWithoutListing() {
        val state = open()
        state.saveCard(state.board.start, state.board.start.card.copy(title = "Встреча", description = "Текст"))
        val files = object : NarrativeFiles by NarrativeFolder(folder) {
            override fun list(path: String): List<String> = emptyList()
        }
        val project = assertNotNull(NarrativeStore(files).load())
        assertFalse(project.isOutdated)
        assertEquals("Текст", project.cards.values.single().inLanguage("ru").description)
    }

    @Test
    fun lostCardIsCreatedAnew() {
        val state = open()
        val start = state.board.start
        val second = assertNotNull(state.addCard(Offset(400f, 0f)))
        state.connect(start, null, second)
        File(folder, "tabs/Сюжет/cards").deleteRecursively()
        val reopened = open()
        assertEquals(2, reopened.recreated)
        assertEquals("Старт", reopened.board.start.card.title)
        assertEquals(1, reopened.board.start.outgoing.size)
        assertEquals(0, open().recreated)
    }

    @Test
    fun textsInOneFileAreSplit() {
        val card = """{"type": "event", "separateStart": false, "startCondition": "", "speakerId": "T", "outcomes": ["x"], "characters": [], "items": [],
            "locations": [], "texts": {"ru": {"title": "Старт", "description": "Начало", "speakerName": "", "speech": "", "outcomes": {"x": "Да"}},
            "kk": {"title": "Kk", "description": "Kk", "speakerName": "", "speech": "", "outcomes": {}}}}"""
        fun tab(id: String, name: String) = """{"id": "$id", "name": "$name", "start": "$id", "cards": [{"id": "$id", "x": 0, "y": 0}], "links": []}"""
        write("graph.json", """{"tabs": [${tab("a", "Сюжет: 1")}, ${tab("b", "сюжет 1")}, ${tab("c", "Proverka")}]}""")
        write("languages.json", """[{"code": "kk", "name": "Қазақ тілі"}, {"code": "ru", "name": "Русский"}]""")
        write("cards/a/card.json", card)
        write("cards/b/card.json", card)
        write("cards/other/card.json", "{}")
        val state = open()
        assertEquals(1, state.recreated)
        assertEquals(listOf("Сюжет 1", "сюжет 1 2", "Proverka"), state.boards.map { it.name })
        val project = assertNotNull(store.load())
        val split = project.cards.getValue("a")
        assertEquals("Kk", split.title)
        assertEquals(NarrativeCardText("Начало", outcomes = mapOf("x" to "Да")), split.texts["ru"])
        assertEquals("Kk", split.inLanguage("kk").description)
        assertEquals("Старт", project.cards.getValue("c").title)
        assertEquals(setOf("other"), files("cards"), "only the moved cards are deleted")
    }
}
