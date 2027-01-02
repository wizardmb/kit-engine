package com.witerius.kit.engine.input

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import com.witerius.kit.engine.controls.KeyBindings

/**
 * What the user pressed
 * */
class InputManager {

    /** Held keys are forgotten when it changes. */
    var bindings = KeyBindings()
        set(value) {
            if (field != value) clear()
            field = value
        }

    private val pressedKeys = mutableSetOf<Key>()

    fun keyDown(key: Key) {
        pressedKeys.add(key)
    }

    fun keyUp(key: Key) {
        pressedKeys.remove(key)
    }

    fun clear() {
        pressedKeys.clear()
    }

    fun getDirection(): Offset {
        var x = 0f
        var y = 0f

        if (bindings.up in pressedKeys) y--
        if (bindings.down in pressedKeys) y++
        if (bindings.left in pressedKeys) x--
        if (bindings.right in pressedKeys) x++

        val direction = Offset(x, y)

        return if (direction == Offset.Zero) {
            Offset.Zero
        } else {
            direction / direction.getDistance()
        }
    }
}