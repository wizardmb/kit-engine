package com.witerius.kit.engine.narrative

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.witerius.kit.engine.controls.PlaySettings
import com.witerius.kit.engine.world.DifficultySettings
import java.awt.FileDialog
import java.awt.Frame
import java.awt.KeyboardFocusManager
import java.io.File
import java.util.Locale

/**
 * The editor of the narrative kept in [folder]. The folder is created if there is none.
 *
 * The labels of the editor are in the language of the system. A game with a language setting of its own passes
 * the code of the selected language as [language], and the editor follows it:
 * ```
 * NarrativeEditor(folder, onBack, language = settings.languageCode)
 * ```
 * Paths of sprites and screenshots start from [pictures], usually the folder with all resources of the game.
 * A picture from elsewhere is copied into the narrative, to the folder of its character, item or location.
 * [arts] are pictures that the game draws with code, see [NarrativeArt].
 * [events] are what the game tells about its characters, see [NarrativeGameEvent].
 * With [world] the author can also set up biomes and the map of the planet, see [WorldTools].
 * With [hud] the author can also set up the interface of the game, see [HudTools].
 * With [play], the standard rules of playing, the author can also choose modes of control and set up the fog of war.
 * With [progress] the author can reset cards that the player has passed, see [NarrativeProgress].
 * With [difficulty], the standard levels, the author can also set up what levels of difficulty the player chooses from.
 * They are on the page of the world, so [world] is needed too.
 * [items] tell what items begin with and who can use them, see [ItemTools].
 */
@Composable
fun NarrativeEditor(
    folder: File, onBack: () -> Unit, language: String? = null, pictures: File = folder, arts: List<NarrativeArt> = emptyList(),
    events: List<NarrativeGameEvent> = emptyList(), world: WorldTools? = null, progress: NarrativeProgress? = null,
    hud: HudTools? = null, play: PlaySettings? = null, items: ItemTools = remember { ItemTools() },
    difficulty: DifficultySettings? = null
) {
    val files = remember(folder, pictures) { NarrativeFolder(folder, pictures) }
    val code = language ?: Locale.getDefault(Locale.Category.DISPLAY).toLanguageTag()
    NarrativeEditor(files, { pickPictureFile(NarrativeStrings.of(code).browse, pictures) }, onBack, code, arts, events, world, progress, hud, play, items, difficulty)
}

private fun pickPictureFile(title: String, folder: File): String? {
    val owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow as? Frame
    val dialog = FileDialog(owner, title, FileDialog.LOAD)
    if (lastFolder == null) dialog.directory = folder.absolutePath
    else dialog.directory = lastFolder
    dialog.isVisible = true
    val file = dialog.files.firstOrNull() ?: return null
    lastFolder = file.parent
    return NarrativeFolder.shortPath(file, folder)
}

/** Where the last picture was picked, because the next one is usually near. */
private var lastFolder: String? = null
