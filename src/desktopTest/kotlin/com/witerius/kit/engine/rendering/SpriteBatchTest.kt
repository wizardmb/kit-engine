package com.witerius.kit.engine.rendering

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.test.Test
import kotlin.test.assertEquals

class SpriteBatchTest {
    private fun render(block: DrawScope.() -> Unit): ImageBitmap {
        val target = ImageBitmap(24, 24)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(target), Size(24f, 24f), block)
        return target
    }

    @Test
    fun orderedOverlapAndTextureChangesMatchDirectDrawing() {
        val red = render {
            drawRect(Color.Red)
            drawRect(Color.Yellow, Offset.Zero, Size(5f, 7f))
        }
        val blue = render { drawRect(Color.Blue) }
        val batch = SpriteBatch()
        fun frame(enabled: Boolean) = render {
            batch.begin(enabled)
            repeat(4) { batch.draw(this, red, Offset(it.toFloat(), 0f)) }
            batch.draw(this, blue, Offset(4f, 0f))
            repeat(4) { batch.draw(this, red, Offset(8f, it.toFloat())) }
            batch.flush(this)
            batch.flush(this)
        }.toPixelMap()

        val direct = frame(false)
        assertEquals(9, batch.calls)
        val grouped = frame(true)
        assertEquals(3, batch.calls)
        for (y in 0..23) for (x in 0..23) {
            assertEquals(direct[x, y], grouped[x, y], "pixel ($x, $y)")
        }
    }

    @Test
    fun capacityAndEmptyFrame() {
        val image = render { drawRect(Color.Red) }
        val batch = SpriteBatch()
        render {
            batch.begin()
            repeat(4097) { batch.draw(this, image, Offset.Zero) }
            batch.flush(this)
            assertEquals(2, batch.calls)
            batch.begin()
            batch.flush(this)
            assertEquals(0, batch.calls)
        }
    }
}
