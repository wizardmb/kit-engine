package com.witerius.kit.engine.rendering

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap

expect fun ImageBitmap.freezeBitmap()

/** Makes the GPU upload a frozen bitmap again after its pixels were changed. */
internal expect fun ImageBitmap.notifyPixelsChanged()

/**
 * A canvas over the pixels of this bitmap that does not count as a change until [notifyPixelsChanged].
 * Several of them may be used at once in different threads for different places. Do not let it outlive the bitmap.
 */
internal expect fun ImageBitmap.pixelCanvas(): Canvas

/** Makes every pixel black with the opacity from [alphas], row by row from 0 to 255. */
internal expect fun ImageBitmap.writeBlack(alphas: ByteArray)
