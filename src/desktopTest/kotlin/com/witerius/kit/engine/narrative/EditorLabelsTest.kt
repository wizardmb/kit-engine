@file:OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)

package com.witerius.kit.engine.narrative

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import com.witerius.kit.engine.entities.Flags
import com.witerius.kit.engine.items.ItemCategory
import com.witerius.kit.engine.items.ItemDetails
import com.witerius.kit.engine.items.ItemGroup
import com.witerius.kit.engine.items.ItemProperty
import com.witerius.kit.engine.items.ItemSettings
import com.witerius.kit.engine.items.ItemText
import com.witerius.kit.engine.items.ItemUsers
import com.witerius.kit.engine.items.MapItem
import com.witerius.kit.engine.movement.MovementType
import com.witerius.kit.engine.entities.Positionable
import com.witerius.kit.engine.controls.ControlModes
import com.witerius.kit.engine.controls.PlaySettings
import com.witerius.kit.engine.fog.FogSettings
import com.witerius.kit.engine.hud.HudAnchor
import com.witerius.kit.engine.hud.HudSettings
import com.witerius.kit.engine.hud.HudSkin
import com.witerius.kit.engine.hud.HudTheme
import com.witerius.kit.engine.hud.JournalPage
import com.witerius.kit.engine.hud.MapSource
import com.witerius.kit.engine.math.Projection
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.world.BiomeGroup
import com.witerius.kit.engine.world.ObstacleRules
import com.witerius.kit.engine.world.PlanetMap
import com.witerius.kit.engine.world.WorldBiome
import com.witerius.kit.engine.world.DifficultyLevel
import com.witerius.kit.engine.world.DifficultySettings
import com.witerius.kit.engine.world.WorldSettings
import com.witerius.kit.engine.world.WorldView
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable

/** Finds labels of the editor by their texts and clicks them. */
class EditorLabelsTest {
    private val folder: File = createTempDirectory("kit-labels").toFile()
    private val store = NarrativeStore(NarrativeFolder(folder))
    private val strings = NarrativeStrings.of("ru")
    private var gameEvents = emptyList<NarrativeGameEvent>()
    private var worldTools: WorldTools? = null
    private var hudTools: HudTools? = null
    private var standardPlay: PlaySettings? = null
    private var standardDifficulty: DifficultySettings? = null
    private var progress: NarrativeProgress? = null
    private var itemTools = ItemTools()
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
    private fun open(tabs: Int, card: NarrativeCardData = NarrativeCardData("Card"), catalog: NarrativeCatalogData = NarrativeCatalogData()) {
        val ids = (1..tabs).map { "card$it" }
        store.saveAll(NarrativeProject(
            NarrativeGraph(ids.mapIndexed { i, id -> NarrativeTab("Tab ${i + 1}", id, listOf(NarrativePlacement(id, 0, 0))) }),
            ids.associateWith { card }, catalog, listOf(NarrativeLanguage("ru", "Русский"), NarrativeLanguage("en", "English"))
        ))
        show()
    }

    private fun show() {
        scene = ImageComposeScene(1400, 1300, Density(1f), coroutineContext = dispatcher) {
            NarrativeEditor(NarrativeFolder(folder), { null }, {}, "ru", events = gameEvents, world = worldTools, progress = progress, hud = hudTools, play = standardPlay, items = itemTools, difficulty = standardDifficulty)
        }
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

    /** Scrolls the page of settings until the label shows up, and clicks it. */
    private fun clickOnPage(label: String) {
        repeat(50) {
            if (labels().getValue(label).positionInWindow.y < 960f) return click(label)
            scene!!.sendPointerEvent(PointerEventType.Scroll, Offset(900f, 900f), Offset(0f, 1f), timeMillis = time)
        }
        error("The page does not scroll to: $label")
    }

    /** Biomes have the same check boxes further down the page. */
    private fun clickAbove(below: String, label: String) {
        val limit = labels().getValue(below).positionInWindow.y
        fun all(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::all)
        val node = scene!!.semanticsOwners.flatMap { all(it.unmergedRootSemanticsNode) }.last { node ->
            node.positionInWindow.y < limit && node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label }
        }
        click(node.positionInWindow + Offset(node.size.width / 2f, node.size.height / 2f))
    }

    /** Fills the field under the label. */
    private fun type(text: String, into: String) {
        val label = labels().getValue(into).positionInWindow
        fun all(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::all)
        val field = scene!!.semanticsOwners.flatMap { all(it.unmergedRootSemanticsNode) }
            .filter { SemanticsActions.SetText in it.config && it.positionInWindow.y > label.y }
            .minBy { (it.positionInWindow - label).getDistance() }
        field.config[SemanticsActions.SetText].action!!(AnnotatedString(text))
        frames()
    }

    /** Fills the field to the right of the label. */
    private fun typeBeside(label: String, text: String) {
        val place = labels().getValue(label).let { it.positionInWindow + Offset(it.size.width.toFloat(), it.size.height / 2f) }
        fun all(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::all)
        val field = scene!!.semanticsOwners.flatMap { all(it.unmergedRootSemanticsNode) }
            .filter { SemanticsActions.SetText in it.config && it.positionInWindow.x >= place.x && place.y in it.positionInWindow.y..it.positionInWindow.y + it.size.height }
            .minBy { it.positionInWindow.x }
        field.config[SemanticsActions.SetText].action!!(AnnotatedString(text))
        frames()
    }

    private fun waitFor(label: String) {
        val deadline = System.currentTimeMillis() + 10_000
        while (label !in labels()) {
            check(System.currentTimeMillis() < deadline) { "No label: $label" }
            Thread.sleep(10)
        }
    }

    /** The author sees what is reset before it happens, and can take it back. */
    @Test
    fun progressIsResetAndReturned() {
        var saved = listOf<NarrativeRecord>(NarrativeEventCount("meet", 2), NarrativeStep("Tab", "card1"), NarrativeStep("Tab", "card2"), NarrativeStep("Tab", "other"))
        val all = saved
        progress = object : NarrativeProgress {
            override suspend fun load() = saved
            override suspend fun save(history: List<NarrativeRecord>) {
                saved = history
            }
        }
        val places = listOf("card1" to 0, "card2" to 360, "card3" to 720, "other" to -360).map { [id, x] -> NarrativePlacement(id, x, 0) }
        val cards = mapOf(
            "card1" to NarrativeCardData("First", eventId = "meet"), "card2" to NarrativeCardData("Second"), "card3" to NarrativeCardData("Third"),
            "other" to NarrativeCardData("Other", separateStart = true, eventId = "talk")
        )
        store.saveAll(NarrativeProject(
            NarrativeGraph(listOf(NarrativeTab("Tab", "card1", places, listOf(NarrativeLink("card1", "card2"), NarrativeLink("card2", "card3"))))),
            cards, NarrativeCatalogData(), listOf(NarrativeLanguage("ru", "Русский"))
        ))
        show()
        fun openReset() {
            click(Offset(700f, 650f), PointerButton.Secondary)
            click(strings.resetCard)
        }
        openReset()
        waitFor(strings.resetCards(2))
        assertTrue(strings.resetWaits in labels())
        click(strings.cancel)
        assertEquals(all, saved)

        openReset()
        waitFor(strings.reset)
        click("Second")
        assertTrue(strings.reset in labels(), "the card is only shown")
        click(strings.reset)
        waitFor(strings.resetDone(2))
        assertEquals(listOf<NarrativeRecord>(NarrativeStep("Tab", "other")), saved)
        click(strings.undo)
        waitFor(strings.resetUndone)
        assertEquals(all, saved)
    }

    /** The plus is to the right of its title. */
    private fun clickPlus(title: String) = click(labels().getValue(title).let { it.positionInWindow + Offset(it.size.width + 20f, it.size.height / 2f) })

    private fun openItems() {
        itemTools = ItemTools(targets = listOf(
            ItemTarget("player", "Носитель воли", setOf(Flags.PLAYER, Flags.CREATURE)),
            ItemTarget("npc-bee", "Пчела", setOf(Flags.NPC, Flags.CREATURE, "flying")),
            ItemTarget("TREE", "Дерево", setOf(Flags.OBJECT))
        ))
        open(tabs = 1)
        click(strings.items)
    }

    @Test
    fun itemIsMadeInVariantOfCategory() {
        val texts = ItemStrings.of("ru")
        openItems()
        click("Расходники")
        // The new category opens at once, so every next one is its variant.
        for ([id, name] in listOf("potion" to "Зелья", "healing" to "Лечебные", "strong" to "Сильные")) {
            click(texts.newVariant)
            type(name, into = strings.parameterName)
            type(id, into = strings.id)
            click(strings.save)
        }
        assertEquals(listOf("consumable", "potion", "healing", "strong"), store.loadItems()!!.pathOf("strong").map { it.id })

        click(texts.newItem)
        type("Чай", into = strings.name)
        type("tea", into = strings.id)
        click(texts.reusable)
        clickPlus(texts.properties)
        // The id of the item has the same label further up.
        type("Вес", into = "${strings.parameterName} (Русский)")
        type("weight", into = strings.id)
        click(strings.add)
        type("5", into = texts.properties)
        clickPlus(texts.allowed)
        click("${texts.group}: Существа")
        click(strings.done)
        clickPlus(texts.denied)
        click("Пчела")
        click(strings.done)
        assertTrue(texts.usedBy("Носитель воли") in labels())
        click(strings.save)

        assertEquals(listOf("tea"), store.load()!!.catalog.items.map { it.id })
        val items = store.loadItems()!!
        assertEquals(listOf(ItemProperty("weight", mapOf("ru" to "Вес"))), items.properties)
        assertEquals(
            ItemDetails("strong", isReusable = true, mapOf("weight" to "5"), allowed = ItemUsers(groups = setOf(Flags.CREATURE)), denied = ItemUsers(setOf("npc-bee"))),
            items.details("tea")
        )
        assertTrue("Чай" in labels())
        click("Детали")
        assertFalse("Чай" in labels())
    }

    @Test
    fun itemIsPutOnTheMap() {
        val texts = ItemStrings.of("ru")
        val other = MapItem("far", "gear", 1f, 2f)
        store.saveMapItems(listOf(other))
        itemTools = ItemTools(hasMap = true)
        open(tabs = 1, catalog = NarrativeCatalogData(items = listOf(NarrativeEntryData("yarn", texts = mapOf("ru" to NarrativeEntryText("Клубок"))))))
        click(strings.items)
        click("Клубок")
        clickPlus(texts.places)
        typeBeside("X", "-8,5")
        typeBeside("Y", "here")
        click(strings.save)
        assertEquals(listOf(other), store.loadMapItems(), "there is no such number")
        typeBeside("Y", "3")
        click(strings.save)
        val [first, yarn] = store.loadMapItems()
        assertEquals(other, first)
        assertEquals(MapItem(yarn.id, "yarn", -8.5f, 3f), yarn)

        click("Клубок")
        assertTrue(NarrativeEventId.found("yarn") in labels())
        click(strings.cancel)
        scene!!.close()
        show()
        openForm()
        click(strings.pickGameEvent)
        click("Клубок: ${texts.found}")
        click(strings.save)
        assertEquals(NarrativeEventId.found("yarn"), store.load()!!.cards.values.single().eventId)
    }

    /** All groups together used to be "nobody" in a game that had not told who is in it. */
    @Test
    fun usersAreUnknownWithoutTheGame() {
        val texts = ItemStrings.of("ru")
        val groups = ItemUsers(groups = setOf(Flags.PLAYER, Flags.NPC, Flags.CREATURE, Flags.DEVICE, Flags.BUILDING, Flags.OBJECT))
        store.saveItems(ItemSettings.Standard.with("tea", ItemDetails(allowed = groups)).with("gear", ItemDetails(allowed = ItemUsers(groups = setOf(Flags.DEVICE)))))
        val catalog = NarrativeCatalogData(
            characters = listOf(NarrativeEntryData("somebody")),
            items = listOf("tea", "gear", "stone").map { NarrativeEntryData(it) }
        )
        open(tabs = 1, catalog = catalog)
        click(strings.items)
        click("stone")
        assertTrue(texts.usedBy(texts.everybody) in labels(), "there are no rules")
        click(strings.cancel)
        click("tea")
        assertTrue(texts.unknownUsers in labels())
        click(strings.cancel)
        click(texts.groups)
        assertTrue(texts.unknownUsers in labels())
        scene!!.close()

        itemTools = ItemTools(targets = listOf(ItemTarget("player", "KiT", setOf(Flags.PLAYER, Flags.CREATURE))))
        show()
        click(strings.items)
        click("tea")
        assertTrue(texts.usedBy("KiT") in labels())
        click(strings.cancel)
        click("gear")
        assertTrue(texts.usedBy(texts.nobody) in labels(), "there are no devices")
    }

    /** The author sees at once who gets into a group with such flags. */
    @Test
    fun groupIsMadeOfFlags() {
        val texts = ItemStrings.of("ru")
        openItems()
        click(texts.groups)
        assertTrue(texts.members("Носитель воли, Пчела") in labels())
        assertTrue(texts.noMembers in labels(), "there are no devices")
        click(texts.newGroup)
        type("Летающие", into = strings.parameterName)
        type("flyers", into = strings.id)
        clickPlus(texts.flags)
        click("flying")
        click(Flags.NPC)
        assertTrue(texts.needsFlags("flying, npc") in labels())
        click(strings.save)
        assertEquals(ItemGroup("flyers", mapOf("ru" to ItemText("Летающие")), setOf("flying", "npc")), store.loadItems()!!.group("flyers"))
    }

    @Test
    fun categoryIsDeletedWithVariants() {
        store.saveItems(ItemSettings.Standard.with(ItemCategory("potion", parent = "consumable")).with(ItemCategory("healing", parent = "potion"))
            .with("tea", ItemDetails("healing")))
        openItems()
        click("potion")
        // The cross is the last one in the line of the title.
        val title = labels().getValue(ItemStrings.of("ru").newVariant)
        click(title.positionInWindow + Offset(title.size.width + 74f, title.size.height / 2f))
        click(strings.delete)
        val items = store.loadItems()!!
        assertEquals(ItemSettings.Standard.categories, items.categories)
        assertEquals("consumable", items.details("tea").category)
    }

    /** The camera shows the start card in the middle. */
    private fun openForm(at: Offset = Offset(700f, 650f)) {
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

    private fun openNamed(vararg names: String) {
        val ids = names.indices.map { "card$it" }
        store.saveAll(NarrativeProject(
            NarrativeGraph(ids.mapIndexed { i, id -> NarrativeTab(names[i], id, listOf(NarrativePlacement(id, 0, 0))) }),
            ids.associateWith { NarrativeCardData("Card") }, NarrativeCatalogData(), listOf(NarrativeLanguage("ru", "Русский"))
        ))
        show()
    }

    @Test
    fun tabsInListAreSortedAndFound() {
        val names = listOf("Яма", "ёлка", "Дом", "Жук", "арка", "Мост", "Едок")
        openNamed(*names.toTypedArray())
        assertFalse(strings.searchTabs in labels(), "the field is only in the open list")
        click(strings.tabs)
        val list = labels()
        assertTrue(strings.searchTabs in list)
        assertEquals(listOf("арка", "Дом", "Едок", "ёлка", "Жук", "Мост", "Яма"), names.sortedBy { list.getValue(it).positionInWindow.y })

        type("ЕЛ", into = strings.tabs)
        // The open tab is always next to the button.
        assertEquals(listOf("ёлка"), (names - "Яма").filter { it in labels() })
        type("нет такой", into = strings.tabs)
        assertTrue(strings.nothingFound in labels())
        type("мос", into = strings.tabs)
        click("Мост")
        assertTrue("Мост" in labels())
        assertFalse("Дом" in labels(), "the list has closed")
        click(strings.tabs)
        assertTrue(names.all { it in labels() }, "the next search starts from scratch")
    }

    @Test
    fun tabsInRowAreSorted() {
        val names = listOf("Сюжет", "развитие", "Быт")
        openNamed(*names.toTypedArray())
        val row = labels()
        assertEquals(listOf("Быт", "развитие", "Сюжет"), names.sortedBy { row.getValue(it).positionInWindow.x })
        assertEquals(names, store.load()!!.graph.tabs.map { it.name }, "the files keep their order")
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

    /** Relations are set up in the panel and used in cards. */
    @Test
    fun relationsAreSetUp() {
        val card = NarrativeCardData(
            "Card", speakerId = "BOT", outcomes = listOf("no"), texts = mapOf("en" to NarrativeCardText(outcomes = mapOf("no" to "No"))),
            effects = mapOf("no" to listOf(NarrativeEffect("respect", -10), NarrativeEffect("fear", 5))),
            requirements = listOf(NarrativeRequirement("trust", min = 30))
        )
        open(tabs = 1, card)
        assertEquals(card, store.load()!!.cards.values.single())
        openForm()
        assertTrue(listOf(strings.requirements, strings.effect, "Доверие", "Уважение", "Страх").all { it in labels() })
        click(strings.cancel)

        click(strings.settings)
        assertTrue(strings.relations in labels())
        click(strings.useRelations)
        click(strings.save)
        assertFalse(store.load()!!.relations.isEnabled)
        assertEquals(card, store.load()!!.cards.values.single(), "everything stays in the files")
        openForm()
        assertFalse(strings.requirements in labels() || strings.effect in labels())
        click(strings.save)
        assertEquals(card, store.load()!!.cards.values.single())
    }

    private object EmptyMap : MapSource {
        override val player = object : Positionable {
            override val position = WorldPosition(0f, 0f)
        }
        override val projection = Projection.TOP_DOWN
        override fun DrawScope.drawGround(viewport: Viewport) = Unit
        override fun forEachCharacterIn(viewport: Viewport, visit: (WorldPosition, Boolean) -> Unit) = visit(WorldPosition(3f, 3f), false)
    }

    @Test
    fun minimapIsSetUp() {
        open(tabs = 1)
        click(strings.settings)
        assertFalse(strings.minimap in labels(), "the game does not let the author set up its interface")
        scene!!.close()

        hudTools = HudTools(HudSettings(), listOf(HudSkin(HudSkin.PLAIN, "Plain", HudTheme()), HudSkin("other", "Other", HudTheme())), EmptyMap)
        open(tabs = 1)
        click(strings.settings)
        click(strings.minimap)
        assertEquals(null, store.loadHud(), "nothing is written until Save")
        click("Other")
        described(HudAnchor.TOP_RIGHT.name).config[SemanticsActions.OnClick].action!!()
        described(strings.sizeOfMap).config[SemanticsActions.SetProgress].action!!(104f)
        frames()
        // The rest of the page is below the edge of the window.
        scene!!.sendPointerEvent(PointerEventType.Scroll, Offset(900f, 900f), Offset(0f, 50f), timeMillis = time)
        // The zoom at first stays the same when a farther one goes away.
        clickAbove(strings.firstZoom, "96")
        described("#FF4B4B").config[SemanticsActions.OnClick].action!!()
        frames()
        click(strings.save)
        val minimap = store.loadHud()!!.minimap
        assertEquals("#FF4B4B", store.loadHud()!!.uniqueColor)
        assertEquals("other", minimap.skin)
        assertEquals(HudAnchor.TOP_RIGHT, minimap.place.anchor)
        assertEquals(200, minimap.size)
        assertEquals(listOf(48, 24), minimap.zooms)
        assertEquals(0, minimap.startZoom)

        File(folder, "hud.json").writeText("{\"minimap\": {\"size\": 5}}")
        assertFailsWith<NarrativeFormatException> { store.loadHud() }
    }

    @Test
    fun inventoryAndJournalAreSetUp() {
        val texts = HudPageStrings.of("ru")
        hudTools = HudTools(HudSettings(), listOf(HudSkin(HudSkin.PLAIN, "Plain", HudTheme()), HudSkin("other", "Other", HudTheme())), EmptyMap)
        open(tabs = 1)
        click(strings.settings)
        click(texts.inventory)
        click("Other")
        fun toTheEnd() = repeat(3) {
            scene!!.sendPointerEvent(PointerEventType.Scroll, Offset(900f, 900f), Offset(0f, 50f), timeMillis = time)
            frames()
        }
        toTheEnd()
        described(texts.columns).config[SemanticsActions.SetProgress].action!!(2f)
        frames()
        click(texts.allItems)
        click(texts.journal)
        toTheEnd()
        // The preview above has the same word, but the page is scrolled and the check box is the lower one.
        clickAbove(strings.save, texts.done)
        click(strings.save)
        val hud = store.loadHud()!!
        assertEquals("other", hud.inventory.skin)
        assertEquals(5, hud.inventory.columns)
        assertFalse(hud.inventory.hasAll)
        assertEquals(listOf(JournalPage.TASKS, JournalPage.EVENTS), hud.journal.pages)
        assertEquals(HudSettings().tasks, hud.tasks)
    }

    /** With a single skin there is nothing to press, so the page tells where others come from. */
    @Test
    fun singleSkinIsExplained() {
        val texts = HudPageStrings.of("ru")
        hudTools = HudTools(HudSettings(), listOf(HudSkin(HudSkin.PLAIN, "Plain", HudTheme())), EmptyMap)
        open(tabs = 1)
        click(strings.settings)
        for (page in listOf(strings.minimap, texts.inventory, texts.journal)) {
            click(page)
            assertTrue(texts.oneSkin in labels(), page)
        }
    }

    @Test
    fun modesAndFogAreSetUp() {
        open(tabs = 1)
        click(strings.settings)
        assertFalse(strings.play in labels(), "the game does not let the author choose")
        scene!!.close()

        standardPlay = PlaySettings()
        open(tabs = 1)
        click(strings.settings)
        click(strings.play)
        assertTrue(strings.modesBothHint in labels())
        click(strings.modesCharacter)
        assertTrue(strings.modesCharacterHint in labels())
        for (wrong in listOf("", "2", "101", "-20", "abc")) {
            type(wrong, into = strings.sight)
            assertTrue(strings.wrongSight in labels(), wrong)
            click(strings.save)
            assertTrue(strings.sight in labels(), "$wrong is not saved")
        }
        type("35 tiles", into = strings.sight)
        assertTrue("35" in typed())
        assertFalse(strings.wrongSight in labels())
        click(strings.buildingsLiftFog)
        click(strings.fogOfWar)
        assertFalse(strings.alliesLiftFog in labels(), "there is nothing to lift")
        assertEquals(null, store.loadPlay(), "nothing is written until Save")
        click(strings.save)
        assertEquals(PlaySettings(ControlModes.CHARACTER, FogSettings(isEnabled = false, sight = 35, buildings = false)), store.loadPlay())

        File(folder, "play.json").writeText("{\"fog\": {\"sight\": 500}}")
        assertFailsWith<NarrativeFormatException> { store.loadPlay() }
    }

    private val twoBiomes = WorldSettings(
        biomes = listOf(
            WorldBiome("field", mapOf("ru" to "Поле"), mapOf("GRASS" to 80, "SAND" to 20), mapOf("TREE" to 60, "STONE" to 40)),
            WorldBiome("desert", mapOf("ru" to "Пустыня"), mapOf("SAND" to 100))
        ),
        map = PlanetMap.of(3) { x, _ -> if (x == 0) "desert" else "field" }
    )

    private fun openWorldPage(decor: List<WorldPart> = emptyList()) {
        worldTools = WorldTools(twoBiomes, decor + listOf(
            WorldPart("GRASS", BiomeGroup.GROUND, "Трава") { ImageBitmap(8, 8) }, WorldPart("SAND", BiomeGroup.GROUND, "Песок") { ImageBitmap(8, 8) },
            WorldPart("TREE", BiomeGroup.NATURE, "Дерево") { ImageBitmap(8, 8) }, WorldPart("STONE", BiomeGroup.NATURE, "Камень") { ImageBitmap(8, 8) }
        )) { _, _, _, size, _ -> ImageBitmap(size.width, size.height) }
        open(tabs = 1)
        click(strings.settings)
        click(strings.world)
    }

    private fun described(label: String): SemanticsNode {
        frames()
        fun all(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::all)
        return scene!!.semanticsOwners.flatMap { all(it.unmergedRootSemanticsNode) }
            .first { label in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
    }

    @Test
    fun worldIsSetUp() {
        open(tabs = 1)
        click(strings.settings)
        assertFalse(strings.world in labels(), "the game does not let the author set up its world")
        scene!!.close()

        openWorldPage()
        assertEquals(null, store.loadWorld(), "nothing is written until Save")
        click(strings.viewTopDown)
        described("Дерево").config[SemanticsActions.SetProgress].action!!(25f)
        click(strings.save)
        val saved = store.loadWorld()!!
        assertEquals(WorldView.TOP_DOWN, saved.view)
        assertEquals(mapOf("TREE" to 25, "STONE" to 75), saved.biome("field")!!.nature)

        click(strings.settings)
        click(strings.world)
        clickOnPage(strings.resetBiome)
        click(strings.save)
        assertEquals(twoBiomes.biomes, store.loadWorld()!!.biomes)
    }

    @Test
    fun levelsOfDifficultyAreSetUp() {
        val own = DifficultyStrings.of("ru")
        openWorldPage()
        assertFalse(own.title in labels(), "the game does not let the author set them up")
        scene!!.close()

        val standard = DifficultySettings()
        standardDifficulty = standard
        openWorldPage()
        assertFalse(own.fewest in labels())
        fun field(id: String) = "${strings.parameterName} (Русский), id: $id"
        type("Кошмар", into = field("hard"))
        click(own.add)
        type("insane", into = strings.id)
        click(strings.add)
        assertTrue(field("insane") in labels())
        /** The button that deletes the last level is to the right of its check box. */
        fun deleteLast() = click(labels().getValue(own.isDefault).let { it.positionInWindow + Offset(it.size.width + 8f + 28f + 8f + 14f, it.size.height / 2f) })
        // The last of the check boxes is that of the new level.
        click(own.isDefault)
        assertEquals(null, store.loadDifficulty(), "nothing is written until Save")
        click(strings.save)
        val hard = standard.levels[2].let { it.copy(names = it.names + ("ru" to "Кошмар")) }
        assertEquals(DifficultySettings(true, standard.levels.take(2) + hard + DifficultyLevel("insane"), "insane"), store.loadDifficulty())

        click(strings.settings)
        click(strings.world)
        deleteLast()
        deleteLast()
        assertTrue(own.fewest in labels())
        deleteLast()
        click(strings.save)
        assertEquals(DifficultySettings(true, standard.levels.take(2), "normal"), store.loadDifficulty())

        click(strings.settings)
        click(strings.world)
        click(own.isEnabled)
        assertTrue(own.off in labels())
        assertFalse(own.isDefault in labels())
        click(strings.save)
        assertEquals(DifficultySettings(false, standard.levels.take(2), "normal"), store.loadDifficulty())

        File(folder, "difficulty.json").writeText("{\"levels\": [{\"id\": \"normal\"}]}")
        assertFailsWith<NarrativeFormatException> { store.loadDifficulty() }
    }

    private fun typed(): List<String> {
        frames()
        fun all(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::all)
        return scene!!.semanticsOwners.flatMap { all(it.unmergedRootSemanticsNode) }
            .mapNotNull { it.config.getOrNull(SemanticsProperties.EditableText)?.text }
    }

    @Test
    fun seedIsReplaced() {
        openWorldPage()
        assertEquals(null, store.loadSeed())
        click(strings.newSeed)
        assertEquals(null, store.loadSeed(), "nothing is written until Save")
        click(strings.save)
        val first = store.loadSeed()!!
        assertEquals(null, store.loadWorld(), "the map of areas stays as it is")

        click(strings.settings)
        click(strings.world)
        assertTrue(first.toString() in typed(), "the author sees the seed")
        click(strings.shuffleAreas)
        click(strings.newSeed)
        click(strings.save)
        assertTrue(store.loadSeed()!! > first)
        assertEquals("field", store.loadWorld()!!.map.areas[1][1])
    }

    @Test
    fun obstaclesAreSetUp() {
        openWorldPage()
        assertFalse(strings.canBePushed in labels(), "the list is folded")
        click(strings.showObstacles)
        // The stone is the last in the list, so its check boxes are found.
        clickAbove(strings.biomes, strings.canWalk)
        click(strings.canBePushed)
        click(strings.save)
        val saved = store.loadWorld()!!
        assertEquals(mapOf("STONE" to ObstacleRules(ObstacleRules.WAYS - MovementType.WALK, isMovable = true)), saved.obstacles)
        assertEquals(twoBiomes.biomes, saved.biomes)
    }

    @Test
    fun emptyGroupIsFilled() {
        openWorldPage()
        assertFalse(strings.decorParts in labels(), "the game has no decorations")
        scene!!.close()

        openWorldPage(listOf("COLUMN" to "Колонна", "GEAR" to "Шестерня").map { [id, name] -> WorldPart(id, BiomeGroup.DECOR, name) { ImageBitmap(8, 8) } })
        store.saveWorld(twoBiomes.with(twoBiomes.biomes.first().copy(decorDensity = 0)))
        scene!!.close()
        show()
        click(strings.settings)
        click(strings.world)
        assertTrue(strings.noParts in labels())
        // Decorations are the last on the page.
        scene!!.sendPointerEvent(PointerEventType.Scroll, Offset(900f, 900f), Offset(0f, 100f), timeMillis = time)
        click("Колонна")
        assertFalse(strings.noParts in labels())
        assertFalse("Шестерня" in labels(), "the list is folded after the first choice")
        click(strings.save)
        store.loadWorld()!!.biome("field")!!.let {
            assertEquals(mapOf("COLUMN" to 100), it.decor)
            assertTrue(it.decorDensity > 0, "what was added can be seen")
        }

        click(strings.settings)
        click(strings.world)
        described("${strings.decorParts}: ${strings.density}").config[SemanticsActions.SetProgress].action!!(20f)
        click(strings.save)
        assertEquals(20, store.loadWorld()!!.biome("field")!!.decorDensity)
    }

    @Test
    fun biomeIsClosed() {
        openWorldPage()
        clickOnPage(strings.canWalk)
        clickOnPage(strings.canFly)
        click(strings.save)
        val [changed, same] = store.loadWorld()!!.biomes.partition { !it.isOpen }
        assertEquals(ObstacleRules.WAYS - MovementType.WALK - MovementType.FLY, changed.single().passableFor)
        assertEquals(twoBiomes.biomes.size - 1, same.size)
    }

    @Test
    fun deletedBiomeIsReplacedOnTheMap() {
        openWorldPage()
        click("Пустыня")
        clickOnPage(strings.deleteBiome)
        assertTrue(strings.replaceBiome("Пустыня", 3) in labels())
        // The chip of the page has the same text, and the one of the dialog comes later.
        click("Поле")
        click(strings.save)
        val saved = store.loadWorld()!!
        assertEquals(listOf("field"), saved.biomes.map { it.id })
        assertEquals(9, saved.map.count("field"))

        click(strings.settings)
        click(strings.world)
        assertFalse(strings.deleteBiome in labels(), "the last biome stays")
        click(strings.standardBiomes)
        click(strings.save)
        assertEquals(setOf("field", "desert"), store.loadWorld()!!.biomes.map { it.id }.toSet())
    }

    @Test
    fun planetIsPainted() {
        openWorldPage()
        click(strings.openPlanet)
        assertTrue(strings.planet in labels())
        click("5×5")
        click("Пустыня (5)".takeIf { it in labels() } ?: labels().keys.first { it.startsWith("Пустыня") })
        val map = described(strings.planet)
        click(map.positionInWindow + Offset(map.size.width * .9f, map.size.height * .9f))
        click("3×3")
        click("5×5")
        click(strings.save)
        val saved = store.loadWorld()!!.map
        assertEquals(5, saved.size)
        assertEquals("desert", saved.areas[4][4], "what was cut off comes back")
        assertEquals("field", saved.areas[2][2])
    }

    @Test
    fun brokenWorldIsNotOverwritten() {
        store.saveWorld(twoBiomes.copy(map = PlanetMap.of(3) { _, _ -> "sea" }))
        assertFailsWith<NarrativeFormatException> { store.loadWorld() }
    }

    /** One click on the check box makes both cards, and what was on the start goes to the first of them. */
    @Test
    fun meetingsGetCards() {
        val card = NarrativeCardData(
            "Встреча", startCondition = "Подошёл", eventId = "event:player:meet:BOT", speakerId = "BOT", outcomes = listOf("yes"),
            effects = mapOf("yes" to listOf(NarrativeEffect("trust", 10))),
            texts = mapOf("ru" to NarrativeCardText(speakerName = "Бот", speech = "Привет", outcomes = mapOf("yes" to "И тебе")))
        )
        val cards = mapOf("start" to card, "next" to NarrativeCardData("Дальше"), "other" to NarrativeCardData("Ещё"))
        store.saveAll(NarrativeProject(
            NarrativeGraph(listOf(NarrativeTab(
                "Tab 1", "start", listOf(NarrativePlacement("start", 0, 0), NarrativePlacement("next", 340, 0), NarrativePlacement("other", 340, 200)),
                listOf(NarrativeLink("start", "next", "yes"), NarrativeLink("start", "other"))
            ))), cards, NarrativeCatalogData(), listOf(NarrativeLanguage("ru", "Русский"))
        ))
        show()
        openForm()
        click(strings.meetings)
        assertTrue(listOf(strings.meetingsBegin, strings.firstMeeting, strings.repeatMeeting).all { it in labels() })
        assertFalse(strings.speech in labels() || strings.outcomes in labels())
        click(strings.save)

        val saved = store.load()!!
        assertFalse(saved.isOutdated)
        val tab = saved.graph.tabs.single()
        val first = saved.cards.entries.single { it.value.title == strings.firstMeeting }
        val again = saved.cards.entries.single { it.value.title == strings.repeatMeeting }
        val name = mapOf("ru" to NarrativeCardText(speakerName = "Бот"))
        assertEquals(NarrativeCardData("Встреча", startCondition = "Подошёл", eventId = card.eventId, speakerId = "BOT", texts = name, meetings = listOf(1)), saved.cards["start"])
        assertEquals(card.copy(title = strings.firstMeeting, startCondition = "", eventId = ""), first.value)
        assertEquals(NarrativeCardData(strings.repeatMeeting, speakerId = "BOT", texts = name), again.value)
        assertEquals(
            setOf(
                NarrativeLink("start", first.key, "meeting-1"), NarrativeLink("start", again.key, "meeting-repeat"),
                NarrativeLink(first.key, "next", "yes"), NarrativeLink(first.key, "other")
            ), tab.links.toSet()
        )
        val state = NarrativeEditorState.open(store, "ru")
        val bounds = state.board.cards.map { it.bounds }
        assertTrue(bounds.indices.all { i -> bounds.indices.all { it == i || !bounds[it].overlaps(bounds[i]) } }, "no card covers another one")

        val place = state.board.start.position
        assertEquals(place + Offset(340f, 0f), state.board[first.key]!!.position, "the first meeting is next to the start")

        // A number of its own.
        assertTrue(state.saveCard(state.board.start, state.board.start.data.copy(meetings = listOf(1, 5))) { "Пятая" })
        val fifth = store.load()!!
        assertEquals(6, fifth.cards.size)
        assertEquals(5, fifth.graph.tabs.single().links.size)
        // And back to an ordinary start.
        assertTrue(state.saveCard(state.board.start, state.board.start.data.copy(meetings = emptyList())))
        val plain = store.load()!!
        assertFalse(plain.isOutdated)
        assertEquals(listOf(NarrativeLink("start", first.key)), plain.graph.tabs.single().links.filter { it.from == "start" })
        assertEquals(6, plain.cards.size, "no card is deleted")
    }

    @Test
    fun meetingNumberIsAdded() {
        open(tabs = 1, NarrativeCardData("Встреча", eventId = "event:player:meet:BOT"))
        openForm()
        click(strings.meetings)
        type("5", into = strings.meetingNumber)
        click(strings.add)
        assertTrue(strings.numberedMeeting(5) in labels())
        click(strings.save)
        val saved = store.load()!!
        assertEquals(listOf(1L, 5L), saved.cards.getValue("card1").meetings)
        assertEquals(setOf("Встреча", strings.firstMeeting, strings.repeatMeeting, strings.numberedMeeting(5)), saved.cards.values.map { it.title }.toSet())
    }

    /** The check box belongs to linked cards, and those that wait for an event cannot be a fallback. */
    @Test
    fun fallbackIsSetInForm() {
        val hard = NarrativeCardData("Доверяет", speakerId = "BOT", requirements = listOf(NarrativeRequirement("trust", min = 30)))
        val cards = mapOf(
            "ask" to NarrativeCardData(
                "Просьба", outcomes = listOf("yes", "no"), effects = mapOf("yes" to listOf(NarrativeEffect("trust", 10))),
                texts = mapOf("ru" to NarrativeCardText(outcomes = mapOf("yes" to "Помогу", "no" to "Нет")))
            ),
            "hard" to hard, "plan" to NarrativeCardData("Не доверяет"), "wait" to NarrativeCardData("Потом", eventId = "event:player:meet:BOT")
        )
        val places = listOf(0 to 0, 400 to -120, 400 to 60, 400 to 200)
        store.saveAll(NarrativeProject(
            NarrativeGraph(listOf(NarrativeTab(
                "Tab 1", "ask", cards.keys.zip(places) { id, [x, y] -> NarrativePlacement(id, x, y) },
                listOf(NarrativeLink("ask", "hard", "yes"), NarrativeLink("ask", "hard", "no"), NarrativeLink("ask", "plan", "no"))
            ))), cards, NarrativeCatalogData(), listOf(NarrativeLanguage("ru", "Русский"))
        ))
        show()
        val state = NarrativeEditorState.open(store, "ru")
        assertEquals(setOf<String?>("yes"), state.board.start.layout.stops)
        val center = state.board.start.bounds.center
        fun at(id: String) = state.board[id]!!.position + Offset(60f, 18f) - center + Offset(700f, 650f)
        openForm()
        assertFalse(strings.fallback in labels(), "nothing leads to the main start")
        click(strings.cancel)
        openForm(at("wait"))
        assertFalse(strings.fallback in labels())
        click(strings.cancel)
        openForm(at("plan"))
        click(strings.fallback)
        click(strings.save)
        assertEquals(cards.mapValues { [id, card] -> card.copy(isFallback = id == "plan") }, store.load()!!.cards)
        openForm(at("plan"))
        assertTrue(strings.fallbackHint in labels())
    }

    @Test
    fun itemsAreGivenByCardAndAnswer() {
        val catalog = NarrativeCatalogData(items = listOf("key" to "Ключ", "tea" to "Чай").map { [id, name] -> NarrativeEntryData(id, texts = mapOf("ru" to NarrativeEntryText(name))) })
        open(tabs = 1, NarrativeCardData("Card", outcomes = listOf("yes")), catalog)
        openForm()
        fun pick(name: String) {
            click(name)
            click(strings.close)
        }
        scene!!.sendPointerEvent(PointerEventType.Scroll, Offset(1100f, 900f), Offset(0f, 50f), timeMillis = time)
        frames()
        clickAbove(strings.itemChanges, strings.itemChange)
        pick("Ключ")
        click(strings.itemChange)
        pick("Чай")
        click(strings.save)
        val card = store.load()!!.cards.values.single()
        assertEquals(mapOf("yes" to listOf(NarrativeItemAmount("key"))), card.outcomeItems)
        assertEquals(listOf(NarrativeItemAmount("tea")), card.itemChanges)
        assertTrue("Ключ +1" in labels() || labels().isNotEmpty())
    }

    /** The check box belongs to cards that wait for an event. */
    @Test
    fun repeatableIsSetInForm() {
        open(tabs = 1)
        openForm()
        assertFalse(strings.repeatable in labels())
        click(strings.cancel)
        scene!!.close()

        val card = NarrativeCardData("Card", eventId = "event:player:talk:BOT")
        open(tabs = 1, card)
        openForm()
        click(strings.repeatable)
        click(strings.save)
        assertEquals(card.copy(isRepeatable = true), store.load()!!.cards.values.single())
    }

    /** Names of the parameters are edited in the language picked on the left. */
    @Test
    fun relationsHaveNamesInEveryLanguage() {
        open(tabs = 1)
        fun label(language: String) = "${strings.parameterName} ($language), id: trust"
        click(strings.settings)
        assertTrue(label("Русский") in labels())
        // The first list is the one of the board, under the panel. The last is in the panel.
        click("English")
        val name = labels().getValue(label("English"))
        click(name.positionInWindow + Offset(200f, 35f))
        scene!!.sendKeyEvent(KeyEvent(Key.MoveEnd, KeyEventType.KeyDown))
        scene!!.sendKeyEvent(KeyEvent(Key.Backspace, KeyEventType.KeyDown))
        click("Русский")
        assertTrue(label("Русский") in labels())
        click(strings.save)
        val trust = store.load()!!.relations.parameters.single { it.id == "trust" }
        assertEquals(mapOf("en" to "Trus", "ru" to "Доверие"), trust.names)
    }

    @Test
    fun deletedRelationLeavesCards() {
        val card = NarrativeCardData(
            "Card", outcomes = listOf("no"), effects = mapOf("no" to listOf(NarrativeEffect("respect", -10))),
            requirements = listOf(NarrativeRequirement("respect", max = 10), NarrativeRequirement("trust", min = 30))
        )
        open(tabs = 1, card)
        val state = NarrativeEditorState.open(store, "ru")
        assertEquals(1, state.cardsWithRelation("respect"))
        assertTrue(state.saveRelations(state.relations.copy(parameters = state.relations.parameters.filter { it.id != "respect" })))
        val saved = store.load()!!
        assertEquals(listOf("sympathy", "trust", "fear"), saved.relations.parameters.map { it.id })
        assertEquals(card.copy(effects = emptyMap(), requirements = card.requirements.drop(1)), saved.cards.values.single())
    }

    @Test
    fun hintCanBeCollapsed() {
        open(tabs = 1)
        val hint = labels().getValue(strings.hintIdle)
        val button = hint.positionInWindow + Offset(hint.size.width + 28f, hint.size.height / 2f)
        click(button)
        assertFalse(strings.hintIdle in labels())
        click(labels().getValue(strings.copyCards).let { it.positionInWindow + Offset(it.size.width + 42f, it.size.height / 2f) })
        assertTrue(strings.hintIdle in labels())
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

    @Test
    fun eventIsPickedFromGame() {
        gameEvents = listOf("bee", "tripod").map { NarrativeGameEvent("event:player:meet:$it", it, "Герой подошёл", "Пчела") }
        val tripod = NarrativeEntryData("tripod", texts = mapOf("ru" to NarrativeEntryText("Треног")))
        open(tabs = 1, NarrativeCardData("Card", speakerId = "tripod"), NarrativeCatalogData(characters = listOf(tripod)))
        openForm()
        click(strings.pickGameEvent)
        // The bee is not in the catalog, and the character of the card goes first.
        val [own, other] = listOf("Треног: Герой подошёл", "Пчела: Герой подошёл").map { labels().getValue(it).positionInWindow.y }
        assertTrue(own < other)
        click("Треног: Герой подошёл")
        click(strings.save)
        assertEquals("event:player:meet:tripod", store.load()!!.cards.values.single().eventId)
    }

    @Test
    fun characterIsMarkedAsUnique() {
        val tripod = NarrativeEntryData("TRIPOD", texts = mapOf("ru" to NarrativeEntryText("Треног")))
        open(tabs = 1, NarrativeCardData("Card", speakerId = "TRIPOD"), NarrativeCatalogData(characters = listOf(tripod)))
        openForm()
        click("Треног")
        assertFalse(strings.unique in labels())
        click(strings.create)
        type("gatherer", into = strings.id)
        click(strings.unique)
        click(strings.save)
        assertTrue(strings.unique in labels(), "the list shows the mark")
        val characters = store.load()!!.catalog.characters
        assertEquals(listOf("TRIPOD" to false, "gatherer" to true), characters.map { it.id to it.isUnique })
        assertTrue(store.load()!!.catalog.inLanguage("ru").characters.last().isUnique)
        // Catalogs without unique characters stay as they were.
        assertEquals(1, File(folder, "catalog.json").readText().split("isUnique").size - 1)
    }

    @Test
    fun chainIsCopiedToAnotherTab() {
        fun texts(description: String) = mapOf("ru" to NarrativeCardText(description), "en" to NarrativeCardText("$description in English"))
        val start = NarrativeCardData("Meeting", NarrativeCardType.EVENT, startCondition = "They meet", eventId = "event:player:meet:npc", texts = texts("a"))
        val question = NarrativeCardData("Question", eventId = "action:player:find:item", outcomes = listOf("yes", "no"), texts = texts("b"))
        val places = listOf(NarrativePlacement("start", 0, 0), NarrativePlacement("question", 400, 0), NarrativePlacement("far", 400, 2000))
        val inside = NarrativeLink("start", "question")
        store.saveAll(NarrativeProject(
            NarrativeGraph(listOf(
                NarrativeTab("Tab 1", "start", places, listOf(inside, NarrativeLink("question", "far", "yes"))),
                NarrativeTab("Tab 2", "other", listOf(NarrativePlacement("other", 0, 0)))
            )),
            mapOf("start" to start, "question" to question, "far" to NarrativeCardData("Far"), "other" to NarrativeCardData("Other")),
            NarrativeCatalogData(), NarrativeStore.DEFAULT_LANGUAGES
        ))
        show()
        val before = store.load()!!
        click(Offset(300f, 300f), PointerButton.Secondary)
        assertFalse(strings.paste in labels(), "there is nothing to paste yet")

        click(strings.copyCards)
        assertTrue(strings.hintCopying in labels())
        // An empty place copies nothing and leaves the frame on.
        click(Offset(200f, 300f))
        assertTrue(strings.hintCopying in labels())
        drag(Offset(1300f, 720f), Offset(540f, 600f))
        assertTrue(strings.copied(2) in labels())
        assertFalse(strings.hintCopying in labels())
        assertEquals(before.cards, store.load()!!.cards)

        click("Tab 2")
        click(Offset(300f, 300f), PointerButton.Secondary)
        click(strings.paste)
        assertTrue(strings.pasted(2, 1) in labels())
        val project = store.load()!!
        val [first, second] = project.graph.tabs
        assertEquals(before.graph.tabs.first(), first)
        val [meeting, answer] = second.cards.drop(1)
        assertEquals(listOf(400 to 0), listOf(answer.x - meeting.x to answer.y - meeting.y))
        assertEquals(listOf(NarrativeLink(meeting.id, answer.id)), second.links)
        assertEquals(start.copy(separateStart = true, eventId = ""), project.cards[meeting.id])
        assertEquals(question, project.cards[answer.id])

        // The mouse has not moved, and the new cards still do not cover the previous ones.
        scene!!.sendPointerEvent(PointerEventType.Move, Offset(300f, 300f), timeMillis = time)
        repeat(2) {
            scene!!.sendKeyEvent(KeyEvent(Key.V, KeyEventType.KeyDown, isCtrlPressed = true))
            frames()
        }
        val pasted = store.load()!!.graph.tabs.last()
        assertEquals(7, pasted.cards.size)
        assertEquals(7, pasted.cards.distinctBy { it.x to it.y }.size)
        assertEquals(3, pasted.links.size)
    }

    private fun drag(from: Offset, to: Offset) {
        val scene = scene!!
        val pressed = PointerButtons(isPrimaryPressed = true)
        scene.sendPointerEvent(PointerEventType.Move, from, timeMillis = time)
        scene.sendPointerEvent(PointerEventType.Press, from, timeMillis = time, button = PointerButton.Primary, buttons = pressed)
        for (i in 1..5) scene.sendPointerEvent(PointerEventType.Move, from + (to - from) * (i / 5f), timeMillis = time + i, buttons = pressed)
        frames()
        scene.sendPointerEvent(PointerEventType.Release, to, timeMillis = time, button = PointerButton.Primary, buttons = PointerButtons())
        time += 500
        frames()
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
