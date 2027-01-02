package com.witerius.kit.sample

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.witerius.kit.engine.controls.PlaySettings
import com.witerius.kit.engine.fog.FogSettings
import com.witerius.kit.engine.hud.HudSettings
import com.witerius.kit.engine.hud.HudWindow
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.narrative.NarrativeCardData
import com.witerius.kit.engine.narrative.NarrativeCatalogData
import com.witerius.kit.engine.narrative.NarrativeEditor
import com.witerius.kit.engine.narrative.NarrativeFolder
import com.witerius.kit.engine.narrative.NarrativeGraph
import com.witerius.kit.engine.narrative.NarrativePlacement
import com.witerius.kit.engine.narrative.NarrativeProject
import com.witerius.kit.engine.narrative.NarrativeStore
import com.witerius.kit.engine.narrative.NarrativeTab
import com.witerius.kit.engine.narrative.resetProgress
import com.witerius.kit.engine.world.meadow.MeadowGround
import com.witerius.kit.engine.world.meadow.MeadowLand
import com.witerius.kit.engine.world.meadow.MeadowWorld
import com.witerius.kit.engine.world.meadow.meadowWorldTools
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.math.floor
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

class StoryExampleTest {
    private val folder = createTempDirectory("kit-example").toFile()
    private val store = NarrativeStore(NarrativeFolder(folder))
    private val land = MeadowLand(MeadowWorld.standard.copy(seed = 20270102))
    private val history = StoryHistory()
    private val play = PlaySettings(fog = FogSettings(isEnabled = false))
    private var scene: ImageComposeScene? = null
    private var time = 0L

    @AfterTest
    fun cleanUp() {
        scene?.close()
        folder.deleteRecursively()
    }

    private fun story() = Story.load(store, land, history)!!

    private fun Story.passed() = steps.map { it.cardId.removePrefix("kolobok-") }

    private val nextToHim = Kolobok.PLACE
    private val farAway = WorldPosition(20f, 20f)

    @Test
    fun exampleIsMadeOnlyOnce() {
        story()
        val made = store.load()!!
        assertFalse(made.isOutdated, "the editor finds nothing to repair")
        assertEquals(6, made.cards.size)
        assertEquals(1, store.loadMapItems().size)

        // The author deletes all of it but the start, which the editor always keeps.
        store.saveAll(NarrativeProject(
            NarrativeGraph(listOf(NarrativeTab("Mine", "one", listOf(NarrativePlacement("one", 0, 0))))), mapOf("one" to NarrativeCardData("One")),
            NarrativeCatalogData(), made.languages
        ))
        store.deleteTab(made.graph.tabs.single().name)
        store.saveMapItems(emptyList())
        val files = folder.walk().filter { it.isFile }.associate { it.path to it.readText() }
        val story = story()
        assertFalse(story.hasKolobok)
        assertEquals(emptyList(), story.mapItems.all)
        assertEquals(files, folder.walk().filter { it.isFile }.associate { it.path to it.readText() })
    }

    @Test
    fun everySeedLeavesDryPlaces() {
        for (seed in 1L..20L) {
            val land = MeadowLand(MeadowWorld.standard.copy(seed = seed))
            val yarn = StoryExample.make(land, "en").mapItems.single().position
            for (place in listOf(yarn, land.dryPlaceNear(Kolobok.PLACE)))
                assertTrue(land.groundAt(floor(place.x).toInt(), floor(place.y).toInt()) != MeadowGround.WATER, "seed $seed")
            assertTrue((yarn - Kit().position).getDistance() > 1f, "seed $seed: KiT does not begin on the yarn")
        }
    }

    @Test
    fun yarnIsBroughtToKolobok() {
        val story = story()
        val kolobok = Kolobok()
        story.meet(kolobok, farAway)
        assertNull(story.runner.current)
        story.meet(kolobok, nextToHim)
        story.runner.choose("yes")
        assertEquals(listOf("kolobok-find"), story.runner.tasks.map { it.id })
        story.meet(kolobok, nextToHim)
        assertTrue(story.talk(kolobok, nextToHim))
        assertEquals("kolobok-hint", story.runner.current?.id)
        story.runner.choose()
        story.meet(kolobok, farAway)
        story.mapItems.takeNear(story.mapItems.all.single().position)
        assertEquals(mapOf(StoryExample.YARN to 1), story.runner.items)
        assertNull(story.runner.current)
        story.meet(kolobok, nextToHim)
        story.runner.choose("care")
        assertEquals(emptyMap(), story.runner.items)
        assertEquals(20, story.runner.relation(Kolobok.ID, "sympathy"))
        story.talk(kolobok, nextToHim)
        assertEquals("kolobok-friend", story.runner.current?.id)
        story.runner.choose()
        assertEquals(listOf("hello", "hint", "find", "bring", "friend"), story.passed())
    }

    @Test
    fun yarnMayBeFoundFirst() {
        val story = story()
        val kolobok = Kolobok()
        story.mapItems.takeNear(story.mapItems.all.single().position)
        story.meet(kolobok, nextToHim)
        story.runner.choose("no")
        story.meet(kolobok, nextToHim)
        assertNull(story.runner.current, "he does not ask by himself again")
        story.talk(kolobok, nextToHim)
        story.runner.choose("yes")
        // KiT is next to him already, so he gets the yarn at once.
        story.meet(kolobok, nextToHim)
        assertEquals("kolobok-bring", story.runner.current?.id)
    }

    @Test
    fun resetBeginsTheStoryAnew() {
        val story = story()
        story.meet(Kolobok(), nextToHim)
        story.runner.choose("yes")
        story.mapItems.takeNear(story.mapItems.all.single().position)
        assertTrue(story().isSameAs(story))
        val before = history.records.toList()
        history.records.clear()
        history.records += resetProgress(store.load()!!, before, "kolobok-hello")
        val again = story()
        assertFalse(again.isSameAs(story))
        assertEquals(1, again.mapItems.left.size)
        again.meet(Kolobok(), nextToHim)
        assertEquals("kolobok-hello", again.runner.current?.id)
    }

    private fun frames(count: Int) = repeat(count) {
        scene!!.render(time).close()
        time += 16_666_667
    }

    /** Clicks the topmost text like this. */
    private fun click(label: String) {
        fun all(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::all)
        val node = scene!!.semanticsOwners.flatMap { all(it.unmergedRootSemanticsNode) }
            .last { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label } }
        val at = node.positionInWindow + Offset(node.size.width / 2f, node.size.height / 2f)
        for (type in listOf(PointerEventType.Move, PointerEventType.Press, PointerEventType.Release)) {
            scene!!.sendPointerEvent(type, at, button = if (type == PointerEventType.Move) null else PointerButton.Primary)
            frames(5)
        }
        frames(30)
    }

    private fun shoot(name: String) {
        val image = scene!!.render(time)
        val shots = System.getenv("SHOTS")
        if (shots != null) File(shots, "$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        image.close()
    }

    /** The whole field: KiT walks by himself, and everything else happens on its own. */
    @Test
    fun storyIsPlayedOnTheField() {
        val story = story()
        val field = MeadowField(Meadow(land, play, story = story), HudSettings()) {}
        val kolobok = assertNotNull(field.world.kolobok)
        scene = ImageComposeScene(1600, 900, Density(1f)) { field.Content({}) }
        fun walk(to: WorldPosition, until: () -> Boolean) {
            field.controls.walkPlayerTo(to)
            repeat(600) { if (!until()) frames(1) }
            assertTrue(until(), "KiT stands at ${field.world.player.position}")
            frames(20)
        }
        repeat(100) {
            if (story.spriteOf(StoryExample.YARN) == null) Thread.sleep(20)
            frames(2)
        }
        shoot("1-start")
        walk(kolobok.position) { story.runner.current != null }
        shoot("2-dialogue")
        story.runner.choose("yes")
        frames(30)
        shoot("3-task")
        walk(story.mapItems.all.single().position) { story.runner.items.isNotEmpty() }
        shoot("4-found")
        field.toggle(HudWindow.INVENTORY)
        frames(20)
        shoot("5-inventory")
        field.toggle(HudWindow.INVENTORY)
        walk(kolobok.position) { story.runner.current != null }
        shoot("6-thanks")
        story.runner.choose("play")
        frames(30)
        shoot("7-end")
        // He is not walked through.
        field.controls.walkPlayerTo(kolobok.position)
        frames(200)
        assertTrue((field.world.player.position - kolobok.position).getDistance() >= CAT_RADIUS * 2 - .01f)
        assertNull(field.controls.playerTarget, "KiT does not push him forever")
    }

    @Test
    fun exampleOpensInTheEditor() {
        story()
        scene = ImageComposeScene(1900, 1100, Density(1f)) {
            NarrativeEditor(folder, {}, arts = storyArts, events = storyEvents, world = meadowWorldTools(demoLanguage), progress = history, items = demoItemTools(meadowWorldTools()))
        }
        repeat(60) {
            frames(2)
            Thread.sleep(15)
        }
        shoot("8-editor")
        val isRussian = demoLanguage.startsWith("ru")
        click(if (isRussian) "Предметы" else "Items")
        click(if (isRussian) "Клубок" else "Ball of yarn")
        shoot("9-item")
    }
}
