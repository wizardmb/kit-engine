package com.witerius.kit.sample

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import com.witerius.kit.engine.rendering.KitDrawScope
import com.witerius.kit.engine.rendering.skeleton.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Simple KiTs of very different shapes on one skeleton, [BodySkeleton]. They show what it can do and are not final art.
 * Each one is a list of segments with parts, a [Locomotion] and a few functions that draw a piece at its joints.
 */

/** No limbs at all: one segment that rolls. */
internal class BallKitArt(override val fur: Color = VIOLET, override val earColors: List<Color> = listOf(BLUE, AMBER)) : SegmentedKitArt(
    BodySkeleton(BodySegment(BodyPoint(up = RADIUS))),
    Locomotion.Roll(RADIUS),
    shadowWidth = 80f
) {
    override fun KitDrawScope.drawSegment(pose: BodyPose, segment: BodyPose.Segment) {
        // The ears and the face are places on the ball, so they roll with it.
        catHead(pose, segment.center, RADIUS)
    }

    private companion object {
        const val RADIUS = 105f
    }
}

/** Many segments and no limbs. */
internal class SnakeKitArt : SegmentedKitArt(
    BodySkeleton(
        List(COUNT) { i ->
            BodySegment(
                BodyPoint(forward = 150f - 19f * i, up = radius(i)),
                heads = if (i == 0) listOf(BodyPart(BodyPoint(0f, 34f), BodyPoint(26f, 74f))) else emptyList()
            )
        },
        groundY = 330f,
        tilt = .62f
    ),
    Locomotion.Crawl(waveLength = 210f, sway = 34f),
    shadowWidth = 0f
) {
    override fun KitDrawScope.drawGround(pose: BodyPose) {
        for (segment in pose.segments) shadow(segment.center + Offset(0f, radius(segment.index)), radius(segment.index))
    }

    override fun KitDrawScope.drawSegment(pose: BodyPose, segment: BodyPose.Segment) =
        ball(segment.center, radius(segment.index), shade(segment.index / (COUNT - 1f)))

    override fun KitDrawScope.drawHead(pose: BodyPose, head: BodyPose.Part) {
        limb(head.points, 40f, shade(0f))
        catHead(pose, head.tip, 46f)
    }

    private companion object {
        const val COUNT = 17
        fun radius(index: Int) = 30f - 1.1f * index
    }
}

/** Three segments, a pair of legs on each. */
internal class SixLeggedKitArt : SegmentedKitArt(
    BodySkeleton(
        List(3) { i ->
            BodySegment(
                BodyPoint(forward = 78f - 78f * i, up = 92f),
                legs = BodyPart(BodyPoint(0f, 86f, 30f), BodyPoint(6f, 84f, 74f), BodyPoint(0f, 0f, 88f)).pair(),
                tails = if (i == 2) listOf(BodyPart(BodyPoint(-34f, 104f), BodyPoint(-70f, 140f), BodyPoint(-62f, 196f))) else emptyList(),
                heads = if (i == 0) listOf(BodyPart(BodyPoint(48f, 142f))) else emptyList()
            )
        }
    ),
    Locomotion.Walk(stride = 84f, stepHeight = 30f),
    shadowWidth = 130f
)

/** Wings, a tail and short legs that hang in the air. */
internal class FlyingKitArt : SegmentedKitArt(
    BodySkeleton(
        BodySegment(
            BodyPoint(up = 78f),
            legs = BodyPart(BodyPoint(6f, 46f, 24f), BodyPoint(10f, 22f, 28f), BodyPoint(8f, 0f, 28f)).pair(),
            wings = BodyPart(BodyPoint(-26f, 100f, 24f), BodyPoint(-20f, 128f, 88f), BodyPoint(-34f, 112f, 168f)).pair(),
            tails = listOf(BodyPart(BodyPoint(-40f, 70f), BodyPoint(-80f, 64f), BodyPoint(-112f, 92f))),
            heads = listOf(BodyPart(BodyPoint(34f, 144f)))
        )
    ),
    Locomotion.Fly(altitude = 96f, restAltitude = 60f),
    shadowWidth = 70f
)

/** One segment with a bit of everything: two legs, four arms, two heads and two tails. It leaps. */
internal class JumpingKitArt : SegmentedKitArt(
    BodySkeleton(
        BodySegment(
            BodyPoint(up = 104f),
            legs = BodyPart(BodyPoint(0f, 72f, 30f), BodyPoint(26f, 40f, 42f), BodyPoint(6f, 0f, 40f)).pair(),
            arms = BodyPart(BodyPoint(10f, 128f, 40f), BodyPoint(8f, 112f, 78f), BodyPoint(26f, 84f, 96f)).pair() +
                    BodyPart(BodyPoint(10f, 96f, 42f), BodyPoint(8f, 78f, 70f), BodyPoint(26f, 52f, 80f)).pair(),
            tails = BodyPart(BodyPoint(-38f, 84f, 10f), BodyPoint(-76f, 78f, 26f), BodyPoint(-100f, 112f, 40f)).pair(),
            heads = BodyPart(BodyPoint(6f, 140f, 18f), BodyPoint(16f, 192f, 54f)).pair()
        )
    ),
    Locomotion.Jump(distance = 230f, height = 68f),
    shadowWidth = 84f
) {
    override val headRadius get() = 42f
}

/** Drawing shared by the KiTs of this file: round segments, thick lines for limbs and a cat's head. */
internal abstract class SegmentedKitArt(
    skeleton: BodySkeleton, locomotion: Locomotion, private val shadowWidth: Float
) : BodyArt(skeleton, locomotion) {

    protected open val headRadius get() = 58f
    protected open val fur: Color get() = VIOLET

    /** One for each side of the head. */
    protected open val earColors: List<Color> get() = listOf(BLUE, AMBER)

    override fun KitDrawScope.drawGround(pose: BodyPose) =
        shadow(pose.ground, shadowWidth * (1f - pose.altitude / 400f))

    override fun KitDrawScope.drawSegment(pose: BodyPose, segment: BodyPose.Segment) =
        ball(segment.center, 54f, shade(segment.index / 3f), pose.stretch)

    override fun KitDrawScope.drawLeg(pose: BodyPose, leg: BodyPose.Part) {
        limb(leg.points, 22f, sideColor(leg))
        ball(leg.tip - Offset(0f, 8f), 15f, VIOLET)
    }

    override fun KitDrawScope.drawArm(pose: BodyPose, arm: BodyPose.Part) {
        limb(arm.points, 18f, sideColor(arm))
        ball(arm.tip, 14f, VIOLET)
    }

    override fun KitDrawScope.drawWing(pose: BodyPose, wing: BodyPose.Part) {
        // A membrane between the bones and the side of the body.
        val back = pose.offset(BodyPoint(forward = -46f, up = -34f))
        val [root, wrist, tip] = wing.points
        val membrane = Path().apply {
            moveTo(root.x, root.y)
            lineTo(wrist.x, wrist.y)
            lineTo(tip.x, tip.y)
            val hem = (root + tip) / 2f + back
            quadraticTo((tip.x + hem.x) / 2f, (tip.y + hem.y) / 2f - 14f, hem.x, hem.y)
            lineTo(root.x + back.x / 2f, root.y + back.y / 2f)
            close()
        }
        drawPath(membrane, sideColor(wing).copy(alpha = .8f))
        limb(wing.points, 12f, VIOLET)
    }

    override fun KitDrawScope.drawTail(pose: BodyPose, tail: BodyPose.Part) {
        limb(tail.points, 18f, PINK)
        ball(tail.tip, 12f, AMBER)
    }

    override fun KitDrawScope.drawHead(pose: BodyPose, head: BodyPose.Part) {
        if (head.points.size > 1) limb(head.points, 26f, VIOLET)
        catHead(pose, head.tip, headRadius)
    }

    /**
     * The far ear, the ball of the head, then the ears and the eyes on the visible side of it.
     * They are places on the ball, so they are right in every view and turn over together with a rolling body.
     */
    protected fun KitDrawScope.catHead(pose: BodyPose, center: Offset, radius: Float) {
        fun at(point: BodyPoint) = pose.offset(point).let { center + Offset(it.x / pose.stretch, it.y * pose.stretch) * radius }
        val ears = listOf(1f, -1f).map { BodyPoint(-.05f, .8f, .5f * it) }.sortedBy(pose::nearness)
        fun drawEars(near: Boolean) = ears.filter { (pose.nearness(it) > 0f) == near }.forEach {
            val color = if (it.out > 0f) earColors[0] else earColors[1]
            ear(at(BodyPoint(it.forward, .6f, it.out)), at(BodyPoint(it.forward, 1.45f, it.out * 1.6f)), radius * .36f, color)
        }
        drawEars(near = false)
        ball(center, radius, fur, pose.stretch)
        drawEars(near = true)
        for (side in listOf(1f, -1f)) {
            val eye = BodyPoint(.86f, .06f, .48f * side)
            if (pose.nearness(eye) <= .05f) continue
            for ([size, color] in listOf(1.45f to NIGHT, 1f to Color.White)) {
                val outline = Path()
                for (i in 0 until EYE_POINTS) {
                    val angle = i * 2f * PI.toFloat() / EYE_POINTS
                    // The eye lies flat on the ball, so it gets narrow near the edge.
                    val across = .18f * size * cos(angle)
                    val point = at(eye + BodyPoint(-.48f * side * across, .28f * size * sin(angle), .86f * across))
                    if (i == 0) outline.moveTo(point.x, point.y) else outline.lineTo(point.x, point.y)
                }
                outline.close()
                drawPath(outline, color)
            }
        }
    }

    /** A cone: equally wide from every side. */
    private fun KitDrawScope.ear(base: Offset, tip: Offset, halfWidth: Float, color: Color) {
        val axis = tip - base
        val side = Offset(-axis.y, axis.x) / max(1f, axis.getDistance()) * halfWidth
        val path = Path().apply {
            moveTo(base.x + side.x, base.y + side.y)
            lineTo(tip.x, tip.y)
            lineTo(base.x - side.x, base.y - side.y)
            close()
        }
        drawPath(path, color)
        drawPath(path, color, Stroke(halfWidth * .4f, join = StrokeJoin.Round))
    }

    protected fun KitDrawScope.ball(center: Offset, radius: Float, color: Color, stretch: Float = 1f) {
        val size = Size(radius * 2f / stretch, radius * 2f * stretch)
        val fill = Brush.radialGradient(
            listOf(lerp(color, Color.White, .35f), color, lerp(color, NIGHT, .35f)),
            center - Offset(radius * .35f, radius * .45f), radius * 1.6f
        )
        drawOval(fill, center - Offset(size.width / 2f, size.height / 2f), size)
    }

    protected fun KitDrawScope.limb(points: List<Offset>, width: Float, color: Color) {
        val path = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (point in points.drop(1)) lineTo(point.x, point.y)
        }
        drawPath(path, color, Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    protected fun KitDrawScope.shadow(center: Offset, halfWidth: Float) =
        drawOval(Color(0x33201750), center - Offset(halfWidth, halfWidth * .2f), Size(halfWidth * 2f, halfWidth * .4f))

    /** The colors of KiT from the head, 0, to the tail, 1. */
    protected fun shade(share: Float) = if (share < .5f) lerp(VIOLET, PINK, share * 2f) else lerp(PINK, AMBER, share * 2f - 1f)

    private fun sideColor(part: BodyPose.Part) = if (part.side < 0) PINK else BLUE
}

private val BLUE = Color(0xFF193CDC)
private val VIOLET = Color(0xFF862BDF)
private val PINK = Color(0xFFEE54A4)
private val AMBER = Color(0xFFFF9647)
private val NIGHT = Color(0xFF0C0B29)
private const val EYE_POINTS = 20
