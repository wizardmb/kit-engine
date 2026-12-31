@file:OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)

package com.witerius.kit.engine.narrative

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable

/** Finds labels of the editor by their texts and clicks them. */
class EditorLabelsTest {
    private val folder: File = createTempDirectory("kit-labels").toFile()
    private val store = NarrativeStore(NarrativeFolder(folder))
    private val strings = NarrativeStrings.of("ru")
    private var time = 0L
    private var scene: ImageComposeScene? = null

    /** Keeps the composition on the thread of the test. By default it would go on where the files were read. */
    private val tasks = ConcurrentLinkedQueue<Runnable>()
    private val dispatcher = object : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            tasks += block
        }
    }

    @AfterTest
    fun cleanUp() {
        scene?.close()
        folder.deleteRecursively()
    }

    /** Opens the editor with one start card on every tab. */
    private fun open(tabs: Int, card: NarrativeCardData = NarrativeCardData("Card")) {
        val ids = (1..tabs).map { "card$it" }
        store.saveAll(NarrativeProject(
            NarrativeGraph(ids.mapIndexed { i, id -> NarrativeTab("Tab ${i + 1}", id, listOf(NarrativePlacement(id, 0, 0))) }),
            ids.associateWith { card }, NarrativeCatalogData(), listOf(NarrativeLanguage("ru", "Русский"), NarrativeLanguage("en", "English"))
        ))
        scene = ImageComposeScene(1400, 900, Density(1f), coroutineContext = dispatcher) { NarrativeEditor(NarrativeFolder(folder), { null }, {}, "ru") }
        val deadline = System.currentTimeMillis() + 10_000
        while (strings.addCard !in labels() && System.currentTimeMillis() < deadline) Thread.sleep(10)
    }

    private fun frames() = repeat(4) {
        while (true) (tasks.poll() ?: break).run()
        scene!!.render(time * 1_000_000).close()
        time += 16
    }

    private fun labels(): Map<String, SemanticsNode> {
        frames()
        fun all(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::all)
        return scene!!.semanticsOwners.flatMap { all(it.unmergedRootSemanticsNode) }.mapNotNull { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.let { it.joinToString { text -> text.text } to node }
        }.toMap()
    }

    private fun click(at: Offset, button: PointerButton = PointerButton.Primary) {
        val scene = scene!!
        val isPrimary = button == PointerButton.Primary
        scene.sendPointerEvent(PointerEventType.Move, at, timeMillis = time)
        scene.sendPointerEvent(
            PointerEventType.Press, at, timeMillis = time, button = button,
            buttons = PointerButtons(isPrimaryPressed = isPrimary, isSecondaryPressed = !isPrimary)
        )
        frames()
        scene.sendPointerEvent(PointerEventType.Release, at, timeMillis = time, button = button, buttons = PointerButtons())
        time += 500
        frames()
    }

    private fun click(label: String) = click(labels().getValue(label).let { it.positionInWindow + Offset(it.size.width / 2f, it.size.height / 2f) })

    /** The camera shows the start card in the middle. */
    private fun openForm(at: Offset = Offset(700f, 450f)) {
        click(at, PointerButton.Secondary)
        click(strings.edit)
        assertTrue(strings.speech in labels())
    }

    @Test
    fun manyTabsAreInList() {
        open(tabs = 7)
        assertTrue(strings.tabs in labels())
        assertFalse("Tab 7" in labels())
        click(strings.tabs)
        val list = labels()
        assertTrue((1..7).all { "Tab $it" in list })
        click("Tab 7")
        assertTrue("Tab 7" in labels(), "the open tab is next to the button")
        assertFalse("Tab 1" in labels(), "the list has closed")
    }

    @Test
    fun fewTabsAreInRow() {
        open(tabs = MAX_TABS_IN_ROW)
        assertFalse(strings.tabs in labels())
        assertTrue((1..MAX_TABS_IN_ROW).all { "Tab $it" in labels() })
    }

    @Test
    fun everyCardHasNarrationAndActionHasTask() {
        open(tabs = 1)
        openForm()
        for (type in listOf(strings.dialogue, strings.event, strings.action)) {
            click(type)
            assertTrue(strings.narration in labels())
            assertEquals(type == strings.action, strings.taskText in labels())
        }
    }

    @Test
    fun hintTellsWhenEventIdIsNeeded() {
        open(tabs = 1)
        openForm()
        assertTrue(strings.eventIdOfStart in labels())
        click(strings.cancel)
        click(strings.addCard)
        click(Offset(300f, 300f))
        openForm(Offset(300f, 300f))
        assertTrue(strings.eventIdOfOther in labels())
        click(strings.action)
        assertTrue(strings.eventIdOfTask in labels())
        click(strings.separateStart)
        assertTrue(strings.eventIdOfStart in labels())
    }

    @Test
    fun cardHasOneCharacter() {
        val text = NarrativeCardText(speakerName = "Tripod", speech = "Stop!")
        open(tabs = 1, NarrativeCardData("Card", speakerId = "TRIPOD", characters = listOf("TRIPOD"), texts = mapOf("en" to text)))
        openForm()
        assertTrue(strings.character in labels() && "Tripod" in labels())
        assertFalse(strings.characters in labels())
        click(strings.save)
        assertEquals(text, store.load()!!.cards.values.single().texts["en"])
    }

    /** Tasks used to be written in the description. */
    @Test
    fun oldTaskMovesToItsOwnField() {
        val old = NarrativeCardData("Card", NarrativeCardType.ACTION, texts = mapOf("en" to NarrativeCardText("Find the gear")))
        store.saveAll(NarrativeProject(
            NarrativeGraph(listOf(NarrativeTab("Tab", "a", listOf(NarrativePlacement("a", 0, 0), NarrativePlacement("b", 0, 0))))),
            mapOf("a" to old, "b" to old.copy(type = NarrativeCardType.EVENT)), NarrativeCatalogData(), listOf(NarrativeLanguage("en", "English"))
        ))
        for (file in folder.walk().filter { it.name.endsWith("_en.json") }) {
            file.writeText(file.readText().replace(Regex(""",\s*"task": """""), ""))
            assertFalse("task" in file.readText())
        }
        val cards = store.load()!!.cards
        assertEquals(NarrativeCardText(task = "Find the gear"), cards.getValue("a").texts["en"])
        assertEquals(NarrativeCardText("Find the gear"), cards.getValue("b").texts["en"])
        // Once saved, the narration of a task stays where it is.
        val both = cards.getValue("a").copy(texts = mapOf("en" to NarrativeCardText("At night", task = "Find the gear")))
        store.saveCard("Tab", "a", both, listOf("en"))
        assertEquals(both, store.load()!!.cards.getValue("a"))
    }
}
