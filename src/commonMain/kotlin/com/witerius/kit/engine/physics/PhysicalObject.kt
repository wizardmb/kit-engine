package com.witerius.kit.engine.physics

import com.witerius.kit.engine.movement.Passability

interface PhysicalObject {
    val isMovable: Boolean
    val passability: Passability
    val mass: Float
    val height: Float
}