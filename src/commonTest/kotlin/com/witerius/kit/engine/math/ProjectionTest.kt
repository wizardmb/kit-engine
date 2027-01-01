package com.witerius.kit.engine.math

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.witerius.kit.engine.rendering.skeleton.BodyPart
import com.witerius.kit.engine.rendering.skeleton.BodyPoint
import com.witerius.kit.engine.rendering.skeleton.BodyPose
import com.witerius.kit.engine.rendering.skeleton.BodySegment
import com.witerius.kit.engine.rendering.skeleton.BodySkeleton
import com.witerius.kit.engine.rendering.skeleton.Locomotion
import com.witerius.kit.engine.rendering.skeleton.QuadrupedMotion
import com.witerius.kit.engine.rendering.skeleton.QuadrupedPose
import com.witerius.kit.engine.rendering.skeleton.QuadrupedSkeleton
import com.witerius.kit.engine.spatial.SpatialGrid
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProjectionTest {
    private val projections = (0..7).flatMap { turn -> listOf(1f, .5f, .3f).map { Projection(turn, it) } }

    private fun assertNear(expected: Offset, actual: Offset, message: String = "") =
        assertTrue((expected - actual).getDistance() < .002f, "$message expected $expected, got $actual")

    @Test
    fun screenAndWorldAreReverse() {
        for (projection in projections) {
            val viewport = Viewport(Size(800f, 600f), Offset(12.5f, -7f), 32f, projection)
            assertNear(Offset(400f, 300f), viewport.worldToScreen(WorldPosition(12.5f, -7f)))
            for (point in listOf(Offset.Zero, Offset(799f, 3f), Offset(120f, 590f))) {
                val world = viewport.screenToWorld(point)
                assertTrue((point - viewport.worldToScreen(world)).getDistance() < .1f)
                assertTrue(world.x >= viewport.startX && world.x <= viewport.endX)
                assertTrue(world.y >= viewport.startY && world.y <= viewport.endY)
            }
        }
    }

    @Test
    fun isometricTileIsDiamondTwiceAsWideAsHigh() {
        val corners = listOf(Offset(0f, 0f), Offset(1f, 0f), Offset(1f, 1f), Offset(0f, 1f)).map(Projection.ISOMETRIC::toScreen)
        val width = corners.maxOf { it.x } - corners.minOf { it.x }
        assertEquals(width, 2f * (corners.maxOf { it.y } - corners.minOf { it.y }), .001f)
        assertEquals(0f, corners[2].x, .001f)
    }

    /** Keys move the character where they point on the screen, and it looks there too. */
    @Test
    fun directionsChosenOnScreenStayOnScreen() {
        for (projection in projections) for (step in 0..7) {
            val angle = step * PI.toFloat() / 4f
            val chosen = Offset(cos(angle), sin(angle))
            val world = projection.onGround(chosen)
            assertEquals(1f, world.getDistance(), .001f)
            assertNear(Offset(chosen.x, chosen.y * projection.squash), projection.toScreen(world))
            assertEquals(DirectionWay.of(chosen), projection.viewOf(DirectionWay.of(world)), "$projection $chosen")
        }
    }

    /** Feet move back exactly as the ground does, otherwise they would slide. */
    @Test
    fun stepsFollowSquashedGround() {
        val leg = BodyPart(BodyPoint(up = 100f, out = 20f), BodyPoint(out = 20f))
        val body = BodySkeleton(BodySegment(BodyPoint(up = 100f), legs = leg.pair()))
        for (squash in listOf(1f, .5f)) for (view in DirectionWay.entries) {
            val direction = Offset(
                if ("LEFT" in view.name) -1f else if ("RIGHT" in view.name) 1f else 0f,
                if ("TOP" in view.name) -1f else if ("DOWN" in view.name) 1f else 0f
            )
            val way = Projection(0, squash).toScreen(direction / direction.getDistance())
            assertNear(way, BodyPose(body, Locomotion.Walk(), view, 0f, 1f, squash).travel, "$view")
            assertNear(way, QuadrupedPose(QuadrupedSkeleton(), QuadrupedMotion(), view, 0f, 1f, squash).travel, "$view")
        }
    }

    /** Skipping whole cells outside a turned screen must not lose anybody. */
    @Test
    fun gridFindsExactlyWhatIsVisible() {
        val random = Random(1)
        val points = List(4000) { WorldPosition(random.nextFloat() * 200f - 100f, random.nextFloat() * 200f - 100f) }
        val grid = SpatialGrid<Int>(8f) { points[it] }
        points.indices.forEach(grid::upsert)
        for (projection in projections) for (margin in listOf(0f, 4f)) for (cell in listOf(8f, 40f)) {
            val viewport = Viewport(Size(700f, 400f), Offset(10f, 5f), cell, projection)
            val found = HashSet<Int>()
            grid.forEachIn(viewport, margin) { item, _ -> assertTrue(found.add(item)) }
            assertEquals(points.indices.filter { viewport.isVisible(points[it], margin) }.toSet(), found, "$projection")
        }
    }
}
