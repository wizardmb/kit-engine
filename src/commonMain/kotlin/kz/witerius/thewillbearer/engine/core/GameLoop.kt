package kz.witerius.thewillbearer.engine.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.isActive
import kz.witerius.thewillbearer.engine.debug.PerformanceMonitor
import kotlin.time.measureTime

@Composable
fun GameLoop(
    monitor: PerformanceMonitor,
    onUpdate: (Float) -> Unit
) {
    val currentUpdate by rememberUpdatedState(onUpdate)

    LaunchedEffect(Unit) {
        var lastFrameTime = withFrameNanos { it }

        while (isActive) {
            val currentTime = withFrameNanos { it }

            val deltaTime = (
                    (currentTime - lastFrameTime) / 1_000_000_000f
                    ).coerceAtMost(0.1f)

            lastFrameTime = currentTime

            val duration = measureTime {
                currentUpdate(deltaTime)
            }

            monitor.updateTime =
                duration.inWholeNanoseconds / 1_000_000f

            monitor.onFrame(currentTime)
        }
    }
}
