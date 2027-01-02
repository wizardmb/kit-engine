package com.witerius.kit.engine.debug

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.witerius.kit.engine.controls.blocksField

@Composable
fun PerformanceOverlay(
    monitor: PerformanceMonitor
) {
    if (!monitor.isShown) return
    Column(
        modifier = Modifier
            .blocksField()
            .background(Color.Black.copy(alpha = 0.7f))
            .padding(8.dp)
    ) {
        BasicText("FPS: ${monitor.fps}",  style = TextStyle(color = Color.Green))
        BasicText("Frame: ${monitor.frameTime} ms",  style = TextStyle(color = Color.White))
        BasicText("Draw character: ${monitor.drawTimeCharacters} ms", style = TextStyle(color = Color.White))
        BasicText(
            "Batch: ${if (monitor.batchingEnabled) "ON" else "OFF"} | Sprite calls: ${monitor.spriteCalls}",
            style = TextStyle(color = Color.Cyan),
            modifier = Modifier.pointerInput(monitor) {
                detectTapGestures { monitor.batchingEnabled = !monitor.batchingEnabled }
            }
        )
        BasicText(
            "Sprites: ${monitor.spriteBytes / (1024 * 1024)} MB${if (monitor.spritesReduced) " (reduced)" else ""}",
            style = TextStyle(color = Color.Cyan)
        )
        BasicText("Draw terrain: ${monitor.drawTimeTerrain} ms", style = TextStyle(color = Color.White))
        BasicText("Update: ${monitor.updateTime} ms",style = TextStyle(color = Color.White))
        BasicText(
            "Objects: ${monitor.visibleObjects}/${monitor.totalObjects}",
            style = TextStyle(color = Color.White)
        )
    }
}