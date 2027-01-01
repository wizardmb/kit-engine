package com.witerius.kit.engine.rendering

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import com.witerius.kit.engine.rendering.characters.LEFT_VIEWS
import com.witerius.kit.engine.rendering.characters.toAtlasArt
import com.witerius.kit.engine.rendering.skeleton.*
import kotlinx.coroutines.Dispatchers
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class HumanoidArtTest {
    private fun render(width: Int, height: Int = width, block: DrawScope.() -> Unit): ImageBitmap {
        val target = ImageBitmap(width, height)
        val size = Size(width.toFloat(), height.toFloat())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(target), size, block)
        return target
    }

    private fun assertNear(expected: Offset, actual: Offset, message: String = "") =
        assertTrue((expected - actual).getDistance() < .01f, "$message: expected $expected, got $actual")

    private fun pose(
        view: DirectionWay, animation: CharacterAnimation, progress: Float, motion: HumanoidMotion = HumanoidMotion()
    ) = HumanoidPose(HumanoidSkeleton(), motion, view, animation, progress)

    /** Solid parts of different colors. Moss on one foot makes the sides differ. */
    private class Puppet : HumanoidArt() {
        private val limb = VectorDrawing { path("M-6 0L106 0L106 12L-6 12Z", SolidColor(Color.Red)) }
        private val foot = VectorDrawing { path("M-40 0L10 0L10 20L-40 20Z", SolidColor(Color.Blue)) }
        private val moss = VectorDrawing { circle(-30f, 10f, 8f, SolidColor(Color.Green)) }
        private val body = VectorDrawing { oval(0f, -60f, 60f, 90f, SolidColor(Color.Gray)) }
        private val face = VectorDrawing { circle(-10f, 0f, 40f, SolidColor(Color.Yellow)) }
        private val length = Offset(100f, 0f)

        override fun KitDrawScope.drawGround(pose: HumanoidPose) =
            drawRect(Color.White, Offset(0f, 465f), Size(512f, 47f))

        override fun KitDrawScope.drawLeg(pose: HumanoidPose, side: HumanoidPose.Side) {
            stretched(Offset.Zero, length, side.hip, side.knee) { draw(limb) }
            stretched(Offset.Zero, length, side.knee, side.ankle) { draw(limb) }
            pinned(Offset.Zero, side.ankle, side.footRotation, side.footFlip) {
                draw(foot)
                if (side.mirrored) draw(moss)
            }
        }

        override fun KitDrawScope.drawArm(pose: HumanoidPose, side: HumanoidPose.Side) {
            stretched(Offset.Zero, length, side.shoulder, side.elbow) { draw(limb) }
            stretched(Offset.Zero, length, side.elbow, side.hand) { draw(limb) }
        }

        override fun KitDrawScope.drawTorso(pose: HumanoidPose) = pinned(Offset.Zero, pose.pelvis) { draw(body) }
        override fun KitDrawScope.drawHead(pose: HumanoidPose) = pinned(Offset.Zero, pose.head) { draw(face) }
    }

    @Test
    fun stretchedPutsBothJointsInPlace() {
        // Records where the points of the drawing land by drawing a dot at each of them.
        val from = Offset(20f, 10f)
        val to = Offset(35f, 40f)
        val start = Offset(60f, 70f)
        val end = Offset(20f, 80f)
        for (point in listOf(from to start, to to end)) {
            val pixels = render(100) {
                asKitDrawScope().stretched(from, to, start, end) { drawCircle(Color.Red, 3f, point.first) }
            }.toPixelMap()
            assertEquals(Color.Red, pixels[point.second.x.toInt(), point.second.y.toInt()])
        }
    }

    @Test
    fun fadeAppliesToOverlappingShapesOnce() {
        val pixels = render(10) {
            asKitDrawScope().fade(.5f, Rect(0f, 0f, 10f, 10f)) {
                repeat(3) { drawRect(Color.Red, Offset.Zero, Size(10f, 10f)) }
            }
            drawRect(Color.Blue, Offset.Zero, Size(2f, 2f))
        }.toPixelMap()
        assertEquals(.5f, pixels[5, 5].alpha, .01f)
        assertEquals(Color.Blue, pixels[0, 0])
    }

    @Test
    fun restingPoseMatchesTheSkeleton() {
        val skeleton = HumanoidSkeleton()
        val still = HumanoidMotion(0f, 0f, 0f, 0f, 0f)
        for (animation in CharacterAnimation.entries) for (step in 0..7) {
            val pose = pose(DOWN, animation, step / 8f, still)
            for (side in listOf(pose.left, pose.right)) {
                assertNear(skeleton.shoulder, side.shoulder, "shoulder")
                assertNear(skeleton.elbow, side.elbow, "elbow")
                assertNear(skeleton.hand, side.hand, "hand")
                assertNear(skeleton.hip, side.hip, "hip")
                assertNear(skeleton.ankle, side.ankle, "ankle")
            }
            assertNear(skeleton.pelvis, pose.pelvis, "pelvis")
        }
        assertNear(skeleton.knee, pose(DOWN, IDLE, 0f, still).left.knee, "knee")
    }

    @Test
    fun walkIsASmoothLoopWithAlternatingLegs() {
        for (view in LEFT_VIEWS) {
            // The second half of the front view walk is the first one mirrored.
            if (view == DOWN || view == TOP) for (step in 0..7) {
                val now = pose(view, WALK, step / 8f)
                val later = pose(view, WALK, step / 8f + .5f)
                assertNear(now.left.ankle, later.right.ankle, "$view $step ankle")
                assertNear(now.left.knee, later.right.knee, "$view $step knee")
            }
            var previous = pose(view, WALK, 0f)
            for (step in 1..200) {
                val next = pose(view, WALK, step / 200f)
                for ([a, b] in listOf(previous.left to next.left, previous.right to next.right)) {
                    val moves = listOf(a.hand to b.hand, a.knee to b.knee, a.ankle to b.ankle, a.elbow to b.elbow)
                    assertTrue(moves.all { (it.first - it.second).getDistance() < 4f }, "$view jumps at $step")
                }
                previous = next
            }
            assertNear(pose(view, WALK, 0f).left.ankle, previous.left.ankle, "$view does not loop")
        }
    }

    @Test
    fun movementScalesWithTheCharacter() {
        val big = HumanoidSkeleton()
        fun Offset.half() = this / 2f
        val small = HumanoidSkeleton(
            big.side / 2f, big.shoulder.half(), big.elbow.half(), big.hand.half(), big.hip.half(), big.knee.half(),
            big.ankle.half(), big.pelvis.half(), big.head.half(), big.headForward / 2f
        )
        for (view in LEFT_VIEWS) for (animation in CharacterAnimation.entries) for (step in 0..7) {
            val a = HumanoidPose(big, HumanoidMotion(), view, animation, step / 8f)
            val b = HumanoidPose(small, HumanoidMotion(), view, animation, step / 8f)
            assertNear(a.head.half(), b.head, "head")
            for ([x, y] in listOf(a.left to b.left, a.right to b.right)) {
                assertNear(x.hand.half(), y.hand, "hand")
                assertNear(x.knee.half(), y.knee, "knee")
                assertNear(x.ankle.half(), y.ankle, "ankle")
            }
        }
    }

    @Test
    fun rightViewsMirrorLeftOnes() {
        val art = Puppet()
        fun picture(direction: DirectionWay) = render(128) {
            art.draw(asKitDrawScope(), center, 128f, direction, 0, WALK, .3f)
        }.toPixelMap()
        for (view in listOf(LEFT, TOP_LEFT, DOWN_LEFT)) {
            val left = picture(view)
            val right = picture(view.mirrored)
            var different = 0
            for (y in 0..127) for (x in 0..127) {
                val a = left[x, y].compositeOver(Color.Black)
                val b = right[127 - x, y].compositeOver(Color.Black)
                if (abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue) > .2f) different++
            }
            // Smoothed edges may differ slightly.
            assertTrue(different < 10, "$view: $different pixels differ")
        }
        assertFailsWith<IllegalArgumentException> { pose(RIGHT, IDLE, 0f) }
    }

    @Test
    fun feetPointWhereTheTurnedBodyGoes() {
        for (view in LEFT_VIEWS) for (animation in CharacterAnimation.entries) for (step in 0..7) {
            val pose = pose(view, animation, step / 8f)
            // 1 when the foot points to the left of the finished picture.
            val left = pose.left.footFlip
            val right = -pose.right.footFlip
            val expected = when (view) {
                DOWN -> 1f to -1f
                TOP -> -1f to 1f
                else -> 1f to 1f
            }
            assertEquals(expected, left to right, "$view $animation $step")
        }
    }

    @Test
    fun groundStaysStillUnderTheFeet() {
        var covered = false
        for (view in LEFT_VIEWS) for (step in 0..7) {
            val pixels = render(512) {
                Puppet().draw(asKitDrawScope(), center, 512f, view, 0, WALK, step / 8f)
            }.toPixelMap()
            for (x in listOf(2, 40, 470, 509)) assertEquals(Color.White, pixels[x, 500], "$view $step")
            if ((0..511).any { pixels[it, 472] == Color.Blue }) covered = true
        }
        assertTrue(covered, "A foot must be drawn over the ground")
    }

    @Test
    fun atlasHoldsEveryPose() {
        val cache = SpriteCache(dispatcher = Dispatchers.Unconfined)
        val puppet = Puppet()
        val atlas = puppet.toAtlasArt(cellSize = 128, cache = cache)
        fun frame(direction: DirectionWay, animation: CharacterAnimation, step: Int) = render(128) {
            cache.beginFrame()
            atlas.draw(asKitDrawScope(), center, 128f, direction, 0, animation, (step + .5f) / 8f)
        }
        for (animation in CharacterAnimation.entries) {
            // Every view loads when it is first seen.
            for (direction in DirectionWay.entries) repeat(12) { frame(direction, animation, 0) }
            for (direction in DirectionWay.entries) for (step in listOf(0, 3, 6)) {
                val cached = frame(direction, animation, step).toPixelMap()
                val direct = render(128) {
                    puppet.draw(asKitDrawScope(), center, 128f, direction, 0, animation, step / 8f)
                }.toPixelMap()
                var different = 0
                for (y in 0..127) for (x in 0..127) if (abs(cached[x, y].alpha - direct[x, y].alpha) > .1f) different++
                assertTrue(different < 10, "$direction $animation $step: $different pixels differ")
            }
        }
    }
}
