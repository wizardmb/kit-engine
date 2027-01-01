package com.witerius.kit.engine.rendering

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.rendering.terrain.TerrainCache
import com.witerius.kit.engine.rendering.terrain.drawTerrain
import com.witerius.kit.engine.rendering.terrain.terrainResolution
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals

class TerrainLodTest {
    @Test
    fun thresholds() {
        assertEquals(listOf(1, 16, 32, 64, 128),
            listOf(11f, 12f, 24f, 48f, 96f).map(::terrainResolution))
    }

    @Test
    fun negativeTileKeepsDetailAndInvalidatesAtEachResolution() {
        val cache = TerrainCache()
        val image = ImageBitmap(64, 64)
        val viewport = Viewport(Size(64f, 64f), Offset(-.5f, -.5f), 64f)
        var builds = 0
        fun frame(level: Int) {
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), viewport.size) {
                cache.draw(this, viewport, level) { chunk ->
                    builds++
                    assertEquals(level.toFloat(), chunk.cellSize)
                    assertEquals(0, chunk.endX)
                    assertEquals(0, chunk.endY)
                    drawTerrain(chunk) { _, _, origin, tile ->
                        drawRect(Color.Green, origin, tile)
                        if (level > 1) drawCircle(Color.Red, tile.width / 8f,
                            origin + Offset(tile.width / 2, tile.height / 2))
                    }
                }
            }
        }
        frame(1)
        assertEquals(Color.Green, image.toPixelMap()[32, 32])
        frame(64)
        frame(64)
        assertEquals(2, builds)
        assertEquals(Color.Red, image.toPixelMap()[32, 32])
        assertEquals(Color.Green, image.toPixelMap()[1, 1])
        cache.invalidate(-1, -1)
        frame(64)
        frame(128)
        assertEquals(4, builds)
    }

    /** A new zoom shows the coarse ground at once and the detailed one as soon as the background is done with it. */
    @Test
    fun detailIsPaintedInBackground() {
        val work = ArrayDeque<Runnable>()
        val cache = TerrainCache(dispatcher = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) { work += block }
        })
        val image = ImageBitmap(64, 64)
        val viewport = Viewport(Size(64f, 64f), Offset(.5f, .5f), 64f)
        fun frame(level: Int): Color {
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), viewport.size) {
                cache.draw(this, viewport, level) { chunk ->
                    drawRect(if (chunk.cellSize == 8f) Color.Red else if (chunk.cellSize == 32f) Color.Green else Color.Blue)
                }
            }
            return image.toPixelMap()[32, 32]
        }
        fun finishWork() { while (work.isNotEmpty()) work.removeFirst().run() }
        assertEquals(Color.Red, frame(32))
        finishWork()
        assertEquals(Color.Green, frame(32))
        // The previous zoom is sharper than the coarse ground.
        assertEquals(Color.Green, frame(64))
        // Chunks around the previous view were still being painted, so the new ones had to wait.
        finishWork()
        frame(64)
        finishWork()
        assertEquals(Color.Blue, frame(64))
        // Chunks that were being painted when the ground changed are out of date.
        cache.clear()
        assertEquals(Color.Red, frame(64))
        cache.clear()
        finishWork()
        assertEquals(Color.Red, frame(64))
        finishWork()
        assertEquals(Color.Blue, frame(64))
    }
}
