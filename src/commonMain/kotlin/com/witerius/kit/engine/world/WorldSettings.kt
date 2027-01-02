package com.witerius.kit.engine.world

import com.witerius.kit.engine.math.Projection
import com.witerius.kit.engine.movement.MovementType
import kotlin.math.abs
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** From where the player sees the field. */
@Serializable
enum class WorldView(val projection: Projection) {
    /** Diamonds twice as wide as they are high. */
    ISOMETRIC(Projection.ISOMETRIC),
    /** Tiles that are half as high as they are wide. */
    SQUASHED(Projection(squash = .5f)),
    TOP_DOWN(Projection.TOP_DOWN)
}

enum class BiomeGroup {
    /** What the ground itself is made of. It covers everything, so a biome has at least one part of it. */
    GROUND,
    /** What grows and lies there by itself. */
    NATURE,
    /** Everything else. */
    DECOR
}

/**
 * One kind of land. Parts are ids of what the game can draw, with their shares in percent.
 * The shares of a group add up to 100, and the densities tell how much of the land the whole group takes.
 */
@Serializable
data class WorldBiome(
    /** It has the same rules as ids of the narrative. */
    val id: String,
    /** By codes of languages. */
    val names: Map<String, String> = emptyMap(),
    val ground: Map<String, Int>,
    val nature: Map<String, Int> = emptyMap(),
    val decor: Map<String, Int> = emptyMap(),
    val natureDensity: Int = 15,
    val decorDensity: Int = 3,
    /** Who can enter, some of [ObstacleRules.WAYS]. A character passes if it can move in at least one of them. */
    val passableFor: Set<MovementType> = ObstacleRules.WAYS
) {
    /** Everybody can enter. */
    val isOpen: Boolean get() = passableFor.containsAll(ObstacleRules.WAYS)

    fun parts(group: BiomeGroup): Map<String, Int> = when (group) {
        BiomeGroup.GROUND -> ground
        BiomeGroup.NATURE -> nature
        BiomeGroup.DECOR -> decor
    }

    fun with(group: BiomeGroup, parts: Map<String, Int>): WorldBiome = when (group) {
        BiomeGroup.GROUND -> copy(ground = parts)
        BiomeGroup.NATURE -> copy(nature = parts)
        BiomeGroup.DECOR -> copy(decor = parts)
    }

    fun density(group: BiomeGroup): Int = when (group) {
        BiomeGroup.GROUND -> 100
        BiomeGroup.NATURE -> natureDensity
        BiomeGroup.DECOR -> decorDensity
    }

    fun withDensity(group: BiomeGroup, density: Int): WorldBiome = when (group) {
        BiomeGroup.GROUND -> this
        BiomeGroup.NATURE -> copy(natureDensity = density)
        BiomeGroup.DECOR -> copy(decorDensity = density)
    }

    /** The first of [codes] that has a name gives it. Without names it is the id. */
    fun name(codes: List<String>): String = codes.firstNotNullOfOrNull { code -> names[code]?.takeIf { it.isNotBlank() } } ?: id

    internal fun problem(): String? = when {
        ground.values.sum() <= 0 -> "has no ground"
        BiomeGroup.entries.any { group -> parts(group).values.any { it !in 0..100 } } -> "has a share that is not from 0 to 100"
        natureDensity !in 0..100 || decorDensity !in 0..100 -> "has a density that is not from 0 to 100"
        else -> null
    }
}

/**
 * A map of square areas, each with one biome. The planet is closed: behind the last area is the first one.
 * The middle area is where the game begins, so the number of areas on a side is odd.
 *
 * @param areas ids of biomes in rows from north to south
 */
@Serializable
data class PlanetMap(val areas: List<List<String>>) {
    val size: Int get() = areas.size

    fun with(x: Int, y: Int, biome: String): PlanetMap =
        PlanetMap(areas.mapIndexed { row, ids -> if (row != y) ids else ids.mapIndexed { column, id -> if (column == x) biome else id } })

    fun replaced(from: String, to: String): PlanetMap = PlanetMap(areas.map { row -> row.map { if (it == from) to else it } })

    fun count(biome: String): Int = areas.sumOf { row -> row.count { it == biome } }

    /** Grows or shrinks on all sides. New areas continue the nearest old ones. */
    fun resized(size: Int): PlanetMap {
        val shift = (size - this.size) / 2
        return of(size) { x, y -> areas[(y - shift).coerceIn(areas.indices)][(x - shift).coerceIn(areas.indices)] }
    }

    internal fun problem(biomes: Set<String>): String? = when {
        size !in SIZES || areas.any { it.size != size } -> "the map has to be a square with a side of ${SIZES.joinToString()} areas"
        else -> areas.flatten().find { it !in biomes }?.let { "the map has an unknown biome \"$it\"" }
    }

    companion object {
        /** How many areas there can be on a side. */
        val SIZES = listOf(3, 5, 7, 9, 11)

        fun of(size: Int, biome: (x: Int, y: Int) -> String): PlanetMap = PlanetMap(List(size) { y -> List(size) { x -> biome(x, y) } })

        /** All [biomes] get about the same number of areas. */
        fun random(size: Int, biomes: List<String>, random: Random = Random.Default): PlanetMap {
            val order = biomes.shuffled(random)
            val areas = List(size * size) { order[it % order.size] }.shuffled(random)
            return of(size) { x, y -> areas[y * size + x] }
        }
    }
}

/**
 * How a thing on the ground gets in the way. It is the same in all biomes.
 *
 * @param passableFor some of [WAYS]. A character passes if it can move in at least one of them
 * @param isMovable the player can push it aside
 */
@Serializable
data class ObstacleRules(val passableFor: Set<MovementType> = WAYS, val isMovable: Boolean = false) {

    /** In nobody's way. */
    val isOpen: Boolean get() = passableFor.containsAll(WAYS)

    companion object {
        /** All ways to get through a place, see Mobility.lasting. */
        val WAYS: Set<MovementType> = linkedSetOf(MovementType.WALK, MovementType.SWIM, MovementType.FLY, MovementType.BURROW)
    }
}

/**
 * What the world looks like, `world.json` of the narrative folder. The author sets it up in the editor.
 *
 * @param obstacles by ids of nature and decorations. Things that are not here follow the rules of the standard world
 * @param seed what grows where and how borders of biomes wind. It has a file of its own, because `world.json` appears only
 * after the author has changed something, see NarrativeStore.openWorld. With 0 the world is always the same, for tests and previews
 */
@Serializable
data class WorldSettings(
    val view: WorldView = WorldView.ISOMETRIC,
    val biomes: List<WorldBiome>,
    val map: PlanetMap,
    val obstacles: Map<String, ObstacleRules> = emptyMap(),
    @Transient val seed: Long = 0
) {

    fun biome(id: String): WorldBiome? = biomes.find { it.id == id }

    /** Replaces the biome with the same id. */
    fun with(biome: WorldBiome): WorldSettings = copy(biomes = biomes.map { if (it.id == biome.id) biome else it })

    /** How the thing [id] gets in the way, if [standard] is the world until the author changes it. */
    fun rulesOf(id: String, standard: WorldSettings): ObstacleRules = obstacles[id] ?: standard.obstacles[id] ?: ObstacleRules()

    /** Areas of the deleted biome become [replacement]. */
    fun without(id: String, replacement: String): WorldSettings =
        copy(biomes = biomes.filter { it.id != id }, map = map.replaced(id, replacement))

    /** Lays biomes out over the map at random. The game still begins in the same biome, because others may be closed to the hero. */
    fun shuffled(random: Random = Random.Default): WorldSettings {
        val middle = map.size / 2
        return copy(map = PlanetMap.random(map.size, biomes.map { it.id }, random).with(middle, middle, map.areas[middle][middle]))
    }

    /** What is wrong with the settings, or null. */
    fun problem(): String? {
        if (biomes.isEmpty()) return "there are no biomes"
        if (biomes.distinctBy { it.id.lowercase() }.size != biomes.size) return "a biome is listed twice"
        for (biome in biomes) biome.problem()?.let { return "biome \"${biome.id}\" $it" }
        return map.problem(biomes.map { it.id }.toSet())
    }
}

/**
 * Gives [id] the [share] and changes the others in proportion, so that all of them add up to 100.
 * The only part always has 100.
 */
fun Map<String, Int>.withShare(id: String, share: Int): Map<String, Int> {
    val others = filterKeys { it != id }
    if (others.isEmpty()) return mapOf(id to 100)
    val scaled = others.scaledTo(100 - share.coerceIn(0, 100))
    // Keeps the order.
    return (if (id in this) keys else keys + id).associateWith { scaled[it] ?: share.coerceIn(0, 100) }
}

fun Map<String, Int>.withoutPart(id: String): Map<String, Int> = (this - id).scaledTo(100)

private fun Map<String, Int>.scaledTo(total: Int): Map<String, Int> {
    if (isEmpty()) return this
    val sum = values.sum()
    val exact = mapValues { if (sum == 0) total.toFloat() / size else it.value * total.toFloat() / sum }
    val result = exact.mapValues { it.value.toInt() }.toMutableMap()
    // Rounding down leaves a few percent. They go to those who lost the most.
    val left = total - result.values.sum()
    for (key in keys.sortedByDescending { abs(exact.getValue(it) - result.getValue(it)) }.take(left)) result[key] = result.getValue(key) + 1
    return result
}
