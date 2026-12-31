package com.witerius.kit.engine.rendering

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.witerius.kit.engine.animation.CharacterAnimation.IDLE
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.math.DirectionWay.*
import com.witerius.kit.engine.rendering.skeleton.*
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class BodyArtTest {
    private val leg = BodyPart(BodyPoint(0f, 80f, 30f), BodyPoint(0f, 50f, 60f), BodyPoint(0f, 0f, 70f))
    private val limb = BodyPart(BodyPoint(0f, 90f, 30f), BodyPoint(0f, 90f, 90f))
    private val head = BodyPart(BodyPoint(40f, 130f))
    private val tail = BodyPart(BodyPoint(-30f, 90f), BodyPoint(-80f, 100f))

    private val beetle = BodySkeleton(List(3) { BodySegment(BodyPoint(70f - 70f * it, 90f), legs = leg.pair()) })
    private val everything = BodySkeleton(
        BodySegment(
            BodyPoint(up = 90f), leg.pair() + leg.pair(), limb.pair() + limb.pair(), limb.pair() + limb.pair(),
            List(4) { tail }, List(4) { head }
        )
    )
    private val snake = BodySkeleton(segments = List(10) { BodySegment(BodyPoint(90f - 20f * it, 20f)) }, tilt = .6f)

    private val moves = listOf(
        Locomotion.Walk(), Locomotion.Walk(rowDelay = .1f, contact = .7f), Locomotion.Crawl(hump = 20f),
        Locomotion.Fly(), Locomotion.Fly(restAltitude = 0f), Locomotion.Jump(), Locomotion.Roll(90f), Locomotion.Vault(), Locomotion.Vault(crouch = .25f, flight = .45f, reach = 25f)
    )

    private fun assertNear(expected: Offset, actual: Offset, message: String) =
        assertTrue((expected - actual).getDistance() < .05f, "$message: expected $expected, got $actual")

    private fun BodyPose.points() =
        segments.flatMap { s -> listOf(s.center) + (s.legs + s.arms + s.wings + s.tails + s.heads).flatMap { it.points } }

    @Test
    fun segmentTakesFourPartsOfEveryKindAndExplainsTheLimit() {
        assertEquals(20, everything.segments.single().run { listOf(legs, arms, wings, tails, heads).sumOf { it.size } })
        val five = List(5) { leg }
        val middle = BodyPoint(up = 90f)
        val errors = mapOf<String, () -> Unit>(
            "legs" to { BodySegment(middle, legs = five) }, "arms" to { BodySegment(middle, arms = five) },
            "wings" to { BodySegment(middle, wings = five) }, "tails" to { BodySegment(middle, tails = five) },
            "heads" to { BodySegment(middle, heads = five) }
        )
        for ([name, create] in errors) {
            val message = assertFailsWith<IllegalArgumentException> { create() }.message
            assertEquals("A segment can have at most 4 $name, not 5. Move the rest to another segment", message)
        }
        assertFailsWith<IllegalArgumentException> { BodySkeleton() }
    }

    @Test
    fun feetDoNotSlideAndSixLegsStepByThree() {
        val walk = Locomotion.Walk()
        for (view in DirectionWay.entries) {
            fun at(progress: Float) = BodyPose(beetle, walk, view, progress, 1f)
            val before = at(.1f)
            val after = at(.2f)
            val way = before.travel * (walk.cycleLength * .1f)
            val still = before.segments.zip(after.segments).flatMap { [a, b] -> a.legs.zip(b.legs) }
                .filter { [a, b] -> (a.tip - way - b.tip).getDistance() < .05f }.map { it.first }
            assertEquals(listOf(0 to 1, 1 to -1, 2 to 1), still.map { it.segment.index to it.side }, "$view")
        }
    }

    @Test
    fun crawlingBodyFollowsOneTrack() {
        val crawl = Locomotion.Crawl(waveLength = 200f, hump = 15f)
        for ([view, length] in mapOf(LEFT to 20f, RIGHT to 20f, TOP to 12f, DOWN to 12f)) {
            val step = length / crawl.cycleLength
            fun track(progress: Float, index: Int) = BodyPose(snake, crawl, view, progress, 1f)
                .let { it.segments[index].center + it.travel * (crawl.cycleLength * progress) }
            for (index in 0..8) assertNear(track(.3f, index), track(.3f + step, index + 1), "$view $index")
        }
    }

    @Test
    fun jumpingCharacterStandsStillOnTheGround() {
        val jump = Locomotion.Jump(contact = .4f)
        for (view in DirectionWay.entries) {
            fun foot(progress: Float) = BodyPose(everything, jump, view, progress, 1f)
                .let { it.segments[0].legs[0].tip + it.travel * (jump.cycleLength * progress) }
            assertNear(foot(.02f), foot(.38f), "$view")
            assertEquals(0f, BodyPose(everything, jump, view, .2f, 1f).altitude)
            assertEquals(jump.height, BodyPose(everything, jump, view, .7f, 1f).altitude, .01f)
        }
    }

    @Test
    fun vaultingBodyFliesPastPlantedLegsAndThenStands() {
        for (backward in listOf(false, true)) for (view in DirectionWay.entries) {
            val vault = Locomotion.Vault(distance = 80f, backward = backward)
            fun at(progress: Float) = BodyPose(beetle, vault, view, progress, 1f)
            // Where the leg is on the ground when the character itself moves by wayAt.
            fun foot(progress: Float) = at(progress).let { it.segments[0].legs[0].tip + it.travel * (80f * vault.wayAt(progress)) }
            for (progress in listOf(.05f, .2f, .4f, .6f)) assertNear(foot(0f), foot(progress), "$view $progress planted")
            assertNear(foot(0f) + at(0f).travel * 80f, foot(.9999f), "$view caught up")
            assertEquals(0f, at(.1f).altitude)
            assertTrue(at(.45f).altitude > vault.height * .9f)
            assertEquals(0f, at(.7f).altitude, .01f)
        }
        val reaching = Locomotion.Vault(distance = 80f, crouch = .25f, flight = .45f, reach = 30f)
        fun foot(progress: Float) = BodyPose(beetle, reaching, LEFT, progress, 1f)
            .let { it.segments[0].legs[0].tip + it.travel * (80f * reaching.wayAt(progress)) }
        assertNear(foot(0f) + Offset(-30f, 0f), foot(.25f), "reached ahead")
        assertNear(foot(.25f), foot(.7f), "planted")
        assertNear(foot(0f) + Offset(-80f, 0f), foot(.9999f), "caught up")
        assertFailsWith<IllegalArgumentException> { Locomotion.Vault(distance = 50f, reach = 60f) }
        val back = BodyPose(beetle, Locomotion.Vault(backward = true), DOWN, 0f, 1f)
        assertEquals(-1f, back.travel.y)
        assertFailsWith<IllegalArgumentException> { Locomotion.Vault(crouch = .5f, flight = .5f) }
        assertFailsWith<IllegalArgumentException> { OnlyBody(snake, Locomotion.Vault()) }
    }

    @Test
    fun rollingBodyTurnsForwardAsAWhole() {
        val ball = BodySkeleton(BodySegment(BodyPoint(up = 90f)))
        for (view in DirectionWay.entries) {
            fun at(progress: Float) = BodyPose(ball, Locomotion.Roll(90f), view, progress, 1f)
            assertNear(at(0f).segments[0].center, at(.4f).segments[0].center, "$view center")
            // The top goes to the front, then to the bottom.
            assertNear(at(0f).offset(BodyPoint(forward = 1f)), at(.25f).offset(BodyPoint(up = 1f)), "$view front")
            assertNear(Offset(0f, 1f), at(.5f).offset(BodyPoint(up = 1f)), "$view bottom")
        }
    }

    @Test
    fun everyLocomotionIsASmoothLoopAtRestAndOnTheMove() {
        for (move in moves) for (view in listOf(DOWN, LEFT, TOP_RIGHT)) for (walk in listOf(0f, 1f)) {
            fun at(progress: Float) = BodyPose(everything, move, view, progress, walk).points()
            var previous = at(0f)
            for (step in 1..200) {
                val next = at(step / 200f)
                val jump = previous.zip(next).maxOf { [a, b] -> (a - b).getDistance() }
                assertTrue(jump < 12f, "${move::class.simpleName} $view walk=$walk jumps by $jump at $step")
                previous = next
            }
            at(0f).zip(previous).forEach { [a, b] -> assertNear(a, b, "${move::class.simpleName} does not loop") }
        }
    }

    @Test
    fun rightViewsMirrorTheLeftOnes() {
        // A crawling body is bent, and a mirrored bend is another moment of the wave.
        for (move in moves.filter { it !is Locomotion.Crawl }) for (view in listOf(LEFT, TOP_LEFT, DOWN_LEFT)) {
            val left = BodyPose(beetle, move, view, .3f, 0f).segments
            val right = BodyPose(beetle, move, view.mirrored, .3f, 0f).segments
            for ([a, b] in left.zip(right)) for (side in listOf(1, -1)) {
                val one = a.legs.single { it.side == side }.tip
                val other = b.legs.single { it.side == -side }.tip
                assertTrue(abs(one.x + other.x - beetle.side) < .05f && abs(one.y - other.y) < .05f, "$view $side")
            }
        }
    }

    @Test
    fun nearPiecesAreDrawnLater() {
        val body = BodySkeleton(
            BodySegment(BodyPoint(60f, 90f), legs = leg.pair(), heads = listOf(head)),
            BodySegment(BodyPoint(-60f, 90f), legs = leg.pair(), tails = listOf(tail))
        )
        for (view in DirectionWay.entries) {
            val pose = BodyPose(body, Locomotion.Walk(), view, 0f, 0f)
            val order = pose.drawOrder
            val [front, rear] = pose.segments
            assertEquals(8, order.size, "$view")
            if (view != LEFT && view != RIGHT) {
                assertEquals(pose.isBack, order.indexOf(rear) > order.indexOf(front), "$view segments")
                assertEquals(pose.isBack, order.indexOf(rear.tails[0]) > order.indexOf(front.heads[0]), "$view ends")
            }
            if (pose.turn != 0f) for (segment in pose.segments) for (leg in segment.legs) {
                assertEquals(leg.side * pose.turn > 0f, order.indexOf(leg) > order.indexOf(segment), "$view leg")
            }
        }
    }

    @Test
    fun movesAreCountedFromTheStandingBody() {
        val fly = Locomotion.Fly(altitude = 100f, flap = 20f, bob = 0f, flaps = 2, trail = 1f, restTrail = 0f)
        fun at(view: DirectionWay, progress: Float, walk: Float) =
            BodyPose(everything, fly, view, progress, walk).segments.single()
        for (view in DirectionWay.entries) {
            // At the start of the cycle the wings are level and the hovering body is lifted as a whole.
            val start = at(view, 0f, 0f)
            assertNear(Offset(0f, -100f), start.move, "$view body")
            for (part in start.legs + start.wings.take(2)) {
                for (move in part.moves) assertNear(Offset(0f, -100f), move, "$view ${part.kind}")
            }
            // Two flaps in one cycle. The peaks differ a little because the whole wing also sways once per cycle.
            fun wing(progress: Float) = at(view, progress, 1f).wings[0].tip
            assertTrue((wing(.125f) - wing(.375f)).getDistance() > 10f, "$view flap")
            assertTrue((wing(.125f) - wing(.625f)).getDistance() < 6f, "$view second flap")
            // The feet hang back only on the way.
            assertTrue(at(view, 0f, 1f).legs[0].let { (it.moves.last() - it.moves.first()).getDistance() } > 5f, "$view leg")
        }
        assertFailsWith<IllegalArgumentException> { Locomotion.Fly(flaps = 0) }
    }

    @Test
    fun layersGoBeforeDistance() {
        val drawn = mutableListOf<String>()
        val body = BodySkeleton(BodySegment(BodyPoint(up = 90f), wings = limb.pair(), heads = listOf(head)))
        val art = object : BodyArt(body, Locomotion.Fly()) {
            override fun layerOf(pose: BodyPose, piece: BodyPose.Piece) =
                if (piece is BodyPose.Part && piece.kind == BodyPose.PartKind.HEAD) -1 else 0
            override fun KitDrawScope.drawSegment(pose: BodyPose, segment: BodyPose.Segment) { drawn += "body" }
            override fun KitDrawScope.drawWing(pose: BodyPose, wing: BodyPose.Part) { drawn += "wing" }
            override fun KitDrawScope.drawHead(pose: BodyPose, head: BodyPose.Part) { drawn += "head" }
        }
        art.drawOnce()
        assertEquals("head", drawn.first())
        assertEquals(setOf("body", "wing"), drawn.drop(1).toSet())
    }

    private open class OnlyBody(skeleton: BodySkeleton, move: Locomotion) : BodyArt(skeleton, move) {
        var drawn = 0
        override fun KitDrawScope.drawSegment(pose: BodyPose, segment: BodyPose.Segment) {
            drawn++
        }
    }

    private fun BodyArt.drawOnce() =
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(ImageBitmap(8, 8)), Size(8f, 8f)) {
            draw(asKitDrawScope(), center, 8f, DOWN, 0, IDLE, 0f)
        }

    @Test
    fun bareSegmentsAreEnoughAndUndrawnPartsAreReported() {
        val art = OnlyBody(snake, Locomotion.Crawl())
        art.drawOnce()
        assertEquals(10, art.drawn)
        assertTrue("LEG" in assertFailsWith<IllegalStateException> { OnlyBody(beetle, Locomotion.Walk()).drawOnce() }.message!!)
        assertFailsWith<IllegalArgumentException> { OnlyBody(snake, Locomotion.Walk()) }
    }
}
