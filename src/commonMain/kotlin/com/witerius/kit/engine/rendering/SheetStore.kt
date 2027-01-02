package com.witerius.kit.engine.rendering

import androidx.compose.ui.graphics.ImageBitmap

/**
 * Keeps drawn sheets of vector art between launches, see [SpriteCache.store].
 * Both functions are called in the background, possibly for several sheets at once, and must not throw.
 */
interface SheetStore {
    /** The sheet saved for [key], or null if there is none or it is damaged. */
    fun read(key: String): ImageBitmap?

    /** Saves [sheet], which never changes afterwards. It may return before the work is done, or skip it. */
    fun write(key: String, sheet: ImageBitmap)
}
