package com.witerius.kit.engine.controls

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.witerius.kit.engine.input.InputManager

fun handleGameKeyEvent(
    event: KeyEvent,
    inputManager: InputManager,
    controlManager: ControlManager,
    onBack: () -> Unit
): Boolean {
    val bindings = inputManager.bindings
    return when {
        bindings.moves(event.key) -> {
            when (event.type) {
                KeyEventType.KeyDown ->
                    inputManager.keyDown(event.key)

                KeyEventType.KeyUp ->
                    inputManager.keyUp(event.key)
            }
            true
        }

        controlManager.modes == ControlModes.BOTH && event.key == bindings.switchMode -> {
            if (event.type == KeyEventType.KeyUp) {
                controlManager.toggle()
            }
            true
        }

        event.key == Key.Escape -> {
            onBack()
            true
        }

        else -> false
    }
}
