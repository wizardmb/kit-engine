package kz.witerius.thewillbearer.engine.movement

interface Mobile {
    val mobility: Mobility

    val movementSpeed: Float
    val jumpHeight: Float
    val jumpDistance: Float
    val flightHeight: Float
    val pushingForce: Float
}
