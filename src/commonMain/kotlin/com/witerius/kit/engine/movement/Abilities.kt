package com.witerius.kit.engine.movement

// Sets of movement types as bits: collisions compare them for tens of thousands of characters a frame.

internal val MovementType.bit: Int get() = 1 shl ordinal

internal val Set<MovementType>.bits: Int get() = fold(0) { bits, type -> bits or type.bit }
