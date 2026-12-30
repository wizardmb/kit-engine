package com.witerius.kit.engine.rendering

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.witerius.kit.engine.rendering.skeleton.VectorDrawing
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import kotlin.test.Test

class VectorDrawingTest {
    /** The sprite cache draws the clips of one art in several threads, and the first draw is the dangerous one. */
    @Test
    fun severalThreadsMayDrawANewDrawingAtOnce() {
        val threads = 4
        val pool = Executors.newFixedThreadPool(threads)
        try {
            repeat(300) {
                val drawing = VectorDrawing {
                    repeat(20) { i -> path("M$i 0 Q10 $i 20 20 L0 20Z", SolidColor(Color.Red), SolidColor(Color.Blue)) }
                }
                val start = CyclicBarrier(threads)
                List(threads) {
                    pool.submit {
                        val canvas = Canvas(ImageBitmap(8, 8))
                        start.await()
                        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(8f, 8f)) {
                            drawing.draw(asKitDrawScope())
                        }
                    }
                }.forEach { it.get() }
            }
        } finally {
            pool.shutdownNow()
        }
    }
}
