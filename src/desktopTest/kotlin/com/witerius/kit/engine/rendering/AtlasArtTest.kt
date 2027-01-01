package com.witerius.kit.engine.rendering

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.animation.CharacterAnimation.IDLE
import com.witerius.kit.engine.animation.CharacterAnimation.WALK
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.math.DirectionWay.*
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.rendering.characters.*
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AtlasArtTest {
    private val cell = 16
    private val views = listOf(DOWN, TOP, LEFT, DOWN_LEFT, TOP_LEFT)

    private fun render(width: Int, height: Int, block: DrawScope.() -> Unit): ImageBitmap {
        val target = ImageBitmap(width, height)
        val size = Size(width.toFloat(), height.toFloat())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(target), size, block)
        return target
    }

    private fun color(clip: Int, row: Int, frame: Int) = Color(50 + clip * 100, 20 + row * 40, 10 + frame * 30)

    // Only the left half of a cell is filled, so mirroring is visible.
    private fun sheet(clip: Int, rows: Int, frames: Int) = render(frames * cell, rows * cell) {
        for (row in 0 until rows) for (frame in 0 until frames) {
            drawRect(color(clip, row, frame), Offset(frame * 16f, row * 16f), Size(8f, 16f))
        }
    }

    // Loads run inside beginFrame, so a few frames are enough to get everything on screen.
    private val cache = SpriteCache(dispatcher = Dispatchers.Unconfined)

    private fun art(rows: List<DirectionWay> = views) = AtlasArt(
        mapOf(
            IDLE to AtlasClip(sheet(0, rows.size, 4), rows, 4, 6f),
            WALK to AtlasClip(sheet(1, rows.size, 8), rows, 8, 12f)
        ),
        cache = cache
    ).loaded()

    private fun AtlasArt.loaded(vararg scales: Float = floatArrayOf(1f)) = apply {
        repeat(30) {
            cache.beginFrame()
            render(1, 1) {
                for (scale in scales) for (animation in listOf(IDLE, WALK)) {
                    drawActor(this@loaded, DOWN, animation, 0f, null, scale)
                }
            }
        }
    }

    private class Actor(direction: DirectionWay, override val scale: Float = 1f) :
        BaseCharacter(WorldPosition(0f, 0f), direction, 1f) {
        override val type = object : BaseCharacterType {}
        override val skin = object : BaseCharacterSkin {}
        override val level = 1
    }

    private fun DrawScope.drawActor(
        art: CharacterArt, direction: DirectionWay, animation: CharacterAnimation, progress: Float,
        batch: SpriteBatch?, scale: Float = 1f
    ) = drawCharacter(
        Actor(direction, scale), art, 0, animation, progress, Viewport(size, Offset.Zero, 16f), batch
    )

    private fun check(art: AtlasArt, direction: DirectionWay, row: Int, mirrored: Boolean) {
        for ([clip, animation] in listOf(IDLE, WALK).withIndex()) {
            val frames = if (animation == IDLE) 4 else 8
            for (frame in 0 until frames) for (batch in listOf(null, SpriteBatch())) {
                val pixels = render(cell, cell) {
                    batch?.begin()
                    drawActor(art, direction, animation, (frame + .5f) / frames, batch)
                    batch?.flush(this)
                }.toPixelMap()
                val filled = if (mirrored) 12 else 3
                assertEquals(color(clip, row, frame), pixels[filled, 8], "$direction $animation $frame")
                assertEquals(0f, pixels[15 - filled, 8].alpha, "$direction $animation $frame")
            }
        }
    }

    @Test
    fun fiveRowsCoverEightDirections() {
        val art = art()
        views.forEachIndexed { row, view -> check(art, view, row, mirrored = false) }
        check(art, RIGHT, 2, mirrored = true)
        check(art, DOWN_RIGHT, 3, mirrored = true)
        check(art, TOP_RIGHT, 4, mirrored = true)
    }

    @Test
    fun missingViewsFallBack() {
        val fourViews = art(listOf(DOWN, TOP, RIGHT))
        check(fourViews, TOP_RIGHT, 2, mirrored = false)
        check(fourViews, DOWN_LEFT, 2, mirrored = true)
        check(art(listOf(DOWN)), LEFT, 0, mirrored = false)
    }

    @Test
    fun mixedCrowdStaysInOneBatch() {
        val art = art()
        val batch = SpriteBatch()
        fun frame(enabled: Boolean) = render(64, 64) {
            batch.begin(enabled)
            repeat(9000) { i ->
                drawActor(
                    art, DirectionWay.entries[i % 8], if (i % 3 == 0) IDLE else WALK,
                    i % 8 / 8f, batch, scale = 1f + i % 5
                )
            }
            batch.flush(this)
        }.toPixelMap()

        val grouped = frame(true)
        assertEquals(3, batch.calls)
        val direct = frame(false)
        assertEquals(9000, batch.calls)
        for (y in 0..63) for (x in 0..63) assertEquals(direct[x, y], grouped[x, y], "pixel ($x, $y)")
    }

    @Test
    fun regionsAndWholeImagesKeepOrder() {
        val image = sheet(0, 1, 1)
        val batch = SpriteBatch()
        val pixels = render(cell, cell) {
            batch.begin()
            repeat(4) { batch.draw(this, image, Offset.Zero) }
            drawActor(art(), DOWN, WALK, 0f, batch, scale = 2f)
            batch.flush(this)
        }.toPixelMap()
        assertEquals(2, batch.calls)
        assertEquals(color(1, 0, 0), pixels[3, 8])
    }

    @Test
    fun smallSpritesAverageDetailWithoutNeighbors() {
        // One-pixel stripes in the first cell, solid red in the others.
        val sheet = render(128, 64) {
            drawRect(Color.Red)
            for (x in 0 until 64) drawRect(if (x % 2 == 0) Color.Black else Color.White, Offset(x.toFloat(), 0f), Size(1f, 64f))
        }
        val art = AtlasArt(mapOf(IDLE to AtlasClip(sheet, listOf(DOWN), 2, 6f)), cache = cache)
        for (side in listOf(8, 13, 16, 27, 32)) {
            art.loaded(side / 16f)
            val pixels = render(side, side) {
                val batch = SpriteBatch()
                batch.begin()
                drawActor(art, DOWN, IDLE, 0f, batch, scale = side / 16f)
                batch.flush(this)
            }.toPixelMap()
            for (x in 0 until side) {
                val pixel = pixels[x, side / 2]
                assertEquals(.5f, pixel.red, .02f, "side $side, x $x")
                assertEquals(pixel.red, pixel.blue, .01f, "side $side, x $x")
            }
        }
    }

    @Test
    fun progressFollowsFrameRateAndWraps() {
        val art = art()
        assertEquals(.25f, art.progressAt(WALK, 2f / 12f), 1e-4f)
        assertEquals(.5f, art.progressAt(IDLE, 1f), 1e-4f)
        assertEquals(.5f, art.progressAt(WALK, 1f), 1e-4f)
    }

    @Test
    fun preloadedArtIsVisibleOnItsFirstFrame() {
        val art = AtlasArt(mapOf(IDLE to AtlasClip(sheet(0, 1, 4), listOf(DOWN), 4, 6f)), cache = cache)
        fun firstFrame() = render(cell, cell) { drawActor(art, DOWN, IDLE, 0f, null) }.toPixelMap()[3, 8]
        assertEquals(0f, firstFrame().alpha)
        cache.clear()
        repeat(30) {
            art.preload(cell.toFloat())
            cache.beginFrame()
        }
        assertEquals(color(0, 0, 0), firstFrame())
    }

    @Test
    fun badSheetsAreRejected() {
        assertFailsWith<IllegalArgumentException> { AtlasClip(sheet(0, 5, 8), views, 7, 6f) }
        assertFailsWith<IllegalArgumentException> { AtlasClip(sheet(0, 4, 8), views, 8, 6f) }
        assertFailsWith<IllegalArgumentException> { AtlasArt(mapOf(WALK to AtlasClip(sheet(0, 5, 8), views, 8, 6f))) }
    }
}
