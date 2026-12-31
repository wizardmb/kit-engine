package com.witerius.kit.engine.narrative

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.rendering.KitDrawScope
import com.witerius.kit.engine.rendering.characters.AtlasArt
import com.witerius.kit.engine.rendering.characters.AtlasClip
import com.witerius.kit.engine.rendering.characters.CharacterArt
import com.witerius.kit.engine.rendering.characters.toAtlasArt
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** Pictures that the game draws with code. */
class ArtTest {
    private val folder: File = createTempDirectory("kit-arts").toFile()

    @AfterTest
    fun cleanUp() {
        folder.deleteRecursively()
    }

    /** Red on the left half when it looks down, blue otherwise. */
    private object Half : CharacterArt {
        override fun draw(
            scope: KitDrawScope, center: Offset, sidePx: Float, direction: DirectionWay,
            frameIndex: Int, animation: CharacterAnimation, progress: Float
        ) = scope.drawRect(
            if (direction == DirectionWay.DOWN) Color.Red else Color.Blue, center - Offset(sidePx / 2, sidePx / 2), Size(sidePx / 2, sidePx)
        )
    }

    /** Only the painted half is left. */
    private fun assertHalf(color: Color, image: ImageBitmap) {
        assertEquals(listOf(256, 512), listOf(image.width, image.height))
        assertEquals(listOf(color, color), image.colors())
    }

    private fun ImageBitmap.colors() = toPixelMap().let { listOf(it[width / 4, height / 2], it[width * 3 / 4, height / 2]) }

    private fun render(art: CharacterArt, direction: DirectionWay = DirectionWay.DOWN) =
        runBlocking { NarrativeArt("a", "A", art, direction).render() }

    @Test
    fun anyArtGivesAPicture() {
        assertHalf(Color.Red, render(Half))
        assertHalf(Color.Red, render(Half.toAtlasArt(cellSize = 64)))
        // Like a sheet from a file: only its cells are known.
        val sheet = AtlasClip(512, listOf(DirectionWay.LEFT, DirectionWay.DOWN), 2, 8f) { _ ->
            ImageBitmap(1024, 1024).also { image ->
                val canvas = androidx.compose.ui.graphics.Canvas(image)
                fun fill(color: Color, x: Float, y: Float) =
                    canvas.drawRect(x, y, x + 256, y + 512, androidx.compose.ui.graphics.Paint().also { it.color = color })
                fill(Color.Blue, 0f, 0f)
                fill(Color.Red, 0f, 512f)
            }
        }
        val fromFile = AtlasArt(mapOf(CharacterAnimation.IDLE to sheet))
        assertHalf(Color.Red, render(fromFile))
        assertHalf(Color.Blue, render(fromFile, DirectionWay.RIGHT))
        val drawn = runBlocking { NarrativeArt("b", "B") { drawRect(Color.Red, size = Size(size.width / 2, size.height)) }.render() }
        assertEquals(listOf(Color.Red, Color.Transparent), drawn.colors())
        assertFailsWith<IllegalArgumentException> { NarrativeArt("a b", "", Half) }
    }

    @Test
    fun entryKeepsTheIdOfTheArt() {
        val store = NarrativeStore(NarrativeFolder(folder))
        val state = NarrativeEditorState.open(store, "en")
        val art = NarrativeArt("HALF_DEFAULT", "Half", Half)
        state.arts = listOf(art)
        assertTrue(state.saveEntry(NarrativeKind.CHARACTER, NarrativeEntryData("half", " ${art.picture} ")), state.error)
        val picture = assertNotNull(store.load()).catalog.characters.single().picture
        assertEquals("HALF_DEFAULT", NarrativeArt.idOf(picture))
        assertNull(NarrativeArt.idOf("sprites/half.png"))
        assertNotNull(runBlocking { state.loadPicture(picture) })
        assertNull(runBlocking { state.loadPicture("art:gone") })
        assertTrue(!File(folder, "images").exists())
    }
}
