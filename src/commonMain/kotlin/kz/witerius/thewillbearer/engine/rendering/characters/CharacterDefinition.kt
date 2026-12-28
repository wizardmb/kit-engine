package kz.witerius.thewillbearer.engine.rendering.characters

import kz.witerius.thewillbearer.engine.movement.Mobile
import kz.witerius.thewillbearer.engine.movement.MovementProperties
import kz.witerius.thewillbearer.engine.physics.PhysicalObject
import kz.witerius.thewillbearer.engine.physics.PhysicalProperties

abstract class CharacterDefinition(
    val physical: PhysicalProperties = PhysicalProperties(),
    val movement: MovementProperties = MovementProperties()
) : PhysicalObject by physical, Mobile by movement
