package com.witerius.kit.engine.rendering

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.Surface

actual fun ImageBitmap.freezeBitmap() {
    asSkiaBitmap().setImmutable()
}

internal actual fun ImageBitmap.notifyPixelsChanged() {
    asSkiaBitmap().notifyPixelsChanged()
}

internal actual fun ImageBitmap.pixelCanvas(): Canvas {
    val pixels = requireNotNull(asSkiaBitmap().peekPixels()) { "The bitmap has no pixels" }
    return Surface.makeRasterDirect(pixels).canvas.asComposeCanvas()
}

internal actual fun ImageBitmap.writeBlack(alphas: ByteArray) {
    // Black stays zero in any order of the channels, and the opacity is always the last of them.
    val pixels = ByteArray(alphas.size * 4)
    for (i in alphas.indices) pixels[i * 4 + 3] = alphas[i]
    check(asSkiaBitmap().installPixels(pixels)) { "The bitmap does not take the pixels" }
}
