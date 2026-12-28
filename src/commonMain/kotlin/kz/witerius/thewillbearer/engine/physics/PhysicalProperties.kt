package kz.witerius.thewillbearer.engine.physics

import kz.witerius.thewillbearer.engine.movement.Passability

data class PhysicalProperties(
    override val isMovable: Boolean = true,
    override val passability: Passability = Passability.GROUND_UNIT,
    override val mass: Float = 1f,
    override val height: Float = 1f
) : PhysicalObject