package com.witerius.kit.engine.rendering.skeleton

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.rendering.KitDrawScope
import kotlin.math.PI
import kotlin.math.atan2

/** Moves the point [from] of the drawing to [to], then turns and scales the drawing around it. */
fun KitDrawScope.pinned(
    from: Offset,
    to: Offset,
    degrees: Float = 0f,
    scaleX: Float = 1f,
    scaleY: Float = 1f,
    block: KitDrawScope.() -> Unit
) = translate(to.x - from.x, to.y - from.y) {
    rotate(degrees, from) {
        scale(scaleX, scaleY, from, block)
    }
}

/**
 * Attaches a drawing to a bone: the drawn joints [from] and [to] land exactly on [start] and [end].
 * The drawing becomes longer or shorter along the bone and keeps its thickness.
 */
fun KitDrawScope.stretched(
    from: Offset,
    to: Offset,
    start: Offset,
    end: Offset,
    block: KitDrawScope.() -> Unit
) {
    val drawn = to - from
    val bone = end - start
    pinned(from, start, bone.degrees, scaleX = bone.getDistance() / drawn.getDistance()) {
        rotate(-drawn.degrees, from, block)
    }
}

private val Offset.degrees get() = atan2(y, x) * 180f / PI.toFloat()
