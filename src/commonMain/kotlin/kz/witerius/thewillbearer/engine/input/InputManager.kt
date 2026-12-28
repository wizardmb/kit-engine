package kz.witerius.thewillbearer.engine.input

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key

/**
 * Что нажал пользователь
 * */
class InputManager {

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

        if (Key.W in pressedKeys) y--
        if (Key.S in pressedKeys) y++
        if (Key.A in pressedKeys) x--
        if (Key.D in pressedKeys) x++

        val direction = Offset(x, y)

        return if (direction == Offset.Zero) {
            Offset.Zero
        } else {
            direction / direction.getDistance()
        }
    }
}