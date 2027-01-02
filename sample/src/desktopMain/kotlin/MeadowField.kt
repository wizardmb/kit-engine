package com.witerius.kit.sample

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.witerius.kit.engine.animation.AnimationController
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.camera.GameCamera
import com.witerius.kit.engine.core.BaseGameField
import com.witerius.kit.engine.controls.CharacterAction
import com.witerius.kit.engine.controls.PlaySettings
import com.witerius.kit.engine.controls.blocksField
import com.witerius.kit.engine.debug.PerformanceOverlay
import com.witerius.kit.engine.items.MapItem
import com.witerius.kit.engine.items.MapItems
import com.witerius.kit.engine.entities.Flagged
import com.witerius.kit.engine.entities.Flags
import com.witerius.kit.engine.fog.FogOfWar
import com.witerius.kit.engine.hud.Hud
import com.witerius.kit.engine.hud.HudSettings
import com.witerius.kit.engine.hud.HudState
import com.witerius.kit.engine.hud.HudStrings
import com.witerius.kit.engine.hud.HudWindow
import com.witerius.kit.engine.hud.PlanetSource
import com.witerius.kit.engine.math.*
import com.witerius.kit.engine.movement.MovementType
import com.witerius.kit.engine.pathfinding.ObstacleGround
import com.witerius.kit.engine.pathfinding.PathGround
import com.witerius.kit.engine.physics.Obstacle
import com.witerius.kit.engine.rendering.scenery.Scenery
import com.witerius.kit.engine.rendering.scenery.mergedByDepth
import com.witerius.kit.engine.narrative.themeOf
import com.witerius.kit.engine.rendering.characters.*
import com.witerius.kit.engine.rendering.terrain.terrainResolution
import com.witerius.kit.engine.world.GameWorld
import com.witerius.kit.engine.world.meadow.MeadowLand
import com.witerius.kit.engine.world.meadow.drawMeadow
import kotlin.math.roundToInt

private object RobotCat : BaseCharacterType

internal class Kit(position: WorldPosition = WorldPosition(-4.5f, .5f), skin: KitCat = KIT_CATS.first()) :
    BaseCharacter(position, DirectionWay.DOWN, CAT_SPEED), Flagged {
    override val entityId = Flags.PLAYER
    override val flags = setOf(Flags.PLAYER, Flags.CREATURE)
    override val type: BaseCharacterType = RobotCat
    override var skin by mutableStateOf(skin)
    override val level = 1
    override val scale get() = skin.scale
}

/** The cat on the [land] from the engine, along with those whom the [story] has brought there. */
internal class Meadow(val land: MeadowLand, val play: PlaySettings, override val player: Kit = Kit(), val story: Story? = null) : GameWorld, PlanetSource {
    /** Null if the author has deleted him from the list of characters. */
    val kolobok = if (story?.hasKolobok == true) Kolobok(land.dryPlaceNear(Kolobok.PLACE)) else null

    override val fog = if (play.fog.isEnabled) FogOfWar(land.side, play.fog) else null
    override val camera = GameCamera(land.settings.view.projection).apply { follow(player, instant = true) }
    override val projection get() = camera.projection
    override val side get() = land.side

    /** Where the cat was after the last step. */
    private var stood = player.position

    /** The controls have already moved the cat. */
    fun update() {
        land.keepOut(player, stood, CAT_RADIUS, player.skin.mobility, if (player.isMoving) CAT_MASS else 0f)
        kolobok?.run {
            stayNear(player.position, side)
            if (player.skin.mobility.usual != MovementType.FLY) keepOut(player)
        }
        stood = player.position
    }

    override fun groundFor(character: CharacterInt): PathGround {
        val ground = land.groundFor(character.position, CAT_RADIUS, player.skin.mobility)
        val kolobok = kolobok ?: return ground
        val body = Obstacle(kolobok, kolobok.position.x, kolobok.position.y, CAT_RADIUS, setOf(MovementType.FLY))
        return ObstacleGround(CAT_RADIUS, player.skin.mobility, ground) { _, _, _, _ -> listOf(body) }
    }

    override fun DrawScope.drawGround(viewport: Viewport) = drawMeadow(land, viewport)

    override fun forEachCharacterIn(viewport: Viewport, visit: (WorldPosition, Boolean) -> Unit) {
        kolobok?.let { visit(it.place, true) }
    }
}

/** The preview in the editor has somebody to show on the maps. */
internal class MeadowPreview(meadow: Meadow) : PlanetSource by meadow {
    override fun forEachCharacterIn(viewport: Viewport, visit: (WorldPosition, Boolean) -> Unit) {
        for ([i, place] in listOf(WorldPosition(3f, 2f), WorldPosition(4f, 3f), WorldPosition(-12f, 6f), WorldPosition(5f, -8f), WorldPosition(-9f, -7f)).withIndex()) {
            visit(place, i % 2 == 0)
        }
    }
}

internal class MeadowField(world: Meadow, private val hud: HudSettings, private val onNarrative: () -> Unit) : BaseGameField<Meadow>(world) {
    private val animation = AnimationController()
    private val parts = HudState(world, hud, demoSkins::themeOf, isMapAllowed = { !controls.modes.isCameraFree }).apply { strings = HudStrings.of(demoLanguage) }

    private val story = world.story

    /** Somebody has nothing to say. The message goes away by itself. */
    private var silent by mutableStateOf<String?>(null)

    override val isPaused get() = parts.window != null || story?.runner?.current != null

    internal fun toggle(window: HudWindow) = parts.toggle(window)

    /** Every window opens and closes with its own key, and Esc closes any of them. */
    override fun onKey(event: KeyEvent): Boolean {
        if (story?.handleKey(event) == true) return true
        val window = when (event.key) {
            Key.M -> HudWindow.MAP
            Key.I -> HudWindow.INVENTORY
            Key.J -> HudWindow.JOURNAL
            Key.Escape -> parts.window ?: return false
            else -> return false
        }
        if (event.type == KeyEventType.KeyUp) toggle(window)
        return true
    }

    init {
        controls.modes = world.play.modes
    }

    override val cellSize = 76.dp

    override fun terrainPixelsPerTile(viewport: Viewport) = terrainResolution(viewport.cellSize)

    override fun update(deltaTime: Float) {
        world.update()
        val cat = world.player.skin
        animation.update(cat.art, world.player.isMoving, deltaTime, cat.progressAt)
        world.kolobok?.let { story?.meet(it, world.player.position) }
        story?.mapItems?.takeNear(world.player.position)
        monitor.totalObjects = if (world.kolobok == null) 1 else 2
    }

    override fun charactersIn(viewport: Viewport): List<CharacterInt> {
        // The next cat is prepared in advance, otherwise nothing would be drawn right after the switch.
        val next = world.player.skin.next
        (next.art as? AtlasArt)?.preload(viewport.cellSize * next.scale)
        return listOfNotNull(world.kolobok, world.player).filter { viewport.isVisible(it.position, it.scale) }
            // Those who fly go last.
            .sortedWith(compareBy({ isAboveScenery(it) }, { viewport.projection.depthOf(it.position.x, it.position.y) }))
    }

    private val CharacterInt.cat get() = skin as KitCat

    override fun artOf(character: CharacterInt) = character.cat.art

    override fun animationOf(character: CharacterInt) = if (character === world.player) animation.animation else CharacterAnimation.IDLE

    override fun animationProgressOf(character: CharacterInt) = if (character === world.player) animation.progress else 0f

    override fun animationWeightOf(character: CharacterInt) = if (character === world.player) animation.weight else 1f

    override fun actionsFor(character: CharacterInt): List<CharacterAction> {
        val story = story ?: return emptyList()
        if (character !is Kolobok) return emptyList()
        return listOf(CharacterAction("talk", Kolobok.TALK_DISTANCE) { if (!story.talk(character, world.player.position)) silent = story.silence(character) })
    }

    /** KiT also picks the item up by walking over it. */
    override fun actionsFor(thing: Scenery): List<CharacterAction> {
        val item = thing.subject as? MapItem ?: return emptyList()
        return listOf(CharacterAction("take", MapItems.TAKE_DISTANCE) { story?.mapItems?.take(item) })
    }

    @Composable
    override fun BoxScope.Hud() {
        val tilePx = with(androidx.compose.ui.platform.LocalDensity.current) { cellSize.toPx() } * world.camera.zoom
        val lod = terrainResolution(tilePx)
        Column(Modifier.align(Alignment.TopStart)) {
            BasicText(
                // The author needs the place of the cat to put items on the map.
                world.player.position.let { "${controls.mode}   |   WASD · Click · Right click · Q · M · I · J · Scroll · Esc   |   X ${it.x.rounded()}  Y ${it.y.rounded()}   |   Terrain ${lod} px/tile" },
                Modifier
                    .blocksField()
                    .background(Color(0xB3100F25))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                style = TextStyle(color = Color.White, fontSize = 14.sp)
            )
            PerformanceOverlay(monitor)
        }
        // The list of tasks is in the upper corner.
        Column(Modifier.align(Alignment.BottomEnd).padding(16.dp), Arrangement.spacedBy(8.dp), Alignment.End) {
            CatButton(world.player.skin, { world.player.skin = it })
            DemoButton("Narrative editor", onNarrative)
        }
        Hud(parts)
        story?.let { StoryHud(it, parts, demoSkins.themeOf(hud.journal.skin), silent) { silent = null } }
    }

    private fun Float.rounded() = (this * 10).roundToInt() / 10f

    override fun DrawScope.drawGround(viewport: Viewport) = drawMeadow(world.land, viewport)

    override fun sceneryIn(viewport: Viewport): List<Scenery> {
        val things = world.land.thingsIn(viewport)
        val story = story ?: return things
        return things.mergedByDepth(story.mapItems.sceneryIn(viewport, story::spriteOf), viewport.projection)
    }

    override fun isAboveScenery(character: CharacterInt) = character.cat.mobility.usual == MovementType.FLY

    override fun groundOffsetOf(character: CharacterInt) = character.cat.groundOffset

    /** The same cat in the same place, but with what the author has changed. */
    fun reopened(land: MeadowLand, hud: HudSettings, play: PlaySettings, story: Story?): MeadowField =
        if (land === world.land && hud == this.hud && play == world.play && (story == this.story || story?.isSameAs(this.story) == true)) this
        else MeadowField(Meadow(land, play, Kit(world.player.position, world.player.skin), story), hud, onNarrative)
}
