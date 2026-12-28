package com.witerius.kit.engine.rendering

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntRect

/**
 * Ordered sprites: whole unscaled images and scaled, optionally mirrored atlas regions.
 * Consecutive sprites of one kind from the same image share a draw call.
 * Flush before drawing anything else into the same scope.
 */
class SpriteBatch {
    // Four corners per sprite, x and y for each.
    private val positions = FloatArray(CAPACITY * 8)
    private val texCoords = FloatArray(CAPACITY * 8)
    private var texture: ImageBitmap? = null
    private var regions = false
    private var count = 0
    var calls = 0
        private set

    private var enabled = true

    fun begin(enabled: Boolean = true) {
        this.enabled = enabled
        texture = null
        count = 0
        calls = 0
    }

    /** Draws the whole [image] unscaled. */
    fun draw(scope: DrawScope, image: ImageBitmap, topLeft: Offset) {
        if (!enabled) {
            scope.drawImage(image, topLeft)
            calls++
            return
        }
        prepare(scope, image, regions = false)
        val w = image.width.toFloat()
        val h = image.height.toFloat()
        putQuad(positions, count, topLeft.x, topLeft.y, topLeft.x + w, topLeft.y + h)
        putQuad(texCoords, count, 0f, 0f, w, h)
        count++
    }

    /**
     * Draws the [source] region of [atlas] scaled to [size] with linear filtering. To shrink it more than twice
     * without flicker, pass a region of a reduced copy.
     * [mirrored] flips it horizontally around its own center. Freeze the atlas once it is ready.
     */
    fun draw(
        scope: DrawScope,
        atlas: ImageBitmap,
        source: IntRect,
        topLeft: Offset,
        size: Size,
        mirrored: Boolean = false
    ) {
        if (!enabled) {
            scope.drawImageRegion(atlas, source, topLeft, size, mirrored)
            calls++
            return
        }
        prepare(scope, atlas, regions = true)
        putRegion(positions, texCoords, count, source, topLeft, size, mirrored)
        count++
    }

    private fun prepare(scope: DrawScope, image: ImageBitmap, regions: Boolean) {
        if (texture !== image || this.regions != regions || count == CAPACITY) flush(scope)
        texture = image
        this.regions = regions
    }

    fun flush(scope: DrawScope) {
        val image = texture ?: return
        if (!regions && count < 4) {
            for (i in 0 until count) {
                scope.drawImage(image, Offset(positions[i * 8], positions[i * 8 + 1]))
            }
            calls += count
        } else {
            scope.drawSpriteMesh(image, positions, texCoords, count, smooth = regions)
            calls++
        }
        texture = null
        count = 0
    }

    private companion object {
        const val CAPACITY = 4096
    }
}

/** Draws one atlas region exactly as [SpriteBatch] does. */
internal fun DrawScope.drawImageRegion(
    image: ImageBitmap, source: IntRect, topLeft: Offset, size: Size, mirrored: Boolean
) {
    val xy = FloatArray(8)
    val uv = FloatArray(8)
    putRegion(xy, uv, 0, source, topLeft, size, mirrored)
    drawSpriteMesh(image, xy, uv, 1, smooth = true)
}

private fun putRegion(
    xy: FloatArray, uv: FloatArray, index: Int,
    source: IntRect, topLeft: Offset, size: Size, mirrored: Boolean
) {
    putQuad(xy, index, topLeft.x, topLeft.y, topLeft.x + size.width, topLeft.y + size.height)
    val left = source.left.toFloat()
    val right = source.right.toFloat()
    putQuad(
        uv, index,
        if (mirrored) right else left, source.top.toFloat(),
        if (mirrored) left else right, source.bottom.toFloat()
    )
}

// Clockwise from the top left corner.
private fun putQuad(target: FloatArray, index: Int, left: Float, top: Float, right: Float, bottom: Float) {
    val i = index * 8
    target[i] = left
    target[i + 1] = top
    target[i + 2] = right
    target[i + 3] = top
    target[i + 4] = right
    target[i + 5] = bottom
    target[i + 6] = left
    target[i + 7] = bottom
}

/**
 * Draws [count] quads in one call. [xy] and [uv] hold four corners per quad, [uv] in image pixels.
 * [smooth] turns on linear filtering for scaled sprites. Otherwise pixels are copied as is.
 */
internal expect fun DrawScope.drawSpriteMesh(
    image: ImageBitmap, xy: FloatArray, uv: FloatArray, count: Int, smooth: Boolean
)
