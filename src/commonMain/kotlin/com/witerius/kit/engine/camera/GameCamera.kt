package com.witerius.kit.engine.camera

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.witerius.kit.engine.entities.Positionable
import com.witerius.kit.engine.math.Projection
import com.witerius.kit.engine.math.Viewport
import kotlin.math.exp

/**
 * Where the camera looks and how it moves
 *
 * moveSpeed	15f     Free camera speed in tiles per second
 * followSpeed	5f	    How fast the camera catches up with the character
 * zoom	        1f	    Current zoom level
 * target	    null	Object the camera follows
 *
 * projection		    How the ground is seen, straight from above by default
 *
 *  followSpeed.
 * - 2f: strong lag.
 * - 5f: smooth following.
 * - 10f: fast following.
 * - 20f: almost instant.
 * */
class GameCamera(projection: Projection = Projection.TOP_DOWN) {

    /** A new [Projection.squash] makes the game draw all character animations again, so do not change it smoothly. */
    var projection by mutableStateOf(projection)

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
            cellSize = cellSize * zoom,
            projection = projection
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