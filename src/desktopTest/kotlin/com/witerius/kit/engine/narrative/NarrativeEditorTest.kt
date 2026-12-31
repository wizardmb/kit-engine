@file:OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)

package com.witerius.kit.engine.narrative

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ImageInfo

/** Drives the editor with a mouse, like a person does, and checks the files. */
class NarrativeEditorTest {
    private val folder: File = createTempDirectory("kit-narrative-ui").toFile()
    private val store = NarrativeStore(NarrativeFolder(folder))
    private var time = 0L
    private var language by mutableStateOf("ru")
    private val scene = ImageComposeScene(1400, 900, Density(1f)) {
        NarrativeEditor(NarrativeFolder(folder), { null }, {}, language)
    }

    @AfterTest
    fun cleanUp() {
        scene.close()
        folder.deleteRecursively()
    }

    private fun frames(count: Int = 4) = repeat(count) { scene.render(time * 1_000_000).close(); time += 16 }

    private fun open(): NarrativeTab {
        val deadline = System.currentTimeMillis() + 10_000
        while (store.load() == null && System.currentTimeMillis() < deadline) {
            frames(1)
            Thread.sleep(10)
        }
        repeat(20) { frames(1); Thread.sleep(10) }
        return tab()
    }

    private fun tab() = assertNotNull(store.load()).graph.tabs.first()

    private var startHeight = 0f

    /** The camera starts in the middle of the start card, which is at zero, and one unit is one pixel. */
    private fun screen(x: Float, y: Float) = Offset(700f - CardLayout.WIDTH / 2 + x, 450f - startHeight / 2 + y)

    private fun press(at: Offset, button: PointerButton = PointerButton.Primary) {
        scene.sendPointerEvent(PointerEventType.Move, at, timeMillis = time)
        scene.sendPointerEvent(
            PointerEventType.Press, at, timeMillis = time, button = button,
            buttons = PointerButtons(isPrimaryPressed = button == PointerButton.Primary, isSecondaryPressed = button == PointerButton.Secondary)
        )
    }

    private fun release(at: Offset, button: PointerButton = PointerButton.Primary) {
        scene.sendPointerEvent(PointerEventType.Release, at, timeMillis = time, button = button, buttons = PointerButtons())
        time += 500
        frames()
    }

    private fun click(at: Offset, button: PointerButton = PointerButton.Primary) {
        press(at, button)
        frames()
        release(at, button)
    }

    private fun drag(from: Offset, to: Offset) {
        press(from)
        for (i in 1..10) {
            scene.sendPointerEvent(
                PointerEventType.Move, from + (to - from) * (i / 10f), timeMillis = time, buttons = PointerButtons(isPrimaryPressed = true)
            )
            frames(1)
        }
        release(to)
    }

    @Test
    fun cardsAreAddedLinkedMovedAndDeleted() {
        open()
        startHeight = NarrativeBoard(tab(), store.load()!!.cards, listOf("en")).start.layout.height

        click(ADD_BUTTON)
        // The new card hangs on the mouse by the middle of its header.
        click(screen(730f, 18f))
        val added = tab().cards.last()
        assertEquals(2, tab().cards.size)
        assertEquals(600 to 0, added.x to added.y)

        val plus = screen(CardLayout.WIDTH, CardLayout.PORT_Y)
        val input = screen(600f, CardLayout.PORT_Y)
        click(plus)
        click(input)
        assertEquals(listOf(NarrativeLink(tab().start, added.id)), tab().links)

        drag(screen(700f, 45f), screen(750f, 145f))
        assertEquals(650 to 100, tab().cards.last().let { it.x to it.y })
        assertEquals(1, tab().links.size)

        val minusAtTheEnd = screen(650f, 100f + CardLayout.PORT_Y + CardLayout.MINUS_STEP)
        click(minusAtTheEnd)
        assertTrue(tab().links.isEmpty())

        // Esc leaves the linking, so the next click links nothing.
        click(plus)
        scene.sendKeyEvent(KeyEvent(Key.Escape, KeyEventType.KeyDown))
        frames()
        click(screen(650f, 100f + CardLayout.PORT_Y))
        assertTrue(tab().links.isEmpty())

        val body = screen(750f, 145f)
        click(body, PointerButton.Secondary)
        click(body + Offset(40f, 58f))
        click(CONFIRM_DELETE)
        assertEquals(1, tab().cards.size)
    }

    @Test
    fun languageChangesOnTheOpenBoard() {
        open()
        val russian = pixels()
        language = "en"
        frames()
        val english = pixels()
        assertFalse(russian.contentEquals(english), "labels on the card stay in the old language")
        assertEquals(1, tab().cards.size)
        // The language of the game changes texts of the cards, not labels.
        click(ENGLISH_SWITCH)
        assertTrue(english.contentEquals(pixels()))
    }

    /** The row of the start card with its type, which is a label of the editor. */
    private fun pixels(): ByteArray {
        val height = NarrativeBoard(tab(), store.load()!!.cards, listOf("en")).start.layout.height
        val image = Bitmap.makeFromImage(scene.render(time * 1_000_000))
        val top = (450 - height / 2 + CardLayout.HEADER + 4).toInt()
        return image.readPixels(ImageInfo.makeN32Premul(220, 16), 220 * 4, 590, top)!!
    }

    private companion object {
        val ADD_BUTTON = Offset(100f, 845f)
        val ENGLISH_SWITCH = Offset(1280f, 87f)
        val CONFIRM_DELETE = Offset(530f, 480f)
    }
}
