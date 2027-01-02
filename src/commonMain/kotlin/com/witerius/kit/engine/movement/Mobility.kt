package com.witerius.kit.engine.movement

enum class Mobility(
    val types: Set<MovementType>
) {
    WALKER(setOf(MovementType.WALK)),
    JUMPER(setOf(MovementType.WALK, MovementType.JUMP)),
    FLYER(setOf(MovementType.FLY)),
    AMPHIBIAN(setOf(MovementType.WALK, MovementType.SWIM)),
    SWIMMER(setOf(MovementType.SWIM)),
    DIGGER(setOf(MovementType.WALK, MovementType.BURROW));

    /** How it moves most of the time, without jumping or burrowing. */
    val usual: MovementType get() = types.first()

    /** The ways it can keep to for long. A leap is not one of them: it ends on the ground, where there must be a place to stand. */
    val lasting: Set<MovementType> = types - MovementType.JUMP

    internal val lastingBits = lasting.bits
}