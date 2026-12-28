package kz.witerius.thewillbearer.engine.physics

import kz.witerius.thewillbearer.engine.movement.Passability

interface PhysicalObject {
    val isMovable: Boolean
    val passability: Passability
    val mass: Float
    val height: Float
}