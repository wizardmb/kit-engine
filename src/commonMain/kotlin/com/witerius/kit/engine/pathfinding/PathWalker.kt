package com.witerius.kit.engine.pathfinding

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.rendering.characters.CharacterInt

/**
 * Leads one character to a point around obstacles. Searches again while walking, because others move too.
 *
 * Lets a character finish its leap first, see [CharacterInt.isBusy].
 * Gives up at the closest reachable place, or when something holds the character still.
 *
 * @param groundOf called before every search, about twice a second
 */
class PathWalker(
    private val character: CharacterInt,
    private val finder: PathFinder = PathFinder(),
    private val groundOf: () -> PathGround
) {
    /** Where the character is going, null if it is not. */
    var target: WorldPosition? = null
        private set

    private var path = emptyList<WorldPosition>()
    private var next = 0
    private var direction = Offset.Zero
    private var untilSearch = 0f

    private var checkpoint = character.position
    private var untilCheck = 0f

    /** From the [checkpoint]. */
    private var farthest = 0f

    fun goTo(target: WorldPosition) {
        require(target.x.isFinite() && target.y.isFinite())
        this.target = target
        untilSearch = 0f
        startCheck()
    }

    /** The place to reach has moved, for example with the character that stands there. The next search takes it into account. */
    fun moveTarget(target: WorldPosition) {
        checkNotNull(this.target) { "There is nowhere to go, call goTo first" }
        require(target.x.isFinite() && target.y.isFinite())
        this.target = target
    }

    /** Forgets the target and stops the character. Does nothing if it is not going anywhere. */
    fun stop() {
        if (target == null) return
        target = null
        path = emptyList()
        direction = Offset.Zero
        character.stop()
    }

    /** Returns true if the character was moving. Update any spatial index of positions in that case. */
    fun update(deltaTime: Float): Boolean {
        val target = target ?: return false
        if (!character.isBusy || direction == Offset.Zero) {
            untilSearch -= deltaTime
            untilCheck -= deltaTime
            if (isHeld()) {
                stop()
                return false
            }
            if (untilSearch <= 0f) search(target)
            skipReached()
            // The end of an incomplete path: maybe the rest can be found from here.
            if (next == path.size && path.lastOrNull() != target) {
                search(target)
                skipReached()
            }
            if (next == path.size) {
                stop()
                return false
            }
            direction = character.position.to(path[next])
        }
        character.move(direction, deltaTime)
        return true
    }

    private fun search(target: WorldPosition) {
        path = finder.find(character.position, target, groundOf())
        next = 0
        direction = Offset.Zero
        untilSearch = SEARCH_PERIOD
    }

    private fun skipReached() {
        while (next < path.size) {
            val left = character.position.to(path[next])
            // A step is rarely exact: the point is also reached once it is behind.
            val isBehind = direction != Offset.Zero && left.x * direction.x + left.y * direction.y <= 0f
            if (!isBehind && left.getDistance() > REACHED) return
            next++
            direction = Offset.Zero
        }
    }

    /**
     * The farthest point counts, not the last one: in a moving crowd the best way changes,
     * and the character may walk back to where it was a second ago.
     */
    private fun isHeld(): Boolean {
        farthest = maxOf(farthest, checkpoint.to(character.position).getDistance())
        if (untilCheck > 0f) return false
        val isHeld = farthest < MIN_PROGRESS
        startCheck()
        return isHeld
    }

    private fun startCheck() {
        checkpoint = character.position
        farthest = 0f
        untilCheck = CHECK_PERIOD
    }

    private fun WorldPosition.to(other: WorldPosition) = Offset(other.x - x, other.y - y)

    private companion object {
        const val SEARCH_PERIOD = .5f
        const val CHECK_PERIOD = 1f

        /** In tiles per [CHECK_PERIOD]. */
        const val MIN_PROGRESS = .1f
        const val REACHED = .05f
    }
}
