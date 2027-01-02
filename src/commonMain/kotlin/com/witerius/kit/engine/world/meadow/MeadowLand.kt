package com.witerius.kit.engine.world.meadow

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.core.mapChunks
import com.witerius.kit.engine.generation.PeriodicNoise
import com.witerius.kit.engine.generation.hash
import com.witerius.kit.engine.generation.saltOf
import com.witerius.kit.engine.math.Projection
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.movement.Mobility
import com.witerius.kit.engine.pathfinding.ObstacleGround
import com.witerius.kit.engine.pathfinding.PathGround
import com.witerius.kit.engine.physics.LandMap
import com.witerius.kit.engine.physics.Obstacle
import com.witerius.kit.engine.physics.ObstacleMap
import com.witerius.kit.engine.rendering.characters.CharacterInt
import com.witerius.kit.engine.rendering.scenery.Scenery
import com.witerius.kit.engine.world.BiomeGroup
import com.witerius.kit.engine.world.WorldBiome
import com.witerius.kit.engine.world.WorldSettings
import kotlin.math.floor

/**
 * The world of [settings] built from [MeadowGround] and [MeadowThing]. Draw it with [drawMeadow] and [thingsIn].
 *
 * The planet is closed: everything repeats every [side] tiles, so a character can walk in one direction forever.
 * The world begins at (0, 0), in the middle of the map.
 *
 * Only what was pushed aside changes, and that lasts as long as this object.
 */
class MeadowLand(val settings: WorldSettings = MeadowWorld.standard) {

    /** A biome with its shares turned into parts of the way from 0 to 1. */
    private class Mix(biome: WorldBiome) {
        // The file may have parts that this version of the engine does not know.
        private val grounds = shares(biome.ground) { id -> MeadowGround.entries.find { it.name == id } }.ifEmpty { listOf(MeadowGround.GRASS to 1f) }
        private val nature = thingsOf(biome, BiomeGroup.NATURE)
        private val decor = thingsOf(biome, BiomeGroup.DECOR)
        private val natureDensity = if (nature.isEmpty()) 0 else biome.natureDensity
        private val decorDensity = if (decor.isEmpty()) 0 else biome.decorDensity

        /** Only one thing fits into a tile, so together they take at most all tiles. */
        private val room = maxOf(natureDensity + decorDensity, 100).toFloat()
        private val natureEnd = natureDensity / room
        private val decorEnd = (natureDensity + decorDensity) / room

        /** With grass around, nothing grows in water and on sand. */
        private val hasGreen = grounds.any { it.first.isGreen }

        /** With dry land around, decorations do not stand in water. */
        private val hasLand = grounds.any { it.first != MeadowGround.WATER }

        private fun thingsOf(biome: WorldBiome, group: BiomeGroup) =
            shares(biome.parts(group)) { id -> MeadowThing.entries.find { it.name == id && it.group == group } }

        fun groundAt(share: Float): MeadowGround = pick(grounds, share)

        /** What stands on a tile of [ground], or null. */
        fun thingAt(ground: MeadowGround, chance: Float, choice: Float): MeadowThing? = when {
            chance < natureEnd -> pick(nature, choice).takeIf { !it.isPlant || ground.isGreen || !hasGreen }
            chance < decorEnd -> pick(decor, choice).takeIf { ground != MeadowGround.WATER || !hasLand }
            else -> null
        }

        /** Each part with the end of its stretch. */
        private fun <T : Any> shares(parts: Map<String, Int>, find: (String) -> T?): List<Pair<T, Float>> {
            val known = parts.mapNotNull { [id, share] -> find(id)?.let { it to share } }.filter { it.second > 0 }
            val sum = known.sumOf { it.second }.toFloat()
            var end = 0
            return known.map { [part, share] ->
                end += share
                part to end / sum
            }
        }

        private fun <T> pick(parts: List<Pair<T, Float>>, at: Float): T = (parts.find { at < it.second } ?: parts.last()).first
    }

    /** One thing on the ground. [tile] is where it has grown. */
    private class Item(val kind: MeadowThing, val tile: Int, at: WorldPosition, mirrored: Boolean) {
        val scenery = Scenery(MeadowArt.sprite(kind), at, mirrored)
        var isMoved = false
    }

    private val size = settings.map.size

    /** Length of the planet in tiles. */
    val side = size * AREA

    private val salt = saltOf(settings.seed)

    private val biomes = ShortArray(side * side)
    private val grounds = ByteArray(side * side)

    /** [MeadowThing.ordinal], or [NOTHING]. */
    private val things = ByteArray(side * side)

    init {
        val patches = PeriodicNoise(salt + 1, side, 8)
        val patchAt = { tile: Int -> patches.noise(tile % side + .5f, tile / side + .5f) }
        // Noise is mostly near the middle. Its rank among the others makes shares of ground exact.
        val ranks = (side * side).let { count -> FloatArray(minOf(count, RANKS)) { patchAt((it.toLong() * count / minOf(count, RANKS)).toInt()) } }
        ranks.sort()

        val bends = listOf(2, 3).map { PeriodicNoise(salt + it, side, 32) }
        val ripples = listOf(4, 5).map { PeriodicNoise(salt + it, side, 8) }
        /** Where on the map a tile is. The shifts make borders of biomes winding. */
        fun areaOf(at: Float, x: Float, y: Float, axis: Int): Int {
            val shift = (bends[axis].noise(x, y) - .5f) * 32f + (ripples[axis].noise(x, y) - .5f) * 10f
            return floor((at + shift) / AREA + size / 2f).toInt().mod(size)
        }

        val mixes = settings.biomes.map(::Mix)
        val areas = settings.map.areas.flatten().map { id -> settings.biomes.indexOfFirst { it.id == id } }
        mapChunks(side, 16) { from, until ->
            for (row in from..<until) for (column in 0..<side) {
                val tile = row * side + column
                val x = column + .5f
                val y = row + .5f
                val biome = areas[areaOf(y, x, y, 1) * size + areaOf(x, x, y, 0)]
                val found = ranks.binarySearch(patchAt(tile))
                val ground = mixes[biome].groundAt((if (found < 0) -found - 1 else found) / ranks.size.toFloat())
                biomes[tile] = biome.toShort()
                grounds[tile] = ground.ordinal.toByte()
                things[tile] = (mixes[biome].thingAt(ground, hash(column, row, salt + 6), hash(column, row, salt + 7))?.ordinal ?: NOTHING).toByte()
            }
        }
    }

    private fun tileOf(x: Int, y: Int) = y.mod(side) * side + x.mod(side)

    fun biomeAt(x: Float, y: Float): WorldBiome = settings.biomes[biomes[tileOf(floor(x).toInt(), floor(y).toInt())].toInt()]

    /** Tile (x, y) covers the world from x to x + 1 and from y to y + 1. Safe to call on any thread. */
    fun groundAt(x: Int, y: Int): MeadowGround = MeadowGround.entries[grounds[tileOf(x, y)].toInt()]

    /** Null if everybody can enter every biome. */
    private val border = if (settings.biomes.all { it.isOpen }) null else LandMap(side) { x, y -> biomeAt(x, y).passableFor }

    private val rules = MeadowThing.entries.map { settings.rulesOf(it.name, MeadowWorld.standard) }

    /** Things that were seen, by their tiles. Keeps them the same from frame to frame. */
    private val items = HashMap<Long, Item>()
    private val moved = ArrayList<Item>()

    /** Tiles whose things were pushed away. */
    private val emptied = HashSet<Int>()
    private var revision = 0

    private fun itemAt(x: Int, y: Int): Item? {
        val tile = tileOf(x, y)
        val kind = things[tile].toInt()
        if (kind == NOTHING || tile in emptied) return null
        return items.getOrPut((x.toLong() shl 32) or (y.toLong() and 0xFFFFFFFFL)) {
            val at = WorldPosition(x + .2f + .6f * hash(tile, 0, salt + 8), y + .3f + .6f * hash(tile, 0, salt + 9))
            Item(MeadowThing.entries[kind], tile, at, hash(tile, 0, salt + 10) < .5f)
        }
    }

    private inline fun forEachItemIn(left: Int, top: Int, right: Int, bottom: Int, visit: (Item) -> Unit) {
        for (y in top..bottom) for (x in left..right) itemAt(x, y)?.let(visit)
        for (item in moved) {
            // The player may have gone around the planet, and now the thing lies on the next lap.
            val at = item.scenery.position
            val x = at.x + side * floor(((left + right + 1) / 2f - at.x) / side + .5f)
            val y = at.y + side * floor(((top + bottom + 1) / 2f - at.y) / side + .5f)
            if (x != at.x || y != at.y) item.scenery.position = WorldPosition(x, y)
            if (x >= left && y >= top && x < right + 1 && y < bottom + 1) visit(item)
        }
    }

    private var shown = emptyList<Scenery>()
    private var shownFor: List<Any>? = null

    /** Everything on the ground from far to near, for BaseGameField.sceneryIn. */
    fun thingsIn(viewport: Viewport): List<Scenery> {
        val view = listOf(viewport.startX, viewport.startY, viewport.endX, viewport.endY, viewport.projection, revision)
        if (view == shownFor) return shown
        if (items.size > MAX_ITEMS) items.clear()
        // A picture may be seen when its foot is already below the screen.
        val margin = (1 / viewport.projection.squash).toInt() + 1
        shown = buildList {
            forEachItemIn(viewport.startX - margin, viewport.startY - margin, viewport.endX + margin, viewport.endY + margin) { item ->
                // Corners of the area around a turned screen are far outside. One more tile for the way to the next update.
                if (viewport.isVisible(item.scenery.position, 3f)) add(item.scenery)
            }
        }.sortedBy { viewport.projection.depthOf(it.position.x, it.position.y) }
        shownFor = view
        return shown
    }

    /** Closes the biomes and the things that do not let the character through, for GameWorld.groundFor. */
    fun groundFor(from: WorldPosition, radius: Float, mobility: Mobility): PathGround =
        ObstacleGround(radius, mobility, border?.groundFor(from, mobility) ?: PathGround.Open, ::obstaclesIn)

    private fun obstaclesIn(left: Float, top: Float, right: Float, bottom: Float): List<Obstacle<Item>> = buildList {
        if (rules.all { it.isOpen }) return@buildList
        fun tile(value: Float) = floor(value).toInt()
        forEachItemIn(tile(left) - 1, tile(top) - 1, tile(right) + 1, tile(bottom) + 1) { item ->
            val rules = rules[item.kind.ordinal]
            val at = item.scenery.position
            if (!rules.isOpen) add(Obstacle(item, at.x, at.y, item.kind.radius, rules.passableFor))
        }
    }

    /**
     * Brings [character] back from where it cannot be. Call it after every step.
     *
     * @param from where it was after the previous call
     * @param radius of its body in tiles
     * @param mass if it is not 0, the character pushes aside what the author has made movable. Pass 0 if it stands still
     */
    fun keepOut(character: CharacterInt, from: WorldPosition, radius: Float, mobility: Mobility, mass: Float = 0f) {
        val at = character.position
        val near = obstaclesIn(at.x - REACH, at.y - REACH, at.x + REACH, at.y + REACH)
        if (near.isNotEmpty()) {
            val obstacles = ObstacleMap(near, maxOf(radius, MeadowThing.entries.maxOf { it.radius }))
            obstacles.pushOut(at, radius, mobility)?.let { push ->
                val item = push.obstacle.item
                var given = Offset.Zero
                if (mass > 0f && rules[item.kind.ordinal].isMovable) {
                    val share = mass / (mass + item.kind.mass)
                    given = pushItem(push.obstacle, obstacles, Offset(-push.dx, -push.dy) * share)
                }
                // The character follows the thing as far as it has given way.
                character.push(push.dx + given.x, push.dy + given.y)
            }
        }
        border?.stop(from, character.position, mobility)?.let {
            character.push(it.x - character.position.x, it.y - character.position.y)
        }
    }

    /** The thing slides along others and stays where it is if it is stuck between them. Returns how far it has moved. */
    private fun pushItem(obstacle: Obstacle<Item>, obstacles: ObstacleMap<Item>, way: Offset): Offset {
        val item = obstacle.item
        fun outOfOthers(way: Offset) =
            obstacles.pushOut(WorldPosition(obstacle.x + way.x, obstacle.y + way.y), obstacle.radius, Mobility.WALKER, except = item)
        val moves = outOfOthers(way)?.let { way + Offset(it.dx, it.dy) } ?: way
        if (outOfOthers(moves) != null) return Offset.Zero
        if (!item.isMoved) {
            item.isMoved = true
            emptied.add(item.tile)
            moved.add(item)
        }
        item.scenery.position = WorldPosition(obstacle.x + moves.x, obstacle.y + moves.y)
        revision++
        return moves
    }

    private companion object {
        /** Side of an area of the map in tiles. Sizes of all spots of noise divide it. */
        const val AREA = 64
        const val RANKS = 1 shl 14
        const val NOTHING = -1
        const val MAX_ITEMS = 20_000

        /** How far around a character things are looked for, in tiles. */
        const val REACH = 2f
    }
}
