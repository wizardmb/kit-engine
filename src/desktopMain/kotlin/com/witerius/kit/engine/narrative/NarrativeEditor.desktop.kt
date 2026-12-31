package com.witerius.kit.engine.narrative

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.awt.FileDialog
import java.awt.Frame
import java.awt.KeyboardFocusManager
import java.io.File
import java.util.Locale
import java.util.prefs.Preferences
import kotlin.math.roundToInt
import org.jetbrains.skia.Data
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface

/**
 * The editor of the narrative kept in [folder]. The folder is created if there is none.
 * The language is the one of the system until the user picks another. The choice is kept for this user of the computer.
 */
@Composable
fun NarrativeEditor(folder: File, onBack: () -> Unit) {
    var language by remember { mutableStateOf(LanguageChoice.load()) }
    NarrativeEditor(folder, onBack, language) {
        language = it
        LanguageChoice.save(it)
    }
}

/** The same editor for a game that keeps the language itself. */
@Composable
fun NarrativeEditor(folder: File, onBack: () -> Unit, language: NarrativeLanguage, onLanguage: (NarrativeLanguage) -> Unit) {
    val files = remember(folder) { NarrativeFolder(folder) }
    NarrativeEditor(files, { pickImageFile(language.strings.chooseIcon) }, onBack, language, onLanguage)
}

internal object LanguageChoice {
    private const val KEY = "language"
    private val saved: Preferences get() = Preferences.userRoot().node("com/witerius/kit/narrative")

    fun load(preferences: Preferences = saved): NarrativeLanguage =
        NarrativeLanguage.of(preferences.get(KEY, null) ?: Locale.getDefault(Locale.Category.DISPLAY).language)

    fun save(language: NarrativeLanguage, preferences: Preferences = saved) = preferences.put(KEY, language.code)
}

private fun pickImageFile(title: String): PickedImage? {
    val owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow as? Frame
    val dialog = FileDialog(owner, title, FileDialog.LOAD)
    dialog.isVisible = true
    val file = dialog.files.firstOrNull() ?: return null
    return try {
        PickedImage.Png(iconPng(file.readBytes()))
    } catch (_: Exception) {
        PickedImage.Unreadable
    }
}

private const val ICON_SIDE = 256

/** Shrinks the picture, so that photos do not get into the sources of the game as icons. */
internal fun iconPng(bytes: ByteArray): ByteArray {
    val image = Image.makeFromEncoded(bytes)
    val scale = minOf(1f, ICON_SIDE.toFloat() / maxOf(image.width, image.height))
    val width = (image.width * scale).roundToInt().coerceAtLeast(1)
    val height = (image.height * scale).roundToInt().coerceAtLeast(1)
    val surface = Surface.makeRasterN32Premul(width, height)
    surface.canvas.drawImageRect(
        image, Rect.makeWH(image.width.toFloat(), image.height.toFloat()), Rect.makeWH(width.toFloat(), height.toFloat()),
        SamplingMode.MITCHELL, null, true
    )
    val png: Data = checkNotNull(surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)) { "Cannot encode the icon" }
    return png.bytes
}
