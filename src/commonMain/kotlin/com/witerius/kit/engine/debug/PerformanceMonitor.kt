package com.witerius.kit.engine.debug

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue

class PerformanceMonitor {

    /** Turn it off to hide PerformanceOverlay, for example for a screenshot. */
    var isShown by mutableStateOf(true)

    var batchingEnabled by mutableStateOf(true)
    var spriteCalls by mutableIntStateOf(0)

    /** Memory held by the sprite cache. */
    var spriteBytes by mutableLongStateOf(0L)

    /** True while the cache limit makes some visible sprites use reduced copies. */
    var spritesReduced by mutableStateOf(false)

    var drawTimeTerrain by mutableFloatStateOf(0f)
    var drawTimeCharacters by mutableFloatStateOf(0f)

    var fps by mutableIntStateOf(0)
        private set

    var frameTime by mutableFloatStateOf(0f)
        private set

    var updateTime by mutableFloatStateOf(0f)

    var visibleObjects by mutableIntStateOf(0)

    var totalObjects by mutableIntStateOf(0)

    private var lastFrame = 0L
    private var lastUpdate = 0L
    private var frameCount = 0

    fun onFrame(now: Long) {
        if (lastFrame == 0L) {
            lastFrame = now
            lastUpdate = now
            return
        }

        frameTime = (now - lastFrame) / 1_000_000f
        lastFrame = now

        frameCount++

        val elapsed = now - lastUpdate

        if (elapsed >= 1_000_000_000L) {
            fps = (frameCount * 1_000_000_000L / elapsed).toInt()

            frameCount = 0
            lastUpdate = now
        }
    }
}