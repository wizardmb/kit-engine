package com.witerius.kit.engine.rendering

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.animation.CharacterAnimation.IDLE
import com.witerius.kit.engine.animation.CharacterAnimation.WALK
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.math.DirectionWay.*
import com.witerius.kit.engine.rendering.characters.*
import kotlinx.coroutines.Dispatchers
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpriteCacheTest {
    private val views = listOf(DOWN, TOP, LEFT, DOWN_LEFT, TOP_LEFT)
    private val mb = 1024L * 1024
    private val batch = SpriteBatch()

    private fun render(width: Int, height: Int, block: DrawScope.() -> Unit): ImageBitmap {
        val target = ImageBitmap(width, height)
        val size = Size(width.toFloat(), height.toFloat())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(target), size, block)
        return target
    }

    private fun cache(limit: Long) = SpriteCache(limit * mb, Dispatchers.Unconfined)

    private fun colorOf(species: Int) = Color(20 + species % 12 * 20, 20 + species / 12 * 20, 77)

    /** 40 solid cells of 256 pixels: 10 MB at full size, 2.5 MB at 128, 0.6 MB at 64. */
    private fun species(i: Int, cache: SpriteCache, keepSharp: Boolean = false, loads: MutableList<Int>? = null) =
        AtlasArt(mapOf(IDLE to AtlasClip(256, views, 8, 6f) { cell ->
            loads?.add(cell)
            render(cell * 8, cell * 5) { drawRect(colorOf(i)) }
        }), keepSharp, cache)

    /** Draws every art once in its own column and returns the colors, or null where nothing was drawn. */
    private fun frame(cache: SpriteCache, arts: List<AtlasArt>, side: Float): List<Color?> {
        // Sprites overlap: each column shows the art whose center is there, because it is drawn last.
        val pixels = render(arts.size, 1) {
            cache.beginFrame()
            batch.begin()
            arts.forEachIndexed { x, art ->
                drawContext.canvas.save()
                drawContext.canvas.clipRect(x.toFloat(), 0f, x + 1f, 1f)
                art.draw(this, batch, Offset(x.toFloat(), 0f), side, DOWN, 0, IDLE, 0f)
                batch.flush(this)
                drawContext.canvas.restore()
            }
        }.toPixelMap()
        return arts.indices.map { x -> pixels[x, 0].takeIf { it.alpha > 0f } }
    }

    private fun levels(cache: SpriteCache, arts: List<AtlasArt>, side: Float, frames: Int) =
        repeat(frames) { frame(cache, arts, side) }

    @Test
    fun loadsTheSmallestScaleThatIsNotEnlarged() {
        val loads = mutableListOf<Int>()
        val cache = cache(64)
        val art = listOf(species(0, cache, loads = loads))
        for (side in listOf(80f, 128f, 40f, 160f, 300f, 5f)) levels(cache, art, side, 4)
        assertEquals(listOf(128, 64, 256, 16), loads)
    }

    @Test
    fun manySpeciesShareOneBatch() {
        val cache = cache(256)
        val arts = List(100) { species(it, cache) }
        for (side in listOf(32f, 64f)) levels(cache, arts, side, 40)
        fun draw(enabled: Boolean) = render(48, 48) {
            cache.beginFrame()
            batch.begin(enabled)
            repeat(1000) { i ->
                val center = Offset((i * 37 % 48).toFloat(), (i * 91 % 48).toFloat())
                arts[i * 7 % 100].draw(this, batch, center, 20f + i % 44, DirectionWay.entries[i % 8], 0, IDLE, i % 8 / 8f)
            }
            batch.flush(this)
        }.toPixelMap()

        assertTrue(cache.usedBytes > SpritePage.bytesOf(SpritePage.SIDE) * 4)
        val grouped = draw(true)
        assertEquals(1, batch.calls)
        val direct = draw(false)
        assertEquals(1000, batch.calls)
        for (y in 0..47) for (x in 0..47) assertEquals(direct[x, y], grouped[x, y], "pixel ($x, $y)")
    }

    /** With a high limit the pages get larger instead of becoming too many for one draw call. */
    @Test
    fun highLimitStillSharesOneBatch() {
        val cache = cache(640)
        val arts = List(36) { species(it, cache) }
        levels(cache, arts, 200f, 160)
        assertFalse(cache.isReduced)
        assertTrue(cache.usedBytes > SpritePage.bytesOf(SpritePage.SIDE) * MAX_TEXTURES)
        assertTrue(cache.usedBytes <= 640 * mb)
        render(8, 8) {
            cache.beginFrame()
            batch.begin()
            repeat(1000) { i -> arts[i * 7 % 36].draw(this, batch, Offset.Zero, 200f, DirectionWay.entries[i % 8], 0, IDLE, i % 8 / 8f) }
            batch.flush(this)
        }
        assertEquals(1, batch.calls)
    }

    @Test
    fun unseenSpeciesLeaveAndLimitHolds() {
        val cache = cache(64)
        val arts = List(60) { species(it, cache) }
        // Six species of 2.5 MB are visible at a time, all of them together need 150 MB.
        for (group in arts.indices.chunked(6)) {
            repeat(24) {
                frame(cache, group.map { arts[it] }, 100f)
                assertTrue(cache.usedBytes <= 64 * mb)
            }
            assertEquals(group.map(::colorOf), frame(cache, group.map { arts[it] }, 100f))
            assertFalse(cache.isReduced)
        }
    }

    @Test
    fun visibleSpritesNeverDisappearWhileZooming() {
        val cache = cache(64)
        val arts = List(20) { species(it, cache) }
        levels(cache, arts, 40f, 30)
        val expected = arts.indices.map(::colorOf)
        // Every step needs other scales, and the largest ones do not fit.
        for (side in listOf(60f, 90f, 160f, 240f, 100f, 30f, 250f, 20f)) repeat(8) {
            assertEquals(expected, frame(cache, arts, side), "side $side, frame $it")
            assertTrue(cache.usedBytes <= 64 * mb)
        }
    }

    @Test
    fun overflowReducesCellsAndKeepsSharpOnes() {
        val cache = cache(64)
        val crowdLoads = mutableListOf<Int>()
        val heroLoads = mutableListOf<Int>()
        val hero = species(0, cache, keepSharp = true, loads = heroLoads)
        val crowd = List(30) { species(it + 1, cache, loads = crowdLoads) }
        levels(cache, crowd + hero, 200f, 60)
        assertTrue(cache.isReduced)
        assertEquals(256, heroLoads.last())
        assertEquals(64, crowdLoads.last())
        assertEquals((1..30).map(::colorOf) + colorOf(0), frame(cache, crowd + hero, 200f))

        // A stable scene settles: nothing is loaded over and over.
        val before = crowdLoads.size + heroLoads.size
        levels(cache, crowd + hero, 200f, 200)
        assertEquals(before, crowdLoads.size + heroLoads.size)

        // Full detail returns when most of the crowd leaves.
        levels(cache, crowd.take(2) + hero, 200f, 200)
        assertFalse(cache.isReduced)
        assertEquals(256, crowdLoads.last())
    }

    @Test
    fun clipLargerThanAPageTakesOnlyTheSpaceItNeeds() {
        val cache = cache(200)
        // 40 cells of 512 pixels are 40 MB: two full pages of 16 MB and a half of the third.
        val art = AtlasArt(mapOf(IDLE to AtlasClip(512, views, 8, 6f) { cell ->
            render(cell * 8, cell * 5) { drawRect(colorOf(0)) }
        }), cache = cache)
        levels(cache, listOf(art), 400f, 20)
        assertEquals(listOf<Color?>(colorOf(0)), frame(cache, listOf(art), 400f))
        assertEquals(48 * mb, cache.usedBytes)
    }

    @Test
    fun sharpArtYieldsWhenItAloneDoesNotFit() {
        val cache = cache(32)
        val arts = List(10) { species(it, cache, keepSharp = true) }
        levels(cache, arts, 256f, 60)
        assertTrue(cache.isReduced)
        assertEquals(arts.indices.map(::colorOf), frame(cache, arts, 256f))
        assertTrue(cache.usedBytes <= 32 * mb)
    }

    @Test
    fun idleReplacesAnimationThatIsStillLoading() {
        val cache = cache(64)
        var ready = false
        val clip = { color: Color -> render(128, 16) { drawRect(color) } }
        val art = AtlasArt(
            mapOf(
                IDLE to AtlasClip(clip(Color.Red), listOf(DOWN), 8, 6f),
                WALK to AtlasClip(16, listOf(DOWN), 8, 12f) { check(ready); clip(Color.Blue) }
            ), cache = cache
        )
        fun pixel(animation: CharacterAnimation) = render(16, 16) {
            cache.beginFrame()
            batch.begin()
            art.draw(this, batch, Offset(8f, 8f), 16f, DOWN, 0, animation, 0f)
            batch.flush(this)
        }.toPixelMap()[8, 8]
        repeat(3) { pixel(IDLE) }
        assertEquals(Color.Red, pixel(IDLE))
        ready = true
        assertEquals(Color.Red, pixel(WALK))
        repeat(10) { pixel(WALK) }
        assertEquals(Color.Blue, pixel(WALK))
    }

    @Test
    fun characterStaysVisibleWhenIdleWasEvictedDuringAWalk() {
        for (keepSharp in listOf(false, true)) {
            // One page of 16 MB, and each clip takes 10 MB.
            val cache = cache(32)
            fun clip(color: Color) = AtlasClip(256, views, 8, 6f) { cell ->
                render(cell * 8, cell * 5) { drawRect(color) }
            }
            val art = AtlasArt(mapOf(IDLE to clip(Color.Red), WALK to clip(Color.Blue)), keepSharp, cache)
            fun pixel(animation: CharacterAnimation) = render(1, 1) {
                cache.beginFrame()
                batch.begin()
                art.draw(this, batch, Offset.Zero, 200f, DOWN, 0, animation, 0f)
                batch.flush(this)
            }.toPixelMap()[0, 0]
            repeat(5) { pixel(IDLE) }
            // Other characters come and go during the walk and take the space of the idle clip.
            val passersby = List(6) { species(it, cache) }
            repeat(240) {
                assertEquals(1f, pixel(WALK).alpha, "walk, frame $it, sharp $keepSharp")
                render(1, 1) {
                    batch.begin()
                    passersby[it / 40].draw(this, batch, Offset.Zero, 100f, DOWN, 0, IDLE, 0f)
                    batch.flush(this)
                }
            }
            assertEquals(Color.Blue, pixel(WALK))
            repeat(20) { assertEquals(1f, pixel(IDLE).alpha, "stop, frame $it, sharp $keepSharp") }
            assertEquals(Color.Red, pixel(IDLE))
        }
    }

    @Test
    fun loadErrorsReachTheGame() {
        val cache = cache(64)
        val art = AtlasArt(mapOf(IDLE to AtlasClip(16, listOf(DOWN), 1, 1f) { error("no file") }), cache = cache)
        val failure = assertFailsWith<IllegalStateException> { levels(cache, listOf(art), 16f, 4) }
        assertEquals("no file", failure.message)
    }

    @Test
    fun vectorArtBecomesAClip() {
        class Dial : CharacterArt {
            override fun draw(
                scope: KitDrawScope, center: Offset, sidePx: Float, direction: DirectionWay,
                frameIndex: Int, animation: CharacterAnimation, progress: Float
            ) {
                // Spills over the cell on purpose: neighbors must stay clean.
                val color = if (direction == LEFT) Color.Red else Color.Blue
                scope.drawRect(color.copy(red = progress), center - Offset(sidePx, sidePx), Size(sidePx * 2, sidePx * 2))
            }
        }

        val cache = cache(64)
        val clip = Dial().toAtlasClip(IDLE, listOf(DOWN, LEFT), 4, 4f, cellSize = 64)
        val art = AtlasArt(mapOf(IDLE to clip), cache = cache)
        for (side in listOf(16, 50, 64)) for (frame in 0..3) {
            fun pixels() = render(side, side) {
                cache.beginFrame()
                batch.begin()
                art.draw(this, batch, center, side.toFloat(), RIGHT, 0, IDLE, frame / 4f)
                batch.flush(this)
            }.toPixelMap()
            repeat(3) { pixels() }
            val pixels = pixels()
            for (x in 0 until side) assertEquals(frame / 4f, pixels[x, side / 2].red, .01f, "side $side, frame $frame, x $x")
        }
    }

    /** Every view has its own color, and the animations differ in blue. */
    private class Compass : CharacterArt {
        val drawn = ArrayList<DirectionWay>()

        override fun draw(
            scope: KitDrawScope, center: Offset, sidePx: Float, direction: DirectionWay,
            frameIndex: Int, animation: CharacterAnimation, progress: Float
        ) {
            drawn += direction
            scope.drawRect(colorOf(direction, animation), center - Offset(sidePx, sidePx), Size(sidePx * 2, sidePx * 2))
        }

        fun colorOf(view: DirectionWay, animation: CharacterAnimation) =
            Color(20 + view.ordinal * 30, 100, if (animation == IDLE) 0 else 255)
    }

    private fun AtlasArt.pixel(
        cache: SpriteCache, side: Float, view: DirectionWay, animation: CharacterAnimation = IDLE, newFrame: Boolean = true
    ) =
        render(1, 1) {
            if (newFrame) cache.beginFrame()
            batch.begin()
            draw(this, batch, Offset.Zero, side, view, 0, animation, 0f)
            batch.flush(this)
        }.toPixelMap()[0, 0]

    @Test
    fun vectorArtLoadsOnlyTheViewsInSight() {
        val cache = cache(64)
        val compass = Compass()
        val art = compass.toAtlasArt(frameCount = 8, cellSize = 256, cache = cache)
        repeat(12) { art.pixel(cache, 200f, LEFT) }
        assertEquals(compass.colorOf(LEFT, IDLE), art.pixel(cache, 200f, LEFT))
        assertEquals(setOf(LEFT), compass.drawn.toSet())
        // Right views are mirrored left ones, so nothing is loaded for them.
        assertEquals(compass.colorOf(LEFT, IDLE), art.pixel(cache, 200f, RIGHT))
        // The closest view stays until the new one is ready.
        repeat(12) { art.pixel(cache, 200f, DOWN) }
        assertEquals(compass.colorOf(LEFT, IDLE), art.pixel(cache, 200f, TOP_LEFT))
        repeat(12) { art.pixel(cache, 200f, TOP_LEFT) }
        assertEquals(compass.colorOf(TOP_LEFT, IDLE), art.pixel(cache, 200f, TOP_LEFT))
        assertEquals(setOf(LEFT, DOWN, TOP_LEFT), compass.drawn.toSet())
    }

    /** All views of these would take 300 MB. */
    @Test
    fun manyLoneCharactersStaySharp() {
        val cache = cache(128)
        val arts = List(15) { Compass().toAtlasArt(frameCount = 8, cellSize = 256, cache = cache) }
        repeat(60) { arts.forEachIndexed { i, art -> if (i == 0) cache.beginFrame(); drawOnly(art, 200f, views[i % 5]) } }
        assertFalse(cache.isReduced)
        assertTrue(cache.usedBytes <= 128 * mb)
    }

    private fun drawOnly(art: AtlasArt, side: Float, view: DirectionWay) {
        render(1, 1) {
            batch.begin()
            art.draw(this, batch, Offset.Zero, side, view, 0, IDLE, 0f)
            batch.flush(this)
        }
    }

    @Test
    fun stillPictureIsShownUntilFramesAreReady() {
        val cache = cache(32)
        val compass = Compass()
        val art = compass.toAtlasArt(frameCount = 8, cellSize = 256, cache = cache)
        fun frames(count: Int) = repeat(count) {
            cache.keepStills(listOf(art))
            cache.beginFrame()
        }
        frames(20)
        assertEquals(views.toSet(), compass.drawn.toSet())
        // Others come and go and use up the whole limit, but the still picture stays.
        for (i in 0 until 8) {
            val passerby = species(i, cache)
            repeat(10) { frames(1); drawOnly(passerby, 200f, DOWN) }
        }
        fun check() {
            for (view in views) {
                val pixel = art.pixel(cache, 200f, view, WALK, newFrame = false)
                assertEquals(compass.colorOf(view, IDLE), pixel, "$view")
            }
        }
        check()
        // After a reset it is made again.
        cache.clear()
        assertEquals(0f, art.pixel(cache, 200f, DOWN, newFrame = false).alpha)
        cache.clear()
        frames(20)
        check()
    }

    /** Otherwise the GPU would receive the whole page after every cell. */
    @Test
    fun pageChangesOnlyOnCommit() {
        val page = SpritePage()
        val sheet = ImageBitmap(64, 64)
        Canvas(sheet).drawRect(0f, 0f, 64f, 64f, Paint().apply { color = Color.Red })
        fun generation() = page.image.asSkiaBitmap().generationId
        val before = generation()
        repeat(3) { page.writer().write(sheet, IntOffset.Zero, 64, IntOffset(it * 64, 0), 64) }
        assertEquals(before, generation())
        page.commit()
        assertTrue(generation() != before)
        assertEquals(Color.Red, page.image.toPixelMap()[130, 10])
    }

    /** Every upload is a whole page, so they must not follow one another on every frame. */
    @Test
    fun uploadsAreSpreadOverFrames() {
        val cache = cache(256)
        val arts = List(30) { species(it, cache) }
        val frames = 120
        levels(cache, arts, 100f, frames)
        assertEquals(arts.indices.map(::colorOf), frame(cache, arts, 100f))
        assertTrue(cache.uploadedBytes <= (frames + 4) * 4 * mb, "${cache.uploadedBytes / mb} MB")
    }

    @Test
    fun idleFramesOfVectorArtStayWithinTheirShare() {
        val cache = cache(32)
        // Each frame takes 1 MB, and an eighth of the limit is 4 MB.
        fun request(key: Int) = cache.frameFor(key, 512, 512) { ImageBitmap(512, 512) }
        repeat(4) { assertTrue(request(it) != null) }
        assertEquals(null, request(4))
        cache.beginFrame()
        assertTrue(request(4) != null)
        assertEquals(4 * mb, cache.usedBytes)
    }

    @Test
    fun pageSpaceMergesBack() {
        val page = SpritePage()
        val random = Random(1)
        val used = mutableListOf<Pair<IntOffset, Int>>()
        repeat(5000) {
            val block = 16 shl random.nextInt(6)
            if (random.nextBoolean() && page.roomFor(block) > 0) {
                val position = page.allocate(block)
                assertEquals(IntOffset(position.x / block * block, position.y / block * block), position)
                assertTrue(used.none { [other, side] ->
                    position.x < other.x + side && other.x < position.x + block &&
                            position.y < other.y + side && other.y < position.y + block
                })
                used += position to block
            } else if (used.isNotEmpty()) {
                val [position, side] = used.removeAt(random.nextInt(used.size))
                page.free(position, side)
            }
        }
        used.forEach { [position, side] -> page.free(position, side) }
        assertEquals(1, page.roomFor(SpritePage.SIDE))
    }
}
