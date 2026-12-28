package kz.witerius.thewillbearer.engine.world

import kz.witerius.thewillbearer.engine.camera.GameCamera
import kz.witerius.thewillbearer.engine.rendering.characters.BaseCharacter

interface GameWorld {
    val camera: GameCamera
    val player: BaseCharacter
}