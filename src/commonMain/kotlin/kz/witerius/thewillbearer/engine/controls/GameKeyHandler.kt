package kz.witerius.thewillbearer.engine.controls

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import kz.witerius.thewillbearer.engine.input.InputManager

fun handleGameKeyEvent(
    event: KeyEvent,
    inputManager: InputManager,
    controlManager: ControlManager,
    onBack: () -> Unit
): Boolean {
    return when (event.key) {
        Key.W, Key.A, Key.S, Key.D -> {
            when (event.type) {
                KeyEventType.KeyDown ->
                    inputManager.keyDown(event.key)

                KeyEventType.KeyUp ->
                    inputManager.keyUp(event.key)
            }
            true
        }

        Key.Q -> {
            if (event.type == KeyEventType.KeyUp) {
                controlManager.toggle()
            }
            true
        }

        Key.Escape -> {
            onBack()
            true
        }

        else -> false
    }
}
