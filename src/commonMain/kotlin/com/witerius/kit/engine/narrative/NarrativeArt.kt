package com.witerius.kit.engine.narrative

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.rendering.characters.CharacterArt
import com.witerius.kit.engine.rendering.characters.still
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * A picture that the game draws with code. Pass the list of them to the editor, and characters, items and locations
 * can use them instead of files. The narrative keeps [picture] in place of a path:
 * ```
 * val art = NarrativeArt.idOf(entry.picture)?.let(arts::getValue)
 * ```
 * @param id must not change later, because the narrative refers to it. Latin letters, digits, `-` and `_`
 * @param name shown in the editor
 */
class NarrativeArt private constructor(private val image: suspend () -> ImageBitmap, val id: String, val name: String) {

    /** A character that stands still and looks in the given direction. It is drawn in the background. */
    constructor(id: String, name: String, art: CharacterArt, direction: DirectionWay = DirectionWay.DOWN) :
            this({ art.still(direction, SIDE).trimmed() }, id, name)

    /** Anything else, drawn on a square in the background. */
    constructor(id: String, name: String, draw: DrawScope.() -> Unit) : this({
        ImageBitmap(SIDE, SIDE).also {
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(it), Size(SIDE.toFloat(), SIDE.toFloat()), draw)
        }
    }, id, name)

    init {
        require(NarrativeStore.isValidId(id)) { "Invalid art id \"$id\"" }
    }

    /** What the narrative keeps as a picture. */
    val picture: String get() = PREFIX + id

    /** The picture without empty margins. One at a time, because arts often share paths and other tools they draw with. */
    suspend fun render(): ImageBitmap = rendering.withLock { image() }

    companion object {
        // No file on Windows can have a colon in its name.
        private const val PREFIX = "art:"
        private const val SIDE = 512
        private val rendering = Mutex()

        /** The id of the art, or null if [picture] is a path to a file. */
        fun idOf(picture: String): String? = picture.trim().takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)
    }
}

/** Without the empty margins. Characters leave room for their other poses, so a small one would hardly be seen. */
internal fun ImageBitmap.trimmed(): ImageBitmap {
    val pixels = IntArray(width * height).also { readPixels(it) }
    fun isEmpty(index: Int) = pixels[index] ushr 24 == 0
    val rows = (0 until height).filter { y -> (0 until width).any { x -> !isEmpty(y * width + x) } }
    if (rows.isEmpty()) return this
    val columns = (0 until width).filter { x -> rows.any { y -> !isEmpty(y * width + x) } }
    val copy = ImageBitmap(columns.last() - columns.first() + 1, rows.last() - rows.first() + 1)
    Canvas(copy).drawImage(this, Offset(-columns.first().toFloat(), -rows.first().toFloat()), Paint())
    return copy
}
