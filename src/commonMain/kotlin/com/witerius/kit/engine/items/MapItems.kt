package com.witerius.kit.engine.items

import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.narrative.NarrativeRunner
import com.witerius.kit.engine.rendering.scenery.Scenery
import com.witerius.kit.engine.rendering.scenery.ScenerySprite
import kotlin.math.floor
import kotlinx.serialization.Serializable

/**
 * An item that lies on the map until the player takes it. The list of them is `map-items.json` of the narrative folder.
 *
 * @param id of this very place. Several places may have the same [item]. It must not change later, because saved games refer to it
 * @param item id from the catalog
 * @param isHidden it is not seen and is not picked up in passing, for example inside a heap. The game gives it when the heap is searched
 */
@Serializable
data class MapItem(
    val id: String,
    val item: String,
    val x: Float,
    val y: Float,
    val amount: Int = 1,
    val isHidden: Boolean = false
) {
    val position: WorldPosition get() = WorldPosition(x, y)
}

/** What is wrong with the list, or null. */
internal fun List<MapItem>.problem(): String? {
    groupBy { it.id.lowercase() }.values.find { it.size > 1 }?.let { return "\"${it.first().id}\" is listed twice" }
    find { it.amount < 1 }?.let { return "\"${it.id}\" has the amount ${it.amount}" }
    find { !it.x.isFinite() || !it.y.isFinite() }?.let { return "\"${it.id}\" has no place" }
    return null
}

/**
 * Items on the map of an open game. The [runner] remembers what has been taken, so a game that saves its records
 * does not have to save anything else, and a taken item never comes back.
 * ```
 * override fun update(deltaTime: Float) {
 *     mapItems.takeNear(world.player.position)
 * }
 * ```
 * Use it on the UI thread.
 *
 * @param all from NarrativeStore.loadMapItems
 * @param side length of a closed planet in tiles, where everything repeats. Null if the world is not closed
 */
class MapItems(val all: List<MapItem>, private val runner: NarrativeRunner, private val side: Int? = null) {

    private val scenery = HashMap<String, Scenery>()

    /** What still lies there, the hidden ones too. */
    val left: List<MapItem> get() = all.filter { !runner.isTaken(it) }

    /** What lies within [distance] tiles of [position], the nearest first. Either the ones that are seen or the hidden ones. */
    fun near(position: WorldPosition, distance: Float, isHidden: Boolean = false): List<MapItem> =
        left.filter { it.isHidden == isHidden }.map { it to squaredDistance(placeNear(it, position), position) }
            .filter { it.second <= distance * distance }.sortedBy { it.second }.map { it.first }

    /** Gives the player everything that is seen within [distance] tiles. Call it after every step. Returns what was taken. */
    fun takeNear(position: WorldPosition, distance: Float = TAKE_DISTANCE): List<MapItem> = near(position, distance).filter(::take)

    /** Gives the item to the player wherever it lies, also a hidden one. Returns false if it was taken before. */
    fun take(item: MapItem): Boolean = runner.take(item)

    /**
     * Pictures of the items that are seen, for BaseGameField.sceneryIn. The [Scenery.subject] of each is its [MapItem]. Put them among the other things with
     * [com.witerius.kit.engine.rendering.scenery.mergedByDepth].
     *
     * @param spriteOf the picture by the id of the item from the catalog, see [com.witerius.kit.engine.rendering.scenery.itemSprite].
     * Null while there is none
     */
    fun sceneryIn(viewport: Viewport, spriteOf: (itemId: String) -> ScenerySprite?): List<Scenery> {
        val middle = WorldPosition(viewport.cameraPosition.x, viewport.cameraPosition.y)
        return left.filter { !it.isHidden }.mapNotNull { item ->
            val sprite = spriteOf(item.item) ?: return@mapNotNull null
            val place = placeNear(item, middle)
            if (!viewport.isVisible(place, MARGIN)) return@mapNotNull null
            val known = scenery[item.id]?.takeIf { it.sprite === sprite } ?: Scenery(sprite, place, subject = item).also { scenery[item.id] = it }
            known.also { it.position = place }
        }.sortedBy { viewport.projection.depthOf(it.position.x, it.position.y) }
    }

    /** On a closed planet, the nearest of all the places where the item is seen. */
    private fun placeNear(item: MapItem, position: WorldPosition): WorldPosition {
        val side = side ?: return item.position
        fun near(at: Float, other: Float) = at + side * floor((other - at) / side + .5f)
        return WorldPosition(near(item.x, position.x), near(item.y, position.y))
    }

    private fun squaredDistance(a: WorldPosition, b: WorldPosition): Float = (a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y)

    companion object {
        /** How close the player has to come to pick up an item, in tiles. */
        const val TAKE_DISTANCE = .7f

        /** The picture stands higher than the place. */
        private const val MARGIN = 2f
    }
}
