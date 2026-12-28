package com.witerius.kit.engine.world

import com.witerius.kit.engine.camera.GameCamera
import com.witerius.kit.engine.rendering.characters.BaseCharacter

interface GameWorld {
    val camera: GameCamera
    val player: BaseCharacter
}