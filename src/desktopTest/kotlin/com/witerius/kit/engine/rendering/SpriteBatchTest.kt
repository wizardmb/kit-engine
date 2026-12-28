package com.witerius.kit.engine.rendering

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.rendering.characters.BaseCharacter
import com.witerius.kit.engine.rendering.characters.BaseCharacterSkin
import com.witerius.kit.engine.rendering.characters.BaseCharacterType
import com.witerius.kit.engine.rendering.characters.CharacterArt
import com.witerius.kit.engine.rendering.characters.drawCharacter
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

    @Test
    fun directionsSharingViewStayInOneBatch() {
        open class Art : CharacterArt {
            override fun draw(
                scope: KitDrawScope, center: Offset, sidePx: Float, direction: DirectionWay,
                frameIndex: Int, animation: CharacterAnimation, progress: Float
            ) = scope.drawCircle(Color.Red, sidePx / 2f, center)
        }

        class SingleViewArt : Art() {
            override fun viewFor(direction: DirectionWay) = DirectionWay.DOWN
        }

        class TwoViewArt : Art() {
            override fun viewFor(direction: DirectionWay) = when (direction) {
                DirectionWay.LEFT, DirectionWay.TOP_LEFT, DirectionWay.DOWN_LEFT -> DirectionWay.LEFT
                else -> DirectionWay.RIGHT
            }
        }

        class Actor(direction: DirectionWay) : BaseCharacter(WorldPosition(0f, 0f), direction, 1f) {
            override val type = object : BaseCharacterType {}
            override val skin = object : BaseCharacterSkin {}
            override val level = 1
            override val scale = 1f
        }

        fun calls(art: CharacterArt): Int {
            val batch = SpriteBatch()
            render {
                val viewport = Viewport(size, Offset.Zero, 8f)
                batch.begin()
                DirectionWay.entries.sortedBy { art.viewFor(it) }.forEach { direction ->
                    repeat(4) {
                        drawCharacter(Actor(direction), art, 0, CharacterAnimation.IDLE, 0f, viewport, batch)
                    }
                }
                batch.flush(this)
            }
            return batch.calls
        }
        assertEquals(1, calls(SingleViewArt()))
        assertEquals(2, calls(TwoViewArt()))
        assertEquals(DirectionWay.entries.size, calls(Art()))
    }
}
