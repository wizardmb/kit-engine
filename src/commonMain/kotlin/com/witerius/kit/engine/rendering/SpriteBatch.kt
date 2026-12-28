package com.witerius.kit.engine.rendering

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope

/** Ordered, unscaled sprites. Flush before drawing anything else into the same scope. */
class SpriteBatch {
    private val positions = FloatArray(4096 * 2)
    private var texture: ImageBitmap? = null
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

    fun draw(scope: DrawScope, image: ImageBitmap, topLeft: Offset) {
        if (!enabled) {
            scope.drawImage(image, topLeft)
            calls++
            return
        }
        if (texture !== image || count * 2 == positions.size) flush(scope)
        texture = image
        positions[count * 2] = topLeft.x
        positions[count * 2 + 1] = topLeft.y
        count++
    }

    fun flush(scope: DrawScope) {
        val image = texture ?: return
        if (count < 4) {
            for (i in 0 until count) {
                scope.drawImage(image, Offset(positions[i * 2], positions[i * 2 + 1]))
            }
            calls += count
        } else {
            scope.drawSpriteMesh(image, positions, count)
            calls++
        }
        texture = null
        count = 0
    }
}

internal expect fun DrawScope.drawSpriteMesh(image: ImageBitmap, xy: FloatArray, count: Int)
