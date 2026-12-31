package com.witerius.kit.sample

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import com.witerius.kit.engine.branding.KitStartup
import com.witerius.kit.engine.narrative.NarrativeArt
import com.witerius.kit.engine.narrative.NarrativeEditor
import com.witerius.kit.engine.rendering.characters.clearCharacterBitmapCache
import java.awt.GraphicsEnvironment
import java.io.File

/** Gradle passes the folder of the sample. Without Gradle it is in the working directory. */
private val narrativeFolder = File(System.getProperty("kit.narrative") ?: "narrative")

/** The cats can be pictures of characters in the narrative. */
private val catArts = KIT_CATS.map { NarrativeArt("KIT_${it.name.uppercase().replace(' ', '_')}", "KiT: ${it.name}", it.art) }

fun main() = application {
    var isEditing by remember { mutableStateOf(false) }
    val field = remember { MeadowField(onNarrative = { isEditing = true }) }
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
        KitStartup {
            if (isEditing) NarrativeEditor(narrativeFolder, onBack = { isEditing = false }, arts = catArts)
            else field.Content(onBack = ::exitApplication)
        }
    }
}
