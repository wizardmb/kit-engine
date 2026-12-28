package com.witerius.kit.engine.rendering

import androidx.compose.ui.graphics.ImageBitmap

expect fun ImageBitmap.freezeBitmap()

/** Makes the GPU upload a frozen bitmap again after its pixels were changed. */
internal expect fun ImageBitmap.notifyPixelsChanged()
