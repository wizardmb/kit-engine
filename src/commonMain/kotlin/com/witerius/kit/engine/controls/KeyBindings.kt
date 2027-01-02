package com.witerius.kit.engine.controls

import androidx.compose.ui.input.key.Key

/** Keys of the field. Movement keys work together: two of them give a diagonal. Every action needs a key of its own. */
data class KeyBindings(
    val up: Key = Key.W,
    val down: Key = Key.S,
    val left: Key = Key.A,
    val right: Key = Key.D,
    /** Switches between the character and the free camera. Not taken if the game has only one of the modes. */
    val switchMode: Key = Key.Q
) {
    internal fun moves(key: Key) = key == up || key == down || key == left || key == right
}
