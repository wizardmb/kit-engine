package kz.witerius.thewillbearer.engine.movement

enum class Mobility(
    val types: Set<MovementType>
) {
    WALKER(setOf(MovementType.WALK)),
    JUMPER(setOf(MovementType.WALK, MovementType.JUMP)),
    FLYER(setOf(MovementType.FLY)),
    AMPHIBIAN(setOf(MovementType.WALK, MovementType.SWIM)),
    SWIMMER(setOf(MovementType.SWIM)),
    DIGGER(setOf(MovementType.WALK, MovementType.BURROW))
}