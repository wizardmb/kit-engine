package com.witerius.kit.engine.pathfinding

import com.witerius.kit.engine.math.WorldPosition
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * Finds a way over tiles with A* and straightens it. The world may be endless. Not thread-safe.
 *
 * @param maxTiles how many tiles one search may examine. It limits the time spent on targets that cannot be reached
 */
class PathFinder(private val maxTiles: Int = 5_000) {
    init {
        require(maxTiles > 0)
    }

    // Examined and discovered tiles of the current search.
    private val indexOf = HashMap<Long, Int>()
    private var tileX = IntArray(256)
    private var tileY = IntArray(256)
    private var spent = FloatArray(256)
    private var parent = IntArray(256)
    private var isDone = BooleanArray(256)
    private var count = 0

    // Binary heap of tiles to examine. A tile may be there twice, then the worse entry is skipped.
    private var heapTile = IntArray(256)
    private var heapCost = FloatArray(256)
    private var heapSize = 0

    /**
     * Points to walk through in straight lines, without [from]. The last one is [to], or the reachable tile
     * closest to it if there is no way or it is too far for one search. Empty if it is impossible to get any closer.
     * If [to] itself is closed, the way leads to the first open tile in front of it.
     */
    fun find(from: WorldPosition, to: WorldPosition, ground: PathGround = PathGround.Open): List<WorldPosition> {
        require(from.x.isFinite() && from.y.isFinite() && to.x.isFinite() && to.y.isFinite())
        if (isStraightWayFree(from, to, ground)) return listOf(to)

        val goal = openTowards(to, from, ground)
        // The walker already stands in front of the closed place.
        if (goal !== to && tile(goal.x) == tile(from.x) && tile(goal.y) == tile(from.y)) return emptyList()
        val goalX = tile(goal.x)
        val goalY = tile(goal.y)
        val end = search(tile(from.x), tile(from.y), goalX, goalY, ground)
        val points = ArrayList<WorldPosition>()
        var at = end
        // The start is the only tile without a parent. The walker is already there.
        while (parent[at] >= 0) {
            val isGoal = tileX[at] == goalX && tileY[at] == goalY
            points.add(if (isGoal) goal else WorldPosition(tileX[at] + .5f, tileY[at] + .5f))
            at = parent[at]
        }
        points.reverse()
        return straighten(from, points, ground)
    }

    /**
     * [to], or the center of the first open tile on the line from it back to [from]. Without this, a search for a point
     * in a large closed land would look through everything around it.
     */
    private fun openTowards(to: WorldPosition, from: WorldPosition, ground: PathGround): WorldPosition {
        if (ground.costAt(tile(to.x), tile(to.y)) != PathGround.IMPASSABLE) return to
        val dx = from.x - to.x
        val dy = from.y - to.y
        val steps = ceil(maxOf(abs(dx), abs(dy))).toInt()
        for (step in 1..<steps) {
            val x = tile(to.x + dx * step / steps)
            val y = tile(to.y + dy * step / steps)
            if (ground.costAt(x, y) != PathGround.IMPASSABLE) return WorldPosition(x + .5f, y + .5f)
        }
        // Its own tile does not count: the walker may stand at the very border.
        return WorldPosition(tile(from.x) + .5f, tile(from.y) + .5f)
    }

    /** Returns the goal, or the examined tile closest to it. */
    private fun search(startX: Int, startY: Int, goalX: Int, goalY: Int, ground: PathGround): Int {
        indexOf.clear()
        count = 0
        heapSize = 0
        var closest = discover(startX, startY)
        var closestLeft = distance(goalX - startX, goalY - startY)
        spent[closest] = 0f
        push(closest, closestLeft)
        var examined = 0
        // Whoever is pressed into a corner may have only a diagonal way out.
        val isPressed = ground.costAt(startX, startY) == PathGround.IMPASSABLE
        while (heapSize > 0 && examined < maxTiles) {
            val current = pop()
            if (isDone[current]) continue
            isDone[current] = true
            examined++
            val x = tileX[current]
            val y = tileY[current]
            val left = distance(goalX - x, goalY - y)
            if (left < closestLeft) {
                closest = current
                closestLeft = left
            }
            if (x == goalX && y == goalY) break
            for (dy in -1..1) for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val cost = ground.costAt(x + dx, y + dy)
                if (cost == PathGround.IMPASSABLE) continue
                val isDiagonal = dx != 0 && dy != 0
                // Do not squeeze past the corner of an impassable tile.
                if (isDiagonal && !(isPressed && parent[current] < 0) && (ground.costAt(x + dx, y) == PathGround.IMPASSABLE ||
                            ground.costAt(x, y + dy) == PathGround.IMPASSABLE)
                ) continue
                val next = indexOf[tileKey(x + dx, y + dy)] ?: discover(x + dx, y + dy)
                val total = spent[current] + if (isDiagonal) cost * DIAGONAL else cost
                if (isDone[next] || total >= spent[next]) continue
                spent[next] = total
                parent[next] = current
                // Slightly overestimated: among equally short ways the search follows one instead of all.
                push(next, total + distance(goalX - x - dx, goalY - y - dy) * 1.001f)
            }
        }
        return closest
    }

    /** Drops the points that can be passed by on free ground. */
    private fun straighten(from: WorldPosition, points: List<WorldPosition>, ground: PathGround): List<WorldPosition> {
        val path = ArrayList<WorldPosition>()
        var last = from
        for (i in points.indices) {
            if (i == points.lastIndex || !isStraightWayFree(last, points[i + 1], ground)) {
                last = points[i]
                path.add(last)
            }
        }
        return path
    }

    /** Checks every tile the line touches, except the first one: the walker stands there anyway. */
    private fun isStraightWayFree(from: WorldPosition, to: WorldPosition, ground: PathGround): Boolean {
        var x = tile(from.x)
        var y = tile(from.y)
        val endX = tile(to.x)
        val endY = tile(to.y)
        val dx = to.x - from.x
        val dy = to.y - from.y
        val stepX = sign(dx).toInt()
        val stepY = sign(dy).toInt()
        // Parts of the line until the next vertical and horizontal border of tiles.
        var nextX = ((if (stepX > 0) x + 1 else x) - from.x) / dx
        var nextY = ((if (stepY > 0) y + 1 else y) - from.y) / dy
        while (x != endX || y != endY) {
            if (x != endX && y != endY && abs(nextX - nextY) < 1e-5f) {
                // Exactly through a corner: both tiles next to it are touched too.
                if (!ground.isFree(x + stepX, y) || !ground.isFree(x, y + stepY)) return false
                x += stepX
                y += stepY
                nextX += abs(1f / dx)
                nextY += abs(1f / dy)
            } else if (y == endY || (x != endX && nextX < nextY)) {
                x += stepX
                nextX += abs(1f / dx)
            } else {
                y += stepY
                nextY += abs(1f / dy)
            }
            if (!ground.isFree(x, y)) return false
        }
        return true
    }

    private fun PathGround.isFree(x: Int, y: Int) = costAt(x, y) <= PathGround.FREE

    private fun discover(x: Int, y: Int): Int {
        if (count == tileX.size) {
            val size = count * 2
            tileX = tileX.copyOf(size)
            tileY = tileY.copyOf(size)
            spent = spent.copyOf(size)
            parent = parent.copyOf(size)
            isDone = isDone.copyOf(size)
        }
        val index = count++
        tileX[index] = x
        tileY[index] = y
        spent[index] = Float.POSITIVE_INFINITY
        parent[index] = -1
        isDone[index] = false
        indexOf[tileKey(x, y)] = index
        return index
    }

    private fun push(tile: Int, cost: Float) {
        if (heapSize == heapTile.size) {
            heapTile = heapTile.copyOf(heapSize * 2)
            heapCost = heapCost.copyOf(heapSize * 2)
        }
        var at = heapSize++
        while (at > 0) {
            val up = (at - 1) / 2
            if (heapCost[up] <= cost) break
            heapTile[at] = heapTile[up]
            heapCost[at] = heapCost[up]
            at = up
        }
        heapTile[at] = tile
        heapCost[at] = cost
    }

    private fun pop(): Int {
        val top = heapTile[0]
        val tile = heapTile[--heapSize]
        val cost = heapCost[heapSize]
        var at = 0
        while (true) {
            var down = at * 2 + 1
            if (down >= heapSize) break
            if (down + 1 < heapSize && heapCost[down + 1] < heapCost[down]) down++
            if (heapCost[down] >= cost) break
            heapTile[at] = heapTile[down]
            heapCost[at] = heapCost[down]
            at = down
        }
        heapTile[at] = tile
        heapCost[at] = cost
        return top
    }

    private fun tile(value: Float) = floor(value).toInt()

    /** Length of the shortest way on free ground in steps to the eight neighbours. */
    private fun distance(dx: Int, dy: Int): Float {
        val x = abs(dx)
        val y = abs(dy)
        return maxOf(x, y) + (DIAGONAL - 1f) * minOf(x, y)
    }

    private companion object {
        val DIAGONAL = sqrt(2f)
    }
}
