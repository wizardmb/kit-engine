package com.witerius.kit.sample

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.branding.KitStartup
import com.witerius.kit.engine.mascot.KitArt
import com.witerius.kit.engine.camera.GameCamera
import com.witerius.kit.engine.controls.*
import com.witerius.kit.engine.core.GameLoop
import com.witerius.kit.engine.debug.PerformanceMonitor
import com.witerius.kit.engine.generation.ValueNoise
import com.witerius.kit.engine.input.InputManager
import com.witerius.kit.engine.math.*
import com.witerius.kit.engine.rendering.characters.*
import com.witerius.kit.engine.rendering.terrain.drawTerrain
import com.witerius.kit.engine.world.GameWorld
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent

private object RobotCat : BaseCharacterType
private object Sunset : BaseCharacterSkin

private class Meadow : GameWorld {
    override val player = object : BaseCharacter(WorldPosition(-4.5f, .5f), DirectionWay.DOWN, 4f) {
        override val type = RobotCat
        override val skin = Sunset
        override val level = 1
        override val scale = 1.65f
    }
    override val camera = GameCamera().apply { follow(player, instant = true) }
    val terrain = ValueNoise(42L)
}

fun main() = application {
    val world = remember { Meadow() }
    val input = remember { InputManager() }
    val controls = remember { ControlManager(world, input) }
    val monitor = remember { PerformanceMonitor() }
    Window(
        onCloseRequest = ::exitApplication,
        state = rememberWindowState(width = 960.dp, height = 640.dp),
        title = "KiT Engine   •   ${controls.mode}   |   WASD · Q · Scroll · Esc   |   ${monitor.fps} FPS",
        onPreviewKeyEvent = { handleGameKeyEvent(it, input, controls) { exitApplication() } }
    ) {
        DisposableEffect(window) {
            val listener = object : WindowAdapter() {
                override fun windowLostFocus(e: WindowEvent) = input.clear()
            }
            window.addWindowFocusListener(listener)
            onDispose {
                window.removeWindowFocusListener(listener)
                clearCharacterBitmapCache()
            }
        }
        KitStartup {
            var phase by remember { mutableFloatStateOf(0f) }
            GameLoop(monitor) { dt ->
                controls.update(dt)
                world.camera.update(dt)
                phase = if (world.player.isMoving) (phase + dt * 2f) % 1f else 0f
            }
            Canvas(Modifier.fillMaxSize().pointerInput(world) {
                handleGamePointerInput(world, 76.dp.toPx())
            }) {
                val view = world.camera.createViewport(size, 76.dp.toPx())
                drawTerrain(view) { x, y, origin, tile ->
                    val h = world.terrain.noise(x / 8.0, y / 8.0)
                    val color = when {
                        h < .26 -> Color(0xFF79CAD2)
                        h < .34 -> Color(0xFFFFE0A6)
                        h < .64 -> Color(0xFFB1DFAC)
                        else -> Color(0xFF8DCEAB)
                    }
                    drawRect(color, origin, tile)
                    if ((x xor y) and 1 == 0) drawRect(Color(0x0DFFFFFF), origin, tile)
                    val step = tile.width
                    val point = origin + Offset(.25f, .68f) * step
                    if (h > .36) {
                        drawLine(Color(0x5571A379), point, point + Offset(-.05f, -.09f) * step, step * .03f)
                        drawLine(Color(0x5571A379), point, point + Offset(.06f, -.07f) * step, step * .03f)
                        if ((31 * x + 7 * y) % 9 == 0)
                            drawCircle(Color(0xFFFFFADE), step * .046f, point - Offset(0f, step * .1f))
                    } else if (h < .26) {
                        drawLine(Color(0x66FFFFFF), point, point + Offset(step * .24f, 0f), step * .024f)
                    }
                }
                val cat = world.player
                if (view.isVisible(cat.position, cat.scale)) {
                    val animation = if (cat.isMoving) CharacterAnimation.WALK else CharacterAnimation.IDLE
                    drawCharacter(cat, KitArt, 0, animation, phase, view)
                }
            }
        }
    }
}
