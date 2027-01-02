package com.witerius.kit.engine.controls

/**
 * Something the player can do with one character or thing, such as to talk, to attack or to search.
 *
 * @param id tells the actions of one target apart
 * @param distance how close the player has to come first, in tiles between their positions
 * @param farthest if the way ends before that, for example at the side of a wide heap, this is still close enough
 */
class CharacterAction(val id: String, val distance: Float, val farthest: Float = distance, val perform: () -> Unit) {
    init {
        require(distance.isFinite() && distance > 0f && farthest.isFinite() && farthest >= distance)
    }
}
