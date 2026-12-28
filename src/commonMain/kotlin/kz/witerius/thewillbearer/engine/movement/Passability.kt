package kz.witerius.thewillbearer.engine.movement

enum class Passability(
    val types: Set<MovementType>
) {
    GROUND_UNIT(
        setOf(MovementType.JUMP, MovementType.FLY, MovementType.BURROW)
    ),
    AIR_UNIT(
        setOf(MovementType.WALK, MovementType.JUMP, MovementType.SWIM, MovementType.BURROW)
    ),
    SMALL_OBSTACLE(
        setOf(MovementType.JUMP, MovementType.FLY, MovementType.BURROW)
    ),
    LARGE_OBSTACLE(
        setOf(MovementType.FLY, MovementType.BURROW)
    ),
    BUILDING(
        setOf(MovementType.FLY)
    ),
    IMPASSABLE(
        emptySet()
    )
}