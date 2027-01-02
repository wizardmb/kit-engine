package com.witerius.kit.sample

import androidx.compose.ui.geometry.Offset
import com.witerius.kit.engine.entities.Flagged
import com.witerius.kit.engine.entities.Flags
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.pathfinding.PathGround
import com.witerius.kit.engine.rendering.characters.BaseCharacter
import com.witerius.kit.engine.rendering.characters.BaseCharacterType
import com.witerius.kit.engine.world.meadow.MeadowGround
import com.witerius.kit.engine.world.meadow.MeadowLand
import kotlin.math.floor

private object RoundCat : BaseCharacterType

/** A round cat who stands on the meadow. What he says is in the editor, see [StoryExample]. */
internal class Kolobok(position: WorldPosition = PLACE) : BaseCharacter(position, DirectionWay.DOWN, moveSpeed = 1f), Flagged {
    override val entityId = ID
    override val flags = setOf(Flags.NPC, Flags.CREATURE)
    override val type: BaseCharacterType = RoundCat
    override val skin = KOLOBOK
    override val level = 1
    override val scale get() = skin.scale

    /** The same as [position], but may be read on any thread. */
    @Volatile
    var place = position
        private set

    /** The planet is closed, so after a whole lap the player meets him again. */
    fun stayNear(player: WorldPosition, side: Int) {
        val dx = side * floor((player.x - position.x) / side + .5f)
        val dy = side * floor((player.y - position.y) / side + .5f)
        if (dx == 0f && dy == 0f) return
        push(dx, dy)
        place = position
    }

    /** He is too heavy to be moved. */
    fun keepOut(player: BaseCharacter) {
        val way = player.position - position
        val distance = way.getDistance()
        if (distance >= CAT_RADIUS * 2) return
        val out = if (distance == 0f) Offset(0f, 1f) else way / distance
        player.push(out.x * (CAT_RADIUS * 2 - distance), out.y * (CAT_RADIUS * 2 - distance))
    }

    fun lookAt(other: WorldPosition) {
        move(other - position, 0f)
        stop()
    }

    companion object {
        /** The id in the editor. It must not change, because cards and events refer to it. */
        const val ID = "npc-unical_kolobok"
        const val NAME = "Kolobok"

        /** The cat comes this close, and the meeting begins by itself. */
        const val MEET_DISTANCE = 2f

        /** For the next meeting they have to part first. */
        const val LEAVE_DISTANCE = 4f

        /** Closer than for a meeting, so the meeting always comes first. */
        const val TALK_DISTANCE = 1.5f

        /** In sight of the place where KiT begins. */
        val PLACE = WorldPosition(-.5f, -.5f)
    }
}

internal operator fun WorldPosition.minus(other: WorldPosition) = Offset(x - other.x, y - other.y)

/** The middle of the nearest tile without water, if possible with dry land around it. Every seed gives another meadow. */
internal fun MeadowLand.dryPlaceNear(place: WorldPosition): WorldPosition {
    val x = floor(place.x).toInt()
    val y = floor(place.y).toInt()
    val ground = groundFor(place, CAT_RADIUS, KOLOBOK.mobility)
    fun isDry(x: Int, y: Int) = groundAt(x, y) != MeadowGround.WATER && ground.costAt(x, y) != PathGround.IMPASSABLE
    val tiles = (-SEARCH..SEARCH).flatMap { dy -> (-SEARCH..SEARCH).map { dx -> x + dx to y + dy } }
        .sortedBy { [tileX, tileY] -> (tileX - x) * (tileX - x) + (tileY - y) * (tileY - y) }
    val found = tiles.find { [tileX, tileY] -> (-1..1).all { dy -> (-1..1).all { dx -> isDry(tileX + dx, tileY + dy) } } }
        ?: tiles.find { [tileX, tileY] -> isDry(tileX, tileY) } ?: return place
    return WorldPosition(found.first + .5f, found.second + .5f)
}

/** How far a dry place is looked for, in tiles. */
private const val SEARCH = 12
