package com.witerius.kit.engine.controls

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.input.InputManager
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.pathfinding.PathGround
import com.witerius.kit.engine.pathfinding.PathWalker
import com.witerius.kit.engine.rendering.characters.CharacterInt
import com.witerius.kit.engine.world.GameWorld
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot

/**
 * How to respond to input
 * */
class ControlManager(
    private val world: GameWorld,
    private val inputManager: InputManager
) {
    var mode by mutableStateOf(ControlMode.CHARACTER)
        private set

    /** Modes that the player may use. If the current one is no longer among them, the other one starts. */
    var modes: ControlModes = ControlModes.BOTH
        set(value) {
            field = value
            if (mode !in value) enable(value.first)
        }

    private var wasMoving = false

    private val playerPath = PathWalker(world.player) { world.groundFor(world.player) }

    private class Approach(
        val distance: Float, val farthest: Float, val onReach: () -> Unit,
        /** Where to walk, if it is not the place itself. */
        val standAt: WorldPosition? = null,
        val placeOf: () -> WorldPosition
    )

    private var approach: Approach? = null

    /** Where the player is walking by itself, null if it is not. */
    val playerTarget: WorldPosition? get() = playerPath.target

    /**
     * Sends the player to [target] around obstacles, in any mode.
     * Moving the player with the keys cancels it, moving the camera does not.
     */
    fun walkPlayerTo(target: WorldPosition) {
        approach = null
        playerPath.goTo(target)
    }

    /**
     * Sends the player after [character], even if it moves. At [distance] tiles between their positions
     * the player stops, turns to the character and [onReach] is called once.
     * Another walk, the movement keys and a pause cancel it, and so does a way that leads nowhere.
     */
    fun approach(character: CharacterInt, distance: Float, onReach: () -> Unit) = approach(distance, distance, onReach) { character.position }

    /**
     * The same for a [place] that stays where it is, for example for a heap. It may be closed for the player:
     * if the way ends before [distance], it is enough to be within [farthest].
     */
    fun approach(place: WorldPosition, distance: Float, farthest: Float = distance, onReach: () -> Unit) =
        approach(distance, farthest, onReach, standNear(place, farthest)) { place }

    /**
     * Null if the [place] itself is open. Otherwise an open tile within [distance] of it, rather in front of the player
     * than behind the place. The straight line to the place may be closed all the way, for example by a train that lies in front of a heap.
     */
    private fun standNear(place: WorldPosition, distance: Float): WorldPosition? {
        val ground = world.groundFor(world.player)
        fun isOpen(x: Int, y: Int) = ground.costAt(x, y) != PathGround.IMPASSABLE
        val middleX = floor(place.x).toInt()
        val middleY = floor(place.y).toInt()
        if (isOpen(middleX, middleY)) return null
        val reach = ceil(distance).toInt()
        val player = world.player.position
        fun left(from: WorldPosition, to: WorldPosition) = hypot(from.x - to.x, from.y - to.y)
        return (middleY - reach..middleY + reach).flatMap { y -> (middleX - reach..middleX + reach).map { x -> x to y } }
            .filter { [x, y] -> isOpen(x, y) }.map { [x, y] -> WorldPosition(x + .5f, y + .5f) }
            .filter { left(it, place) <= distance }
            .minByOrNull { left(it, place) * 1.5f + left(it, player) }
    }

    private fun approach(
        distance: Float, farthest: Float, onReach: () -> Unit, standAt: WorldPosition? = null, placeOf: () -> WorldPosition
    ) {
        require(distance.isFinite() && distance > 0f && farthest.isFinite() && farthest >= distance)
        playerPath.goTo(standAt ?: placeOf())
        approach = Approach(distance, farthest, onReach, standAt, placeOf)
    }

    fun update(deltaTime: Float) {
        val direction = world.camera.projection.onGround(inputManager.getDirection())

        if (direction != Offset.Zero) {
            onMove(direction, deltaTime)
            wasMoving = true
        } else if (wasMoving) {
            onStop()
            wasMoving = false
        }
        val approach = approach
        if (approach != null && reaches(approach, approach.distance)) return
        playerPath.update(deltaTime)
        if (playerPath.target != null) return
        // The way has ended.
        if (approach == null || !reaches(approach, approach.farthest)) this.approach = null
    }

    /** Returns true if the player has come within [distance] of the character or the place it was sent to. */
    private fun reaches(approach: Approach, distance: Float): Boolean {
        val player = world.player
        val target = approach.placeOf()
        val way = Offset(target.x - player.position.x, target.y - player.position.y)
        if (way.getDistance() > distance || player.isBusy) {
            if (playerPath.target != null) playerPath.moveTarget(approach.standAt ?: target)
            return false
        }
        stopPath()
        if (way != Offset.Zero) {
            player.move(way, 0f)
            player.stop()
        }
        approach.onReach()
        return true
    }

    private fun stopPath() {
        approach = null
        playerPath.stop()
    }

    /** Does nothing if [modes] has only one of them. */
    fun toggle() = enable(if (mode == ControlMode.CHARACTER) ControlMode.STRATEGY else ControlMode.CHARACTER)

    private fun enable(mode: ControlMode) = when (mode) {
        ControlMode.CHARACTER -> enableCharacter()
        ControlMode.STRATEGY -> enableStrategy()
    }

    /** Does nothing if it is not one of [modes]. */
    fun enableCharacter() {
        if (ControlMode.CHARACTER !in modes) return
        stopMovement()

        mode = ControlMode.CHARACTER
        world.camera.follow(world.player)
    }

    /** Does nothing if it is not one of [modes]. */
    fun enableStrategy() {
        if (ControlMode.STRATEGY !in modes) return
        stopMovement()

        mode = ControlMode.STRATEGY
        world.camera.stopFollowing()
    }

    /** Stops everything, including the walk to a point. */
    internal fun stop() {
        stopMovement()
        stopPath()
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
                stopPath()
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