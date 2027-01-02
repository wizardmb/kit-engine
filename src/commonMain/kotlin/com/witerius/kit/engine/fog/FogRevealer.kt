package com.witerius.kit.engine.fog

import com.witerius.kit.engine.entities.Positionable

/**
 * Anyone or anything that lifts the fog of war around its position: a hero, a soldier, a watchtower.
 * Implement it and return the object from GameWorld.revealers, the field does the rest.
 * ```
 * class Watchtower(override val position: WorldPosition) : FogRevealer {
 *     override val revealsAs = FogRevealer.Kind.BUILDING
 * }
 *
 * class Soldier : BaseCharacter(...), FogRevealer {
 *     var isHired by mutableStateOf(false)
 *     override val revealsAs get() = if (isHired) FogRevealer.Kind.ALLY else null
 * }
 * ```
 */
interface FogRevealer : Positionable {
    /** As whom it lifts the fog. Null if it does not do that now, for example while it is not on the side of the player. Asked on every frame. */
    val revealsAs: Kind?

    enum class Kind {
        /** Lifts the fog always. */
        HERO,

        /** Only if [FogSettings.allies] is on. */
        ALLY,

        /** A building of the player or of an ally, only if [FogSettings.buildings] is on. */
        BUILDING
    }
}
