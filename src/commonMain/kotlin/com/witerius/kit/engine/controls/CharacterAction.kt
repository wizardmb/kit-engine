package com.witerius.kit.engine.controls

/**
 * Something the player can do with one character, such as to talk or to attack.
 *
 * @param id tells the actions of a character apart
 * @param distance how close the player has to come first, in tiles between their positions
 */
class CharacterAction(val id: String, val distance: Float, val perform: () -> Unit) {
    init {
        require(distance.isFinite() && distance > 0f)
    }
}
