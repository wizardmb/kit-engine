package com.witerius.kit.engine.controls

import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.unit.toSize
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.world.GameWorld

suspend fun PointerInputScope.handleGamePointerInput(
    world: GameWorld,
    terrainSize: Float,
    onSecondaryClick: (WorldPosition) -> Unit
) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()

            when (event.type) {
                PointerEventType.Scroll -> {
                    val delta = event.changes.first().scrollDelta.y

                    world.camera.changeZoom(delta)
                    event.changes.forEach { it.consume() }
                }

                PointerEventType.Press -> {
                    val viewport = world.camera.createViewport(
                        size = size.toSize(),
                        cellSize = terrainSize
                    )

                    val mousePosition = event.changes.first().position
                    val target = viewport.screenToWorld(mousePosition)

                    when {
                        event.buttons.isPrimaryPressed -> {
                            println("LMB: $target")
                        }

                        event.buttons.isSecondaryPressed -> {
                            onSecondaryClick(target)
                        }
                    }
                }
            }
        }
    }
}
