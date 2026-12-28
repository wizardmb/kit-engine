package com.witerius.kit.engine.rendering

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap

actual fun ImageBitmap.freezeBitmap() {
    asSkiaBitmap().setImmutable()
}

internal actual fun ImageBitmap.notifyPixelsChanged() {
    asSkiaBitmap().notifyPixelsChanged()
}
