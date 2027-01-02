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
