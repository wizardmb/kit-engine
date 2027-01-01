package com.witerius.kit.engine.controls

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.input.InputManager
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.pathfinding.PathWalker
import com.witerius.kit.engine.world.GameWorld

/**
 * How to respond to input
 * */
class ControlManager(
    private val world: GameWorld,
    private val inputManager: InputManager
) {
    var mode by mutableStateOf(ControlMode.CHARACTER)
        private set

    private var wasMoving = false

    private val playerPath = PathWalker(world.player) { world.groundFor(world.player) }

    /** Where the player is walking by itself, null if it is not. */
    val playerTarget: WorldPosition? get() = playerPath.target

    /**
     * Sends the player to [target] around obstacles, in any mode.
     * Moving the player with the keys cancels it, moving the camera does not.
     */
    fun walkPlayerTo(target: WorldPosition) = playerPath.goTo(target)

    fun update(deltaTime: Float) {
        val direction = inputManager.getDirection()

        if (direction != Offset.Zero) {
            onMove(direction, deltaTime)
            wasMoving = true
        } else if (wasMoving) {
            onStop()
            wasMoving = false
        }
        playerPath.update(deltaTime)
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

    /** Stops everything, including the walk to a point. */
    internal fun stop() {
        stopMovement()
        playerPath.stop()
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
                playerPath.stop()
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