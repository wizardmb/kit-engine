package kz.witerius.thewillbearer.engine.camera

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kz.witerius.thewillbearer.engine.entities.Positionable
import kz.witerius.thewillbearer.engine.math.Viewport
import kotlin.math.exp

/**
 * Куда смотрит камера и как перемещается
 *
 * moveSpeed	15f     Скорость свободной камеры в клетках в секунду
 * followSpeed	5f	    Скорость приближения камеры к персонажу
 * zoom	        1f	    Текущий масштаб
 * target	    null	Объект, за которым следит камера
 *
 *  followSpeed.
 * - 2f — сильное запаздывание.
 * - 5f — плавное следование.
 * - 10f — быстрое следование.
 * - 20f — практически мгновенное.
 * */
class GameCamera {

    var position by mutableStateOf(Offset.Zero)
        private set

    var zoom by mutableFloatStateOf(1f)
        private set

    private var target: Positionable? = null

    private val moveSpeed = 15f
    private val followSpeed = 5f



    fun stopFollowing() {
        target = null
    }

    fun move(direction: Offset, deltaTime: Float) {
        if (target != null) return

        position += direction * moveSpeed * deltaTime
    }

    fun moveTo(position: Offset) {
        this.position = position
    }

    fun changeZoom(delta: Float) {
        zoom = (zoom - delta * 0.1f)
            .coerceIn(0.5f, 2f)
    }

    fun update(deltaTime: Float) {
        val character = target ?: return

        val targetPosition = Offset(
            character.position.x,
            character.position.y
        )

        val factor = 1f - exp(-followSpeed * deltaTime)

        position += (targetPosition - position) * factor
    }

    fun createViewport(
        size: Size,
        cellSize: Float,
        cameraPosition: Offset = position,
        zoom: Float = this.zoom
    ): Viewport {
        return Viewport(
            size = size,
            cameraPosition = cameraPosition,
            cellSize = cellSize * zoom
        )
    }

    fun follow(character: Positionable) {
        target = character
    }

    fun follow(
        target: Positionable,
        instant: Boolean = false
    ) {
        this.target = target

        if (instant) {
            moveTo(
                Offset(
                    target.position.x,
                    target.position.y
                )
            )
        }
    }
}