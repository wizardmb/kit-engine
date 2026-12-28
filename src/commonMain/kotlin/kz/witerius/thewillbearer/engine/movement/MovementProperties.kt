package kz.witerius.thewillbearer.engine.movement

data class MovementProperties(
    override val mobility: Mobility = Mobility.WALKER,
    override val movementSpeed: Float = 3f,
    override val jumpHeight: Float = 0f,
    override val jumpDistance: Float = 0f,
    override val flightHeight: Float = 0f,
    override val pushingForce: Float = 0f
) : Mobile