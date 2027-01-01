package com.witerius.kit.engine.math

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Matrix
import kotlin.math.ceil
import kotlin.math.floor
/**
 * How to convert world coordinates to screen coordinates and back
 *
 * Viewport is the area of the screen that displays the game world.
 * In our implementation it converts coordinates and determines which part of the world
 * is currently visible to the player.
 *
 * @param cellSize side of a tile in pixels before [projection]
 * */
class Viewport(
    val size: Size,
    val cameraPosition: Offset,
    val cellSize: Float,
    val projection: Projection = Projection.TOP_DOWN
) {
    init {
        require(cellSize > 0f)
    }

    val origin = size.center - projection.toScreen(cameraPosition) * cellSize

    private val corners = listOf(
        Offset.Zero, Offset(size.width, 0f), Offset(0f, size.height), Offset(size.width, size.height)
    ).map(::screenToWorld)

    // Bounds of the visible tiles. In a turned projection their corners are outside the screen, see isVisible.
    val startX = floor(corners.minOf { it.x }).toInt()
    val startY = floor(corners.minOf { it.y }).toInt()

    val endX = ceil(corners.maxOf { it.x }).toInt()
    val endY = ceil(corners.maxOf { it.y }).toInt()

    fun worldToScreen(position: WorldPosition): Offset =
        origin + projection.toScreen(Offset(position.x, position.y)) * cellSize

    fun screenToWorld(position: Offset): WorldPosition {
        val world = projection.toWorld((position - origin) / cellSize)
        return WorldPosition(world.x, world.y)
    }

    /** @param margin in tiles around the screen. It is not squashed, because it is meant for upright pictures */
    fun isVisible(
        position: WorldPosition,
        margin: Float = 0f
    ): Boolean {
        val screen = worldToScreen(position)
        val marginPx = margin * cellSize
        return screen.x >= -marginPx && screen.x < size.width + marginPx &&
                screen.y >= -marginPx && screen.y < size.height + marginPx
    }

    /** Draws the ground measured in tiles from [corner] in its place on the screen. */
    internal fun groundMatrix(corner: WorldPosition, scale: Float = 1f): Matrix {
        val place = worldToScreen(corner)
        val right = projection.toScreen(Offset(cellSize * scale, 0f))
        val down = projection.toScreen(Offset(0f, cellSize * scale))
        return Matrix().apply {
            values[Matrix.ScaleX] = right.x
            values[Matrix.SkewY] = right.y
            values[Matrix.SkewX] = down.x
            values[Matrix.ScaleY] = down.y
            values[Matrix.TranslateX] = place.x
            values[Matrix.TranslateY] = place.y
        }
    }
}
