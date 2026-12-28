package kz.witerius.thewillbearer.engine.math

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import kotlin.math.ceil
import kotlin.math.floor
/**
 * Как перевести координаты мира в экранные и обратно
 *
 * Viewport — это область отображения игрового мира на экране.
 * В нашей реализации он отвечает за преобразование координат и определение того, какая часть мира
 * сейчас видна игроку.
 * */
class Viewport(
    val size: Size,
    val cameraPosition: Offset,
    val cellSize: Float
) {
    init {
        require(cellSize > 0f)
    }

    val origin = size.center - cameraPosition * cellSize

    val startX = floor(-origin.x / cellSize).toInt()
    val startY = floor(-origin.y / cellSize).toInt()

    val endX = ceil((size.width - origin.x) / cellSize).toInt()
    val endY = ceil((size.height - origin.y) / cellSize).toInt()

    fun worldToScreen(position: WorldPosition): Offset {
        return Offset(
            x = origin.x + position.x * cellSize,
            y = origin.y + position.y * cellSize
        )
    }

    fun screenToWorld(position: Offset): WorldPosition {
        return WorldPosition(
            x = (position.x - origin.x) / cellSize,
            y = (position.y - origin.y) / cellSize
        )
    }

    fun isVisible(
        position: WorldPosition,
        margin: Float = 0f
    ): Boolean {
        return position.x >= startX - margin &&
                position.x < endX + margin &&
                position.y >= startY - margin &&
                position.y < endY + margin
    }
}