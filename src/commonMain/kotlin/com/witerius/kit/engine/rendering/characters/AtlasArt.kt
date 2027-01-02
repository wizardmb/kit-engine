package com.witerius.kit.engine.rendering.characters

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.rendering.KitDrawScope
import com.witerius.kit.engine.rendering.SheetStore
import com.witerius.kit.engine.rendering.SpriteBatch
import com.witerius.kit.engine.rendering.SpriteCache
import com.witerius.kit.engine.rendering.asKitDrawScope
import com.witerius.kit.engine.rendering.freezeBitmap
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * One animation as a sprite sheet: a row of square cells per view, a column per frame.
 * Leave at least one transparent pixel around the cells, otherwise neighbors show through when a sprite is enlarged.
 *
 * [load] is called in the background, possibly for several clips at once, every time [SpriteCache] needs the clip
 * at a new scale. It gets the needed cell size and returns a sheet with cells of that size or of full size.
 * Decode a file or draw the sheet there and do not keep the result.
 *
 * @param cellSize full cell size in pixels, up to 1024. Powers of two leave no unused space in memory
 * @param rows the view drawn in each row, top to bottom
 */
class AtlasClip(
    val cellSize: Int,
    val rows: List<DirectionWay>,
    val frameCount: Int,
    val framesPerSecond: Float,
    private val load: suspend (cellSize: Int) -> ImageBitmap
) {
    /** A clip over an [image] that stays in memory in addition to the cache. Do not draw into it afterwards. */
    constructor(image: ImageBitmap, rows: List<DirectionWay>, frameCount: Int, framesPerSecond: Float) :
            this(image.width / frameCount.coerceAtLeast(1), rows, frameCount, framesPerSecond, { image }) {
        checkSheet(image, cellSize)
    }

    /** The art the sheet is drawn with, if it is not a file. */
    internal var source: CharacterArt? = null

    /** Identifies the sheets in a [SheetStore]. Null means that they are not kept there. */
    internal var name: String? = null

    /** One small idle frame of all views, if the art is not a file. See [SpriteCache.keepStills]. */
    internal var still: AtlasClip? = null

    /** Draws a sheet with the given cell size for the given [KitDrawScope.groundSquash]. Replaces [load] if set. */
    internal var drawSheet: ((cellSize: Int, groundSquash: Float, rows: IntRange) -> ImageBitmap)? = null

    /** Rows loaded together. Views of vector art are drawn one at a time, but a file is always read whole. */
    internal val parts: List<IntRange> get() = if (drawSheet == null) listOf(rows.indices) else singleRows

    private val singleRows = rows.indices.map { it..it }

    /** For every row all the rows, those with the closest views first. */
    private val rowsNear = rows.map { view -> rows.indices.sortedBy { view.turnsTo(rows[it]) } }

    internal fun partOf(row: Int) = if (drawSheet == null) 0 else row

    /** [parts] by how well they replace [row]. */
    internal fun partsNear(row: Int): List<Int> = if (drawSheet == null) listOf(0) else rowsNear[row]

    /** Full size and its halves, large to small. */
    internal val cellSizes: List<Int>

    private class View(val row: Int, val mirrored: Boolean)

    private val views: List<View>

    init {
        require(rows.isNotEmpty() && rows.toSet().size == rows.size) { "Rows must be non-empty and unique: $rows" }
        require(frameCount > 0 && framesPerSecond > 0f) { "Frame count and rate must be positive" }
        require(cellSize in 1..1024) { "Cell size must be from 1 to 1024, not $cellSize" }
        cellSizes = generateSequence(cellSize) { size -> (size / 2).takeIf { size % 2 == 0 && it >= MIN_CELL } }.toList()
        views = DirectionWay.entries.map { direction ->
            val view = listOf(direction, direction.mirrored, direction.side, direction.side.mirrored)
                .firstOrNull { it in rows }
            View(
                row = if (view == null) 0 else rows.indexOf(view),
                mirrored = view != null && view != direction && view != direction.side
            )
        }
    }

    internal fun rowOf(direction: DirectionWay) = views[direction.ordinal].row

    internal fun cellIndex(direction: DirectionWay, frame: Int) = rowOf(direction) * frameCount + frame

    internal fun isMirrored(direction: DirectionWay) = views[direction.ordinal].mirrored

    /** [part] must be one of [parts] or all rows. Only drawn sheets go to the [store]: files are on disk already. */
    internal suspend fun loadSheet(
        size: Int, groundSquash: Float = 1f, part: IntRange = rows.indices, store: SheetStore? = null
    ): ImageBitmap {
        val name = name
        if (store == null || name == null || drawSheet == null) return makeSheet(size, groundSquash, part)
        val views = part.joinToString("+") { rows[it].name }
        val key = "$name/$views/$frameCount/$size/$groundSquash"
        store.read(key)?.let { saved ->
            if (saved.width == size * frameCount && saved.height == size * part.count()) {
                saved.freezeBitmap()
                return saved
            }
        }
        return makeSheet(size, groundSquash, part).also { store.write(key, it) }
    }

    private suspend fun makeSheet(size: Int, groundSquash: Float, part: IntRange): ImageBitmap {
        var sheet = drawSheet?.invoke(size, groundSquash, part) ?: load(size)
        var cell = sheet.width / frameCount
        checkSheet(sheet, if (cell == size) size else cellSize, part.count())
        // Halving an even cell averages pixels of that cell only.
        while (cell > size) {
            sheet = sheet.halved()
            cell /= 2
        }
        // Otherwise the whole sheet would be copied for every cell taken from it.
        sheet.freezeBitmap()
        return sheet
    }

    private fun checkSheet(sheet: ImageBitmap, cell: Int, rowCount: Int = rows.size) =
        require(sheet.width == cell * frameCount && sheet.height == cell * rowCount) {
            "A ${sheet.width}x${sheet.height} image does not split into $frameCount x $rowCount cells of $cell pixels"
        }

    private companion object {
        const val MIN_CELL = 16
    }
}

/**
 * Turns vector art into a clip: [SpriteCache] draws the frames once per scale and then treats them like a file.
 * The art is drawn in the background, so it must not change its own state while drawing.
 */
fun CharacterArt.toAtlasClip(
    animation: CharacterAnimation,
    rows: List<DirectionWay>,
    frameCount: Int,
    framesPerSecond: Float,
    cellSize: Int = 512
): AtlasClip {
    fun sheetOf(cell: Int, groundSquash: Float, part: IntRange): ImageBitmap {
        val side = cell.toFloat()
        val sheet = ImageBitmap(cell * frameCount, cell * part.count())
        val size = Size(sheet.width.toFloat(), sheet.height.toFloat())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(sheet), size) {
            part.forEachIndexed { row, index ->
                val view = rows[index]
                for (frame in 0 until frameCount) {
                    val cellCenter = Offset((frame + .5f) * side, (row + .5f) * side)
                    drawContext.canvas.save()
                    drawContext.canvas.clipRect(
                        cellCenter.x - side / 2, cellCenter.y - side / 2, cellCenter.x + side / 2, cellCenter.y + side / 2
                    )
                    draw(asKitDrawScope(groundSquash), cellCenter, side, view, 0, animation, frame.toFloat() / frameCount)
                    drawContext.canvas.restore()
                }
            }
        }
        return sheet
    }
    return AtlasClip(cellSize, rows, frameCount, framesPerSecond) { sheetOf(it, 1f, rows.indices) }.also {
        it.source = this
        if (frameCount > 1 || cellSize > STILL_CELL) it.still = toAtlasClip(animation, rows, 1, 1f, minOf(cellSize, STILL_CELL))
        it.drawSheet = ::sheetOf
    }
}

/** Enough to recognize a character. All views of it take 320 KB. */
private const val STILL_CELL = 128

/** Rows that cover all eight directions: the right views are mirrored left ones. */
val LEFT_VIEWS: List<DirectionWay> = listOf(
    DirectionWay.DOWN, DirectionWay.TOP, DirectionWay.LEFT, DirectionWay.DOWN_LEFT, DirectionWay.TOP_LEFT
)

/** Idle and walk clips of vector art, ready for the game. See [toAtlasClip] and [AtlasArt]. */
fun CharacterArt.toAtlasArt(
    rows: List<DirectionWay> = LEFT_VIEWS,
    frameCount: Int = 8,
    idleFramesPerSecond: Float = 6f,
    walkFramesPerSecond: Float = 12f,
    cellSize: Int = 512,
    keepSharp: Boolean = false,
    cache: SpriteCache = SpriteCache.shared
): AtlasArt = AtlasArt(
    mapOf(
        CharacterAnimation.IDLE to toAtlasClip(CharacterAnimation.IDLE, rows, frameCount, idleFramesPerSecond, cellSize),
        CharacterAnimation.WALK to toAtlasClip(CharacterAnimation.WALK, rows, frameCount, walkFramesPerSecond, cellSize)
    ),
    keepSharp, cache
)

/**
 * Character art made of sprite sheets. Every animation, not only the idle frame, goes through [SpriteBatch].
 *
 * The pixels live in [cache] and only while they are needed. Characters with different arts, animations, frames,
 * directions and sizes stay in one batch as long as their arts use the same cache.
 *
 * A view without its own row uses the mirrored row, so left views also cover the right ones.
 * If that is missing too, a diagonal uses its horizontal view, and anything else uses the first row.
 *
 * @param clips must contain IDLE, which also replaces missing animations and those still being loaded.
 * While IDLE itself is being loaded, any other loaded clip is shown
 * @param keepSharp keep full detail when the cache limit forces other characters to use reduced copies.
 * Meant for the player and a few others
 */
class AtlasArt(
    private val clips: Map<CharacterAnimation, AtlasClip>,
    private val keepSharp: Boolean = false,
    private val cache: SpriteCache = SpriteCache.shared
) : CharacterArt {

    internal val idle = requireNotNull(clips[CharacterAnimation.IDLE]) { "The IDLE clip is required" }

    internal val still: AtlasClip? get() = idle.still

    /**
     * Allows [SpriteCache.store] to keep the sheets of this art. The [name] must be unique in the game:
     * arts with the same name would show each other's pictures.
     */
    fun named(name: String): AtlasArt = apply {
        for ([animation, clip] in clips) clip.name = "$name/${animation.name}"
        still?.name = "$name/still"
    }

    /** Phase from 0 to 1 after [seconds] of [animation], for BaseGameField.animationProgressOf. */
    fun progressAt(animation: CharacterAnimation, seconds: Float): Float {
        val clip = clips[animation] ?: idle
        return (seconds * clip.framesPerSecond / clip.frameCount).mod(1f)
    }

    /**
     * Loads the idle clip for a character that is about to appear at [sidePx], so that it is visible at once.
     * Call on every frame until then, for example from BaseGameField.charactersIn. Unused clips may be dropped.
     */
    fun preload(sidePx: Float) {
        val side = sidePx.roundToInt().coerceAtLeast(1).toFloat()
        for (part in idle.parts) cache.levelFor(idle, part.first, side, keepSharp)
    }

    override fun draw(
        scope: KitDrawScope,
        center: Offset,
        sidePx: Float,
        direction: DirectionWay,
        frameIndex: Int,
        animation: CharacterAnimation,
        progress: Float
    ) = withSprite(center, sidePx, direction, frameIndex, animation, progress) { image, source, topLeft, size, mirrored ->
        scope.drawImageRegion(image, source, topLeft, size, mirrored)
    }

    internal fun draw(
        scope: DrawScope,
        batch: SpriteBatch,
        center: Offset,
        sidePx: Float,
        direction: DirectionWay,
        frameIndex: Int,
        animation: CharacterAnimation,
        progress: Float
    ) = withSprite(center, sidePx, direction, frameIndex, animation, progress) { image, source, topLeft, size, mirrored ->
        batch.draw(scope, image, source, topLeft, size, mirrored)
    }

    /** The first idle frame with half the detail. Linear filtering makes it soft. */
    internal fun drawSimplified(
        scope: DrawScope, batch: SpriteBatch, center: Offset, sidePx: Float, direction: DirectionWay
    ) = withSprite(
        center, sidePx, direction, 0, CharacterAnimation.IDLE, 0f, detail = .5f
    ) { image, source, topLeft, size, mirrored ->
        batch.draw(scope, image, source, topLeft, size, mirrored)
    }

    private inline fun withSprite(
        center: Offset, sidePx: Float, direction: DirectionWay, frameIndex: Int,
        animation: CharacterAnimation, progress: Float, detail: Float = 1f,
        draw: (ImageBitmap, IntRect, Offset, Size, Boolean) -> Unit
    ) {
        // Whole pixels, like the cached idle frames.
        val side = sidePx.roundToInt().coerceAtLeast(1).toFloat()
        val wanted = clips[animation] ?: idle
        val level = cache.levelFor(wanted, wanted.rowOf(direction), side * detail, keepSharp)
            ?: (if (wanted !== idle) cache.levelFor(idle, idle.rowOf(direction), side, keepSharp) else null)
            // The idle clip may have been dropped during a long walk. A frame of the walk is better than no character.
            ?: clips.values.firstOrNull { cache.isLoaded(it) }?.let { cache.levelFor(it, it.rowOf(direction), side, keepSharp) }
            ?: cache.stillOf(still)
            ?: return
        val clip = level.clip
        val frame = (frameIndex + floor(progress * clip.frameCount).toInt()).mod(clip.frameCount)
        val cell = level.cellOf(clip.rowOf(direction), frame)
        val topLeft = Offset(
            (center.x - side / 2f).roundToInt().toFloat(),
            (center.y - side / 2f).roundToInt().toFloat()
        )
        draw(level.pages[cell].image, level.sources[cell], topLeft, Size(side, side), clip.isMirrored(direction))
    }
}

private fun ImageBitmap.halved(): ImageBitmap {
    val half = ImageBitmap(width / 2, height / 2)
    Canvas(half).drawImageRect(
        image = this,
        dstSize = IntSize(half.width, half.height),
        paint = Paint().apply { filterQuality = FilterQuality.Low }
    )
    return half
}

/** The first idle frame as a picture of its own. It does not touch [SpriteCache]. */
internal suspend fun CharacterArt.still(direction: DirectionWay, side: Int): ImageBitmap {
    val clip = (this as? AtlasArt)?.idle
    val source = if (clip == null) this else clip.source
    val sheet = if (source == null) clip?.let { it.loadSheet(it.cellSizes.lastOrNull { size -> size >= side } ?: it.cellSize) } else null
    val image = ImageBitmap(side, side)
    val length = side.toFloat()
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(length, length)) {
        if (clip != null && sheet != null) {
            val cell = sheet.width / clip.frameCount
            val index = clip.cellIndex(direction, 0)
            val topLeft = IntOffset(index % clip.frameCount * cell, index / clip.frameCount * cell)
            asKitDrawScope().drawImageRegion(sheet, IntRect(topLeft, IntSize(cell, cell)), Offset.Zero, size, clip.isMirrored(direction))
        } else source?.draw(asKitDrawScope(), center, length, source.viewFor(direction), 0, CharacterAnimation.IDLE, 0f)
    }
    return image
}

/** How many eighths of a full turn lie between two directions. */
private fun DirectionWay.turnsTo(other: DirectionWay): Int {
    val turns = abs(CLOCKWISE.indexOf(this) - CLOCKWISE.indexOf(other))
    return minOf(turns, CLOCKWISE.size - turns)
}

private val CLOCKWISE = listOf(
    DirectionWay.TOP, DirectionWay.TOP_RIGHT, DirectionWay.RIGHT, DirectionWay.DOWN_RIGHT,
    DirectionWay.DOWN, DirectionWay.DOWN_LEFT, DirectionWay.LEFT, DirectionWay.TOP_LEFT
)

/** The horizontal view of a diagonal. Other directions stay the same. */
private val DirectionWay.side: DirectionWay
    get() = when (this) {
        DirectionWay.TOP_LEFT, DirectionWay.DOWN_LEFT -> DirectionWay.LEFT
        DirectionWay.TOP_RIGHT, DirectionWay.DOWN_RIGHT -> DirectionWay.RIGHT
        else -> this
    }
