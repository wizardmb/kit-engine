package com.witerius.kit.engine.world

import com.witerius.kit.engine.camera.GameCamera
import com.witerius.kit.engine.fog.FogOfWar
import com.witerius.kit.engine.fog.FogRevealer
import com.witerius.kit.engine.pathfinding.PathGround
import com.witerius.kit.engine.rendering.characters.BaseCharacter
import com.witerius.kit.engine.rendering.characters.CharacterInt

interface GameWorld {
    val camera: GameCamera
    val player: BaseCharacter

    /** What [character] has to walk around at the moment. Asked before every search for a path. */
    fun groundFor(character: CharacterInt): PathGround = PathGround.Open

    /** Covers what the player has not seen. Null if everything is open. */
    val fog: FogOfWar? get() = null

    /**
     * Who lifts the [fog] besides the [player]: soldiers, buildings and so on. It may contain the player too.
     * Read on every frame, so return a ready list with only those who can do it.
     */
    val revealers: List<FogRevealer> get() = emptyList()
}