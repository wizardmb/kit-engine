package com.witerius.kit.engine.core

import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.rendering.characters.CharacterInt
import com.witerius.kit.engine.rendering.scenery.Scenery

/** What the player can do something with: it lights up under the pointer and reacts to a right click. */
sealed interface FieldTarget {
    val position: WorldPosition

    class Character(val character: CharacterInt) : FieldTarget {
        override val position get() = character.position
    }

    /** A thing that stands or lies on the ground. [Scenery.subject] tells the game what it is. */
    class Thing(val scenery: Scenery) : FieldTarget {
        override val position get() = scenery.position
    }
}
