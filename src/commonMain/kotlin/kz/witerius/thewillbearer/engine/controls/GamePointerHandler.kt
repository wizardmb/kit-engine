package kz.witerius.thewillbearer.engine.controls

import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.unit.toSize
import kz.witerius.thewillbearer.engine.world.GameWorld

suspend fun PointerInputScope.handleGamePointerInput(world: GameWorld, terrainSize: Float) {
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
                            println("ЛКМ: $target")
                        }

                        event.buttons.isSecondaryPressed -> {
                            println("ПКМ: $target")
                        }
                    }
                }
            }
        }
    }
}
