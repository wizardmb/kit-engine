package com.witerius.kit.engine.rendering

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.animation.CharacterAnimation.IDLE
import com.witerius.kit.engine.animation.CharacterAnimation.WALK
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.math.DirectionWay.*
import com.witerius.kit.engine.rendering.characters.*
import kotlinx.coroutines.Dispatchers
import java.io.File
import java.nio.file.Files
import kotlin.random.Random
import kotlin.test.*

class FileSheetStoreTest {
    private val folder: File = Files.createTempDirectory("sheets").toFile()

    @AfterTest
    fun cleanUp() {
        folder.deleteRecursively()
    }

    private val files get() = folder.listFiles().orEmpty().toList()

    /** Random translucent pixels, which hardly compress. */
    private fun noise(seed: Int, side: Int = 64) = ImageBitmap(side, side).also { image ->
        val canvas = Canvas(image)
        val random = Random(seed)
        for (y in 0 until side) for (x in 0 until side) {
            val paint = Paint().apply { color = Color(random.nextInt()) }
            canvas.drawRect(x.toFloat(), y.toFloat(), x + 1f, y + 1f, paint)
        }
    }

    private fun assertSame(expected: ImageBitmap, actual: ImageBitmap?) {
        assertNotNull(actual)
        assertEquals(expected.width to expected.height, actual.width to actual.height)
        assertContentEquals(expected.asSkiaBitmap().readPixels(), actual.asSkiaBitmap().readPixels())
    }

    @Test
    fun sheetSurvivesRestart() {
        val first = FileSheetStore(folder, version = "1")
        assertNull(first.read("hero"))
        first.write("hero", noise(1))
        first.write("wasp", noise(2, side = 32))
        first.flush()
        val second = FileSheetStore(folder, version = "1")
        assertSame(noise(1), second.read("hero"))
        assertSame(noise(2, side = 32), second.read("wasp"))
        assertNull(second.read("bee"))
        assertNull(FileSheetStore(folder, version = "2").read("hero"), "Another version must not see old pictures")
    }

    @Test
    fun damagedFilesAreIgnoredAndReplaced() {
        val store = FileSheetStore(folder, version = "1")
        fun save() {
            store.write("hero", noise(1))
            store.flush()
        }
        save()
        val whole = files.single().readBytes()
        val changed = whole.copyOf().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() }
        for (bytes in listOf(ByteArray(0), whole.copyOf(10), whole.copyOf(whole.size / 2), whole + 1, changed, ByteArray(whole.size))) {
            files.single().writeBytes(bytes)
            assertNull(store.read("hero"))
        }
        save()
        assertSame(noise(1), store.read("hero"))
    }

    @Test
    fun oldestFilesGoWhenTheLimitIsReached() {
        // A sheet takes about 16 KB, so six fit.
        val store = FileSheetStore(folder, limitBytes = 100_000, version = "1")
        fun age(minutes: Int) = files.forEach { it.setLastModified(System.currentTimeMillis() - minutes * 60_000L) }
        for (i in 0 until 5) store.write("$i", noise(i))
        store.flush()
        age(10)
        assertNotNull(store.read("0"))
        for (i in 5 until 8) {
            store.write("$i", noise(i))
            store.flush()
            assertTrue(files.sumOf { it.length() } <= 100_000)
        }
        assertNotNull(store.read("0"), "It was used recently")
        assertNotNull(store.read("7"))
        assertTrue((1..4).any { store.read("$it") == null })
    }

    @Test
    fun codeVersionFollowsClasses() {
        val code = File(folder, "code").apply { mkdirs() }
        val type = File(code, "A.class").apply { writeText("a") }
        fun version() = FileSheetStore.codeVersion(code.path)
        val first = version()
        assertEquals(first, version())
        File(code, "story.json").writeText("text")
        assertEquals(first, version(), "Resources do not matter")
        type.writeText("ab")
        assertNotEquals(first, version())
    }

    private class Painted(val color: Color) : CharacterArt {
        var draws = 0

        override fun draw(
            scope: KitDrawScope, center: Offset, sidePx: Float, direction: DirectionWay,
            frameIndex: Int, animation: CharacterAnimation, progress: Float
        ) {
            draws++
            val shade = color.copy(blue = (direction.ordinal * 2 + animation.ordinal % 2) / 20f)
            scope.drawRect(shade, center - Offset(sidePx, sidePx), Size(sidePx * 2, sidePx * 2))
        }
    }

    /** Draws the art until it is loaded and returns its color. */
    private fun show(art: AtlasArt, cache: SpriteCache, view: DirectionWay, animation: CharacterAnimation): Color {
        val batch = SpriteBatch()
        val target = ImageBitmap(1, 1)
        repeat(20) {
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(target), Size(1f, 1f)) {
                cache.beginFrame()
                batch.begin()
                art.draw(this, batch, Offset.Zero, 60f, view, 0, animation, 0f)
                batch.flush(this)
            }
        }
        return target.toPixelMap()[0, 0]
    }

    @Test
    fun namedArtIsDrawnOnlyOnce() {
        fun launch(art: Painted, name: String?): List<Color> {
            val store = FileSheetStore(folder, version = "1")
            val cache = SpriteCache(64L * 1024 * 1024, Dispatchers.Unconfined)
            cache.store = store
            val atlas = art.toAtlasArt(frameCount = 4, cellSize = 64, cache = cache)
            if (name != null) atlas.named(name)
            val colors = listOf(DOWN, LEFT).flatMap { view -> listOf(IDLE, WALK).map { show(atlas, cache, view, it) } }
            store.flush()
            return colors
        }

        val red = Painted(Color.Red)
        val colors = launch(red, "red")
        assertEquals(4, colors.toSet().size)
        assertTrue(red.draws > 0)

        val again = Painted(Color.Red)
        assertEquals(colors, launch(again, "red"))
        assertEquals(0, again.draws)

        val green = Painted(Color.Green)
        assertNotEquals(colors, launch(green, "green"))
        assertTrue(green.draws > 0)

        val count = files.size
        repeat(2) {
            val unnamed = Painted(Color.Red)
            launch(unnamed, null)
            assertTrue(unnamed.draws > 0)
        }
        assertEquals(count, files.size)
    }
}
