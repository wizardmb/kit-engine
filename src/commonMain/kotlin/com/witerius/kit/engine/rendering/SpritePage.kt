package com.witerius.kit.engine.rendering

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * A texture of [side] pixels shared by square cells of different sizes.
 * Free space is a quadtree: a block splits into four when a smaller one is needed, and four free quarters merge back.
 */
internal class SpritePage(val side: Int = SIDE) {
    val image = ImageBitmap(side, side)
    val bytes get() = bytesOf(side)

    // Free blocks by order: the side of a block is MIN_BLOCK shl order.
    private val free = List(orderOf(side) + 1) { LinkedHashSet<IntOffset>() }

    init {
        free.last() += IntOffset.Zero
        // Compose copies the pixels of a mutable bitmap for every draw call. A frozen one is uploaded once per change.
        image.freezeBitmap()
    }

    /** How many cells of size [block] fit into the free space. */
    fun roomFor(block: Int): Int {
        val wanted = orderOf(block)
        return (wanted..free.lastIndex).sumOf { free[it].size shl 2 * (it - wanted) }
    }

    /** Check [roomFor] first. Takes the tightest gap, which keeps large blocks whole. */
    fun allocate(block: Int): IntOffset {
        val wanted = orderOf(block)
        var order = (wanted..free.lastIndex).first { free[it].isNotEmpty() }
        val position = free[order].first()
        free[order] -= position
        while (order > wanted) {
            order--
            val half = MIN_BLOCK shl order
            free[order] += position + IntOffset(half, 0)
            free[order] += position + IntOffset(0, half)
            free[order] += position + IntOffset(half, half)
        }
        return position
    }

    fun free(position: IntOffset, block: Int) {
        var order = orderOf(block)
        var origin = position
        while (order < free.lastIndex) {
            val side = MIN_BLOCK shl order
            val parent = IntOffset(origin.x and (side * 2 - 1).inv(), origin.y and (side * 2 - 1).inv())
            val siblings = listOf(
                parent, parent + IntOffset(side, 0), parent + IntOffset(0, side), parent + IntOffset(side, side)
            ).filter { it != origin }
            if (!free[order].containsAll(siblings)) break
            free[order] -= siblings.toSet()
            origin = parent
            order++
        }
        free[order] += origin
    }

    /** Starts a series of [Writer.write] calls. They may run in the background if nothing draws these blocks yet. */
    fun writer() = Writer(this)

    class Writer(private val page: SpritePage) {
        private val canvas = page.image.pixelCanvas()
        private val copyPaint = Paint().apply { blendMode = BlendMode.Src }
        private val clearPaint = Paint().apply { blendMode = BlendMode.Clear }

        /** Replaces the pixels of the block at [position] with a cell of [sheet]. */
        fun write(sheet: ImageBitmap, source: IntOffset, cell: Int, position: IntOffset, block: Int) {
            if (cell != block) {
                val x = position.x.toFloat()
                val y = position.y.toFloat()
                canvas.drawRect(Rect(x, y, x + block, y + block), clearPaint)
            }
            val size = IntSize(cell, cell)
            canvas.drawImageRect(sheet, source, size, position, size, copyPaint)
        }
    }

    /** Sends the page to the GPU the next time it is drawn. Until then the GPU keeps the old pixels. */
    fun commit() = image.notifyPixelsChanged()

    companion object {
        /** The smallest page. A multiple of it by a power of two works too. */
        const val SIDE = 2048
        const val MIN_BLOCK = 16

        /** Side of the block that holds a cell: the next power of two. */
        fun blockFor(cell: Int): Int {
            var block = MIN_BLOCK
            while (block < cell) block *= 2
            return block
        }

        fun bytesOf(side: Int) = 4L * side * side

        /** How many cells of size [block] an empty page of [side] pixels holds. */
        fun capacity(side: Int, block: Int) = (side / block) * (side / block)

        private fun orderOf(block: Int) = (block / MIN_BLOCK).countTrailingZeroBits()
    }
}
