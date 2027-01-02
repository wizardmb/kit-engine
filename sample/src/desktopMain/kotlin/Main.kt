package com.witerius.kit.sample

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import com.witerius.kit.engine.fog.FogSettings
import com.witerius.kit.engine.controls.PlaySettings
import com.witerius.kit.engine.branding.KitStartup
import com.witerius.kit.engine.entities.Flags
import com.witerius.kit.engine.hud.HudSettings
import com.witerius.kit.engine.narrative.HudTools
import com.witerius.kit.engine.narrative.ItemTarget
import com.witerius.kit.engine.narrative.ItemTools
import com.witerius.kit.engine.narrative.NarrativeArt
import com.witerius.kit.engine.narrative.NarrativeEditor
import com.witerius.kit.engine.narrative.NarrativeFolder
import com.witerius.kit.engine.narrative.NarrativeFormatException
import com.witerius.kit.engine.narrative.NarrativeStore
import com.witerius.kit.engine.rendering.characters.clearCharacterBitmapCache
import com.witerius.kit.engine.narrative.WorldTools
import com.witerius.kit.engine.world.BiomeGroup
import com.witerius.kit.engine.world.WorldSettings
import com.witerius.kit.engine.world.meadow.MeadowLand
import com.witerius.kit.engine.world.meadow.MeadowWorld
import com.witerius.kit.engine.world.meadow.meadowArts
import com.witerius.kit.engine.world.meadow.meadowWorldTools
import java.awt.GraphicsEnvironment
import java.io.File

/** Gradle passes the folder of the sample. Without Gradle it is in the working directory. */
private val narrativeFolder = File(System.getProperty("kit.narrative") ?: "narrative")

/** The cats can be pictures of characters in the narrative. */
private val catArts = (KIT_CATS + KOLOBOK).map { NarrativeArt("KIT_${it.name.uppercase().replace(' ', '_')}", "KiT: ${it.name}", it.art) }

/** Everything that the story can use as a picture. */
internal val storyArts = catArts + meadowArts(demoLanguage)

/** The world that the author has set up in the editor. A damaged file must not keep the demo from starting. */
private fun loadWorld(): WorldSettings = try {
    NarrativeStore(NarrativeFolder(narrativeFolder)).openWorld(MeadowWorld.standard)
} catch (e: NarrativeFormatException) {
    System.err.println("The demo shows its standard world: ${e.message}")
    MeadowWorld.standard
}

/** The story from the editor. At the very first start it is the example with Kolobok. */
private fun loadStory(land: MeadowLand, history: StoryHistory): Story? = try {
    Story.load(NarrativeStore(NarrativeFolder(narrativeFolder)), land, history)
} catch (e: NarrativeFormatException) {
    System.err.println("The demo has no story: ${e.message}")
    null
}

/** How the author has set up the interface. */
private fun loadHud(): HudSettings = try {
    NarrativeStore(NarrativeFolder(narrativeFolder)).loadHud()
} catch (e: NarrativeFormatException) {
    System.err.println("The demo shows its standard interface: ${e.message}")
    null
} ?: HudSettings()

/** The demo shows the whole meadow until the author turns the fog on. */
private val standardPlay = PlaySettings(fog = FogSettings(isEnabled = false))

private fun loadPlay(): PlaySettings = try {
    NarrativeStore(NarrativeFolder(narrativeFolder)).loadPlay()
} catch (e: NarrativeFormatException) {
    System.err.println("The demo has its standard controls: ${e.message}")
    null
} ?: standardPlay

/** Who can use items in the demo: KiT, whatever body it has, and everything that the author can put on the meadow. */
internal fun demoItemTools(world: WorldTools): ItemTools {
    val things = world.parts.filter { it.group != BiomeGroup.GROUND }.map { ItemTarget(it.id, it.name, setOf(Flags.OBJECT)) }
    val cats = listOf(Kit().let { ItemTarget(it.entityId, "KiT", it.flags) }, Kolobok().let { ItemTarget(it.entityId, Kolobok.NAME, it.flags) })
    return ItemTools(targets = cats + things, hasMap = true)
}

fun main() = application {
    var isEditing by remember { mutableStateOf(false) }
    val history = remember { StoryHistory() }
    var field by remember {
        val land = MeadowLand(loadWorld())
        mutableStateOf(MeadowField(Meadow(land, loadPlay(), story = loadStory(land, history)), loadHud(), onNarrative = { isEditing = true }))
    }
    val worldTools = remember { meadowWorldTools(demoLanguage) }
    val hudTools = remember { HudTools(HudSettings(), demoSkins, MeadowPreview(Meadow(MeadowLand(), standardPlay))) }
    val itemTools = remember { demoItemTools(worldTools) }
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
            if (isEditing) NarrativeEditor(
                narrativeFolder,
                onBack = {
                    val world = loadWorld()
                    val land = field.world.land.takeIf { it.settings == world } ?: MeadowLand(world)
                    field = field.reopened(land, loadHud(), loadPlay(), loadStory(land, history))
                    isEditing = false
                },
                arts = storyArts,
                events = storyEvents,
                progress = history,
                world = worldTools,
                hud = hudTools,
                play = standardPlay,
                items = itemTools
            )
            else field.Content(onBack = ::exitApplication)
        }
    }
}
