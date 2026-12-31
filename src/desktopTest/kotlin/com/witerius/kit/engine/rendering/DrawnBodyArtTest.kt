package com.witerius.kit.engine.rendering

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.animation.CharacterAnimation.IDLE
import com.witerius.kit.engine.animation.CharacterAnimation.WALK
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.math.DirectionWay.*
import com.witerius.kit.engine.rendering.skeleton.*
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DrawnBodyArtTest {
    /** The left leg is red, the right one is blue. */
    private class Art(move: Locomotion, private val hideRight: Boolean = false) : DrawnBodyArt(SKELETON, move) {
        override val shadow = VectorDrawing { oval(0f, 0f, 90f, 20f, SolidColor(Color.Black)) }

        private val view = DrawnView(
            DrawnSegment(
                body = DrawnPart(1, listOf(Offset(256f, 280f)), tip = VectorDrawing { circle(256f, 280f, 30f, GREEN) }),
                legs = listOf(leg(356f, RED), if (hideRight) null else leg(156f, BLUE)),
                wings = listOf(wing(396f, -30f..10f), wing(116f, 30f..-10f))
            )
        )

        override fun viewOf(direction: DirectionWay): DrawnView {
            assertTrue(direction in listOf(DOWN, DOWN_LEFT, LEFT, TOP_LEFT, TOP), "$direction is not a drawn view")
            return view
        }

        private fun leg(x: Float, color: SolidColor) = DrawnPart(
            2, listOf(Offset(256f, 300f), Offset(x, 390f)),
            bones = listOf(VectorDrawing { path("M256 300L$x 390", line = color, width = 20f) })
        )

        private fun wing(x: Float, swing: ClosedFloatingPointRange<Float>) = DrawnPart(
            0, listOf(Offset(256f, 260f), Offset(x, 260f)),
            bones = listOf(VectorDrawing { path("M256 260L$x 260", line = WHITE, width = 16f) }), swing = swing
        )
    }

    @Test
    fun picturesAtRestStayAsDrawn() {
        val pixels = Art(Locomotion.Walk()).picture(DOWN, IDLE, 0f)
        assertEquals(Color.Green, pixels.at(256f, 270f))
        assertEquals(Color.Red, pixels.at(306f, 345f))
        assertEquals(Color.Blue, pixels.at(206f, 345f))
        val hidden = Art(Locomotion.Walk(), hideRight = true).picture(DOWN, IDLE, 0f)
        assertEquals(Color.Red, hidden.at(306f, 345f))
        assertEquals(0f, hidden.at(206f, 345f).alpha)
    }

    @Test
    fun rightViewsMirrorTheLeftOnes() {
        // The other side steps half a cycle later, and the wings must be in the same phase.
        val art = Art(Locomotion.Walk(bounce = 0f))
        for (view in listOf(LEFT, DOWN_LEFT, TOP_LEFT)) {
            assertMirrored(art.picture(view, IDLE, 0f), art.picture(view.mirrored, IDLE, 0f), "$view at rest")
        }
        val vault = Art(Locomotion.Vault(backward = true, crouch = .25f, flight = .45f, reach = 25f))
        for (view in listOf(LEFT, DOWN_LEFT, TOP_LEFT)) for (progress in listOf(.2f, .5f, .8f)) {
            assertMirrored(
                vault.picture(view, WALK, progress), vault.picture(view.mirrored, WALK, progress), "$view $progress"
            )
        }
    }

    @Test
    fun wingsSwingBetweenTheirAngles() {
        val art = Art(Locomotion.Fly(altitude = 0f, flap = 0f, bob = 0f, flaps = 2))
        // At -30° the left wing, which is on the right, points up. In the middle of a flap it points down.
        assertEquals(Color.White, art.picture(DOWN, WALK, 0f).at(256f + 100f * .866f, 260f - 100f * .5f))
        assertEquals(Color.White, art.picture(DOWN, WALK, .25f).at(256f + 100f * .985f, 260f + 100f * .174f))
        assertEquals(Color.White, art.picture(DOWN, WALK, .5f).at(256f - 100f * .866f, 260f - 100f * .5f))
    }

    @Test
    fun wrongPartsAreExplained() {
        val bone = VectorDrawing { circle(0f, 0f, 1f, GREEN) }
        assertFailsWith<IllegalArgumentException> { DrawnPart(0, listOf(Offset.Zero), bones = listOf(bone)) }
        assertFailsWith<IllegalArgumentException> { Art(Locomotion.Roll(50f)) }
    }

    private fun assertMirrored(left: PixelMap, right: PixelMap, message: String) {
        var different = 0
        for (y in 0 until SIDE) for (x in 0 until SIDE) {
            val a = left[x, y]
            val b = right[SIDE - 1 - x, y]
            if (maxOf(abs(a.red - b.red), abs(a.blue - b.blue), abs(a.alpha - b.alpha)) > .2f) different++
        }
        assertTrue(different < 20, "$message: $different pixels differ")
    }

    private fun DrawnBodyArt.picture(view: DirectionWay, animation: CharacterAnimation, progress: Float): PixelMap {
        val image = ImageBitmap(SIDE, SIDE)
        val size = SIDE.toFloat()
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(size, size)) {
            draw(asKitDrawScope(), center, size, view, 0, animation, progress)
        }
        return image.toPixelMap()
    }

    /** The color at a place of the drawing. */
    private fun PixelMap.at(x: Float, y: Float) = this[(x * SIDE / 512f).toInt(), (y * SIDE / 512f).toInt()]

    private companion object {
        const val SIDE = 256
        val RED = SolidColor(Color.Red)
        val GREEN = SolidColor(Color.Green)
        val BLUE = SolidColor(Color.Blue)
        val WHITE = SolidColor(Color.White)

        val SKELETON = BodySkeleton(
            BodySegment(
                BodyPoint(up = 120f),
                legs = BodyPart(BodyPoint(0f, 100f, 0f), BodyPoint(0f, 10f, 100f)).pair(),
                wings = BodyPart(BodyPoint(0f, 140f, 0f), BodyPoint(0f, 140f, 140f)).pair()
            )
        ).let { BodySkeleton(it.segments, groundY = 400f, wingFold = 0f) }
    }
}
