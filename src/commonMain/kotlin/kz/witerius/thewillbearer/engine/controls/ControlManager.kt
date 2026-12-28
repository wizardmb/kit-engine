package kz.witerius.thewillbearer.engine.controls

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kz.witerius.thewillbearer.engine.input.InputManager
import kz.witerius.thewillbearer.engine.world.GameWorld

/**
 * Как отреагировать на ввод
 * */
class ControlManager(
    private val world: GameWorld,
    private val inputManager: InputManager
) {
    var mode by mutableStateOf(ControlMode.CHARACTER)
        private set

    private var wasMoving = false

    fun update(deltaTime: Float) {
        val direction = inputManager.getDirection()

        if (direction != Offset.Zero) {
            onMove(direction, deltaTime)
            wasMoving = true
        } else if (wasMoving) {
            onStop()
            wasMoving = false
        }
    }

    fun toggle() {
        when (mode) {
            ControlMode.CHARACTER -> enableStrategy()
            ControlMode.STRATEGY -> enableCharacter()
        }
    }

    fun enableCharacter() {
        stopMovement()

        mode = ControlMode.CHARACTER
        world.camera.follow(world.player)
    }

    fun enableStrategy() {
        stopMovement()

        mode = ControlMode.STRATEGY
        world.camera.stopFollowing()
    }

    private fun stopMovement() {
        if (wasMoving) {
            onStop()
            wasMoving = false
        }
    }

    private fun onMove(direction: Offset, deltaTime: Float) {
        when (mode) {
            ControlMode.CHARACTER -> {
                world.player.move(direction, deltaTime)
            }

            ControlMode.STRATEGY -> {
                world.camera.move(direction, deltaTime)
            }
        }
    }

    private fun onStop() {
        when (mode) {
            ControlMode.CHARACTER -> world.player.stop()
            ControlMode.STRATEGY -> Unit
        }
    }
}