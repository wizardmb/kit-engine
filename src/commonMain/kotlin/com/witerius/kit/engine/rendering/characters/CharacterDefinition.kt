package com.witerius.kit.engine.rendering.characters

import com.witerius.kit.engine.movement.Mobile
import com.witerius.kit.engine.movement.MovementProperties
import com.witerius.kit.engine.physics.PhysicalObject
import com.witerius.kit.engine.physics.PhysicalProperties

/**
 * @param bodyRadius radius of the circle used for collisions, as a share of [CharacterInt.scale]
 * @param groundOffset how far below the center of the picture the character stands, as a share of [CharacterInt.scale].
 * Whoever stands lower on the screen is nearer and must be drawn later
 */
abstract class CharacterDefinition(
    val physical: PhysicalProperties = PhysicalProperties(),
    val movement: MovementProperties = MovementProperties(),
    val bodyRadius: Float = 0.25f,
    val groundOffset: Float = 0.35f
) : PhysicalObject by physical, Mobile by movement
