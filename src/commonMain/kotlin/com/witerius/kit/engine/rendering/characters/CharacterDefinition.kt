package com.witerius.kit.engine.rendering.characters

import com.witerius.kit.engine.movement.Mobile
import com.witerius.kit.engine.movement.MovementProperties
import com.witerius.kit.engine.physics.PhysicalObject
import com.witerius.kit.engine.physics.PhysicalProperties

abstract class CharacterDefinition(
    val physical: PhysicalProperties = PhysicalProperties(),
    val movement: MovementProperties = MovementProperties()
) : PhysicalObject by physical, Mobile by movement
