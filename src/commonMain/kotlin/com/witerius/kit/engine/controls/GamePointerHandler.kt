package com.witerius.kit.engine.controls

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.toSize
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.world.GameWorld

/** For a panel over the field: clicks and scrolling on it do not get to the field. Its own buttons work as usual. */
fun Modifier.blocksField(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent() }
}

suspend fun PointerInputScope.handleGamePointerInput(
    world: GameWorld,
    terrainSize: Float,
    onPrimaryClick: (WorldPosition) -> Unit,
    onSecondaryClick: (WorldPosition) -> Unit,
    /** Where the pointer is on the field in pixels, null if it has left the field or is over a panel. */
    onPoint: (Offset?) -> Unit = {}
) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            onPoint(event.changes.first().position.takeIf { event.type != PointerEventType.Exit })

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
                            onPrimaryClick(target)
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
