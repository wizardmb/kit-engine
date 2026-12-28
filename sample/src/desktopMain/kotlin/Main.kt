package com.witerius.kit.sample

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import com.witerius.kit.engine.branding.KitStartup
import com.witerius.kit.engine.rendering.characters.clearCharacterBitmapCache
import java.awt.GraphicsEnvironment

fun main() = application {
    val field = remember { MeadowField() }
    val screen = remember {
        GraphicsEnvironment.getLocalGraphicsEnvironment()
            .defaultScreenDevice.defaultConfiguration.bounds
    }
    Window(
        onCloseRequest = ::exitApplication,
        state = rememberWindowState(
            position = WindowPosition(screen.x.dp, screen.y.dp),
            width = screen.width.dp,
            height = screen.height.dp
        ),
        title = "KiT Engine",
        undecorated = true,
        resizable = false
    ) {
        DisposableEffect(Unit) { onDispose { clearCharacterBitmapCache() } }
        KitStartup { field.Content(onBack = ::exitApplication) }
    }
}
