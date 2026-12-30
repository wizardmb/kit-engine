package com.witerius.kit.engine.rendering

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.witerius.kit.engine.animation.CharacterAnimation.IDLE
import com.witerius.kit.engine.animation.CharacterAnimation.WALK
import com.witerius.kit.engine.mascot.KitArt
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.math.DirectionWay.*
import com.witerius.kit.engine.rendering.skeleton.QuadrupedMotion
import com.witerius.kit.engine.rendering.skeleton.QuadrupedPose
import com.witerius.kit.engine.rendering.skeleton.QuadrupedSkeleton
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class QuadrupedArtTest {
    private val skeleton = QuadrupedSkeleton()
    private val motion = QuadrupedMotion()

    private fun pose(view: DirectionWay, progress: Float, walk: Float = 1f) =
        QuadrupedPose(skeleton, motion, view, progress, walk)

    private fun QuadrupedPose.leg(isFront: Boolean, isLeft: Boolean) =
        legs.single { it.isFront == isFront && it.isLeft == isLeft }

    private fun assertNear(expected: Offset, actual: Offset, message: String) =
        assertTrue((expected - actual).getDistance() < .05f, "$message: expected $expected, got $actual")

    private val ways = mapOf(
        LEFT to Offset(-1f, 0f), RIGHT to Offset(1f, 0f), TOP to Offset(0f, -1f), DOWN to Offset(0f, 1f),
        TOP_LEFT to Offset(-.7071f, -.7071f), TOP_RIGHT to Offset(.7071f, -.7071f),
        DOWN_LEFT to Offset(-.7071f, .7071f), DOWN_RIGHT to Offset(.7071f, .7071f)
    )

    @Test
    fun pawsOnTheGroundDoNotSlideInAnyDirection() {
        val part = .05f
        for ((view, way) in ways) for (isFront in listOf(true, false)) for (isLeft in listOf(true, false)) {
            // Diagonal legs step together, the other two half a cycle later.
            val start = if (isFront == isLeft) .1f else .6f
            val before = pose(view, start).leg(isFront, isLeft)
            val after = pose(view, start + part).leg(isFront, isLeft)
            assertEquals(0f, before.lift)
            // The body goes forward, so relative to it the paw goes back by the same distance.
            assertNear(before.paw - way * (motion.cycleLength * part), after.paw, "$view front=$isFront left=$isLeft")
        }
    }

    @Test
    fun pawsOfAHeavyWalkLandOneByOneAndDoNotSlide() {
        val heavy = QuadrupedMotion(contact = .68f, hindDelay = .25f)
        fun legs(view: DirectionWay, progress: Float) = QuadrupedPose(skeleton, heavy, view, progress, 1f).legs
        // The hind paw of a side lands first, then the front one.
        val landing = mapOf((true to true) to 0f, (false to false) to .25f, (true to false) to .5f, (false to true) to .75f)
        for ((view, way) in ways) {
            for ((leg, start) in landing) {
                fun at(progress: Float) = legs(view, progress).single { (it.isFront to it.isLeft) == leg }
                assertTrue(at(start - .05f).lift > 0f, "$view $leg lands too early")
                val before = at(start + .05f)
                val after = at(start + .15f)
                assertEquals(0f, before.lift, "$view $leg lands too late")
                assertNear(before.paw - way * (heavy.cycleLength * .1f), after.paw, "$view $leg")
                assertNear(before.pawMove - after.pawMove, before.paw - after.paw, "$view $leg move")
            }
            for (step in 0..99) assertTrue(legs(view, step / 100f).count { it.lift == 0f } >= 2, "$view falls at $step")
        }
    }

    @Test
    fun walkIsASmoothLoop() {
        for (view in DirectionWay.entries) {
            var previous = pose(view, 0f)
            for (step in 1..200) {
                val next = pose(view, step / 200f)
                for (front in listOf(true, false)) for (left in listOf(true, false)) {
                    val move = next.leg(front, left).paw - previous.leg(front, left).paw
                    assertTrue(move.getDistance() < 5f, "$view jumps at $step: $move")
                }
                assertTrue((next.head - previous.head).getDistance() < 1f)
                previous = next
            }
            assertNear(pose(view, 0f).leg(true, true).paw, previous.leg(true, true).paw, "$view does not loop")
        }
    }

    @Test
    fun standingCharacterDoesNotDependOnThePhase() {
        for (view in DirectionWay.entries) for (step in 0..7) {
            val pose = pose(view, step / 8f, walk = 0f)
            for (leg in pose.legs) {
                val joints = if (leg.isFront) skeleton.frontLeg else skeleton.hindLeg
                assertNear(pose.place(joints.paw, leg.isLeft), leg.paw, "$view paw")
                assertNear(pose.place(joints.knee, leg.isLeft), leg.knee, "$view knee")
            }
            assertNear(pose.place(skeleton.head), pose.head, "$view head")
        }
    }

    @Test
    fun bodyAndPawsPointWhereTheCharacterGoes() {
        for ((view, way) in ways) {
            val pose = pose(view, 0f, walk = 0f)
            assertNear(way, pose.travel, "$view travel")
            fun Offset.along() = x * way.x + y * way.y
            val body = (pose.place(QuadrupedSkeleton.Joint(50f, 0f)) - pose.place(QuadrupedSkeleton.Joint(-50f, 0f)))
            assertTrue(body.along() > 0f, "$view: the body looks back")
            for (leg in pose.legs) if (way.x != 0f) assertEquals(way.x < 0f, leg.pawFlip > 0f, "$view paw")
            assertEquals(2, pose.legs.count { it.isNear }, "$view near legs")
        }
    }

    private fun picture(draw: (KitDrawScope, Offset, Float) -> Unit): IntArray {
        val target = ImageBitmap(128, 128)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(target), Size(128f, 128f)) {
            draw(asKitDrawScope(), center, 128f)
        }
        return target.toPixelMap().buffer
    }

    @Test
    fun transitionStartsAtIdleAndEndsAtWalk() {
        for (view in DirectionWay.entries) {
            fun moment(weight: Float) = picture { scope, center, side ->
                KitArt.drawTransition(scope, center, side, view, WALK, .3f, weight)
            }
            assertContentEquals(picture { s, c, side -> KitArt.draw(s, c, side, view, 0, IDLE, 0f) }, moment(0f), "$view")
            assertContentEquals(picture { s, c, side -> KitArt.draw(s, c, side, view, 0, WALK, .3f) }, moment(1f), "$view")
        }
    }
}
