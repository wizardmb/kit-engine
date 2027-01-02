package com.witerius.kit.engine.items

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Paint
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.narrative.*
import com.witerius.kit.engine.rendering.scenery.itemSprite
import com.witerius.kit.engine.rendering.scenery.mergedByDepth
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MapItemsTest {
    private val history = ArrayList<NarrativeRecord>()

    private val gears = listOf(
        MapItem("gear-1", "gear", 1f, 0f), MapItem("gear-2", "gear", 5f, 0f, isHidden = true), MapItem("gear-3", "gear", 9f, 0f, amount = 2)
    )

    private fun speech(event: String = "", vararg gives: NarrativeItemAmount) =
        NarrativeCardData(eventId = event, itemChanges = gives.toList(), texts = mapOf("en" to NarrativeCardText(speech = "Hi")))

    private fun task(event: String) = NarrativeCardData(type = NarrativeCardType.ACTION, eventId = event, texts = mapOf("en" to NarrativeCardText(task = "Find it")))

    private fun project(cards: Map<String, NarrativeCardData>) = NarrativeProject(
        NarrativeGraph(listOf(NarrativeTab(
            "Story", cards.keys.first(), cards.keys.map { NarrativePlacement(it, 0, 0) }, cards.keys.zipWithNext { from, to -> NarrativeLink(from, to) }
        ))),
        cards, NarrativeCatalogData(), listOf(NarrativeLanguage("en", "English"))
    )

    /** Somebody asks for a gear, and gets it. */
    private val quest = project(
        linkedMapOf("start" to speech("meet"), "find" to task(NarrativeEventId.found("gear")), "thanks" to speech("", NarrativeItemAmount("gear", -1)))
    )

    private fun run(project: NarrativeProject = quest) = NarrativeRunner(project, history.toList()) { history += it }

    private fun cards() = history.filterIsInstance<NarrativeStep>().map { it.cardId }

    @Test
    fun itemIsTakenOnceAndForever() {
        val items = MapItems(gears, run())
        assertEquals(emptyList(), items.takeNear(WorldPosition(3f, 0f)))
        assertEquals(listOf("gear-1"), items.takeNear(WorldPosition(1.5f, 0f)).map { it.id })
        assertEquals(emptyList(), items.takeNear(WorldPosition(1.5f, 0f)))
        assertFalse(items.take(gears[0]))
        assertTrue(items.take(gears[2]))

        val runner = run()
        assertEquals(mapOf("gear" to 3), runner.items)
        assertEquals(2, runner.count(NarrativeEventId.found("gear")))
        assertEquals(listOf("gear-2"), MapItems(gears, runner).left.map { it.id })
        // An earlier save has fewer records, and then the item lies there again.
        assertEquals(3, MapItems(gears, NarrativeRunner(quest)).left.size)
    }

    @Test
    fun hiddenItemIsGivenOnlyByTheGame() {
        val items = MapItems(gears, run())
        val heap = WorldPosition(5f, .5f)
        assertEquals(emptyList(), items.takeNear(heap))
        val hidden = items.near(heap, 2f, isHidden = true)
        assertEquals(listOf("gear-2"), hidden.map { it.id })
        assertTrue(items.take(hidden.single()))
        assertEquals(emptyList(), items.near(heap, 2f, isHidden = true))
    }

    @Test
    fun taskEndsWhenTheItemIsFound() {
        val runner = run()
        runner.emit("meet")
        runner.choose()
        assertEquals(listOf("find"), runner.tasks.map { it.id })
        runner.take(gears[0])
        assertEquals("thanks", runner.current?.id)
        runner.choose()
        assertEquals(emptyMap(), runner.items)
        assertEquals(emptyMap(), run().items)
    }

    /** Otherwise nobody could ever finish the task: the item is not on the map anymore. */
    @Test
    fun itemMayBeFoundBeforeTheTask() {
        run().take(gears[0])
        val runner = run()
        runner.emit("meet")
        runner.choose()
        assertEquals("thanks", runner.current?.id)
        assertEquals(listOf("start", "find"), cards())
        // The game was closed here.
        assertEquals("thanks", run().current?.id)
    }

    @Test
    fun oneItemIsNotEnoughForTwoTasks() {
        val twice = project(linkedMapOf("start" to speech("meet"), "first" to task(NarrativeEventId.found("gear")), "second" to task(NarrativeEventId.found("gear"))))
        val runner = run(twice)
        runner.take(gears[0])
        runner.emit("meet")
        runner.choose()
        assertEquals(listOf("second"), runner.tasks.map { it.id })
        assertEquals(listOf("second"), run(twice).tasks.map { it.id })
        runner.take(gears[1])
        assertEquals(listOf("start", "first", "second"), cards())
    }

    @Test
    fun resetPutsTheItemBack() {
        val runner = run()
        runner.emit("meet")
        runner.choose()
        runner.take(gears[0])
        runner.choose()

        val last = NarrativeRunner(quest, resetProgress(quest, history, "thanks"))
        assertTrue(last.isTaken(gears[0]))
        assertEquals(mapOf("gear" to 1), last.items)

        val whole = NarrativeRunner(quest, resetProgress(quest, history, "start"))
        assertFalse(whole.isTaken(gears[0]))
        assertEquals(emptyMap(), whole.items)
        assertEquals(0, whole.count(NarrativeEventId.found("gear")))
        assertTrue(whole.emit("meet"))
    }

    @Test
    fun itemIsSeenOnEveryLapOfThePlanet() {
        val items = MapItems(gears, run(), side = 64)
        val sprite = itemSprite(picture())
        val place = items.sceneryIn(Viewport(Size(800f, 800f), Offset(64f, -128f), 40f)) { sprite }.map { it.position }
        assertEquals(listOf(WorldPosition(65f, -128f), WorldPosition(73f, -128f)), place)
        assertEquals("gear-1", items.takeNear(WorldPosition(65f, -128f)).single().id)
        assertEquals(emptyList(), items.sceneryIn(Viewport(Size(800f, 800f), Offset(30f, 30f), 40f)) { sprite })
    }

    @Test
    fun picturesGoFromFarToNear() {
        val sprite = itemSprite(picture())
        val items = MapItems(listOf(MapItem("near", "a", 0f, 2f), MapItem("far", "a", 0f, -2f)), run())
        val others = MapItems(listOf(MapItem("middle", "a", 0f, 0f)), run())
        val view = Viewport(Size(800f, 800f), Offset.Zero, 40f)
        val all = items.sceneryIn(view) { sprite }.mergedByDepth(others.sceneryIn(view) { sprite }, view.projection)
        assertEquals(listOf(-2f, 0f, 2f), all.map { it.position.y })
        assertTrue(items.sceneryIn(view) { null }.isEmpty())
    }

    @Test
    fun listIsKeptInAFile() {
        val folder = createTempDirectory("kit-map-items").toFile()
        try {
            val store = NarrativeStore(NarrativeFolder(folder))
            assertEquals(emptyList(), store.loadMapItems())
            store.saveMapItems(gears)
            assertEquals(gears, store.loadMapItems())
            for (wrong in listOf(gears + gears[0], listOf(gears[0].copy(amount = 0)), listOf(gears[0].copy(id = "a:b")))) {
                store.saveMapItems(wrong)
                assertFailsWith<NarrativeFormatException> { store.loadMapItems() }
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun gameTellsPlacesFromCards() {
        run().take(gears[0])
        assertEquals("gear-1", history.filterIsInstance<NarrativeItemChange>().single().mapItemId)
        assertNull(NarrativeItemChange("card", "gear", 1).mapItemId)
    }

    private fun picture() = ImageBitmap(40, 20).also { Canvas(it).drawCircle(Offset(20f, 10f), 8f, Paint().apply { color = Color.Red }) }
}
