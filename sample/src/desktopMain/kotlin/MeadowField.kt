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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.witerius.kit.engine.animation.AnimationController
import com.witerius.kit.engine.camera.GameCamera
import com.witerius.kit.engine.core.BaseGameField
import com.witerius.kit.engine.controls.PlaySettings
import com.witerius.kit.engine.controls.blocksField
import com.witerius.kit.engine.debug.PerformanceOverlay
import com.witerius.kit.engine.fog.FogOfWar
import com.witerius.kit.engine.hud.HudMinimap
import com.witerius.kit.engine.hud.HudSettings
import com.witerius.kit.engine.hud.HudSkin
import com.witerius.kit.engine.hud.HudTheme
import com.witerius.kit.engine.hud.MapSource
import com.witerius.kit.engine.hud.MinimapState
import com.witerius.kit.engine.math.*
import com.witerius.kit.engine.movement.MovementType
import com.witerius.kit.engine.narrative.themeOf
import com.witerius.kit.engine.rendering.characters.*
import com.witerius.kit.engine.rendering.terrain.terrainResolution
import com.witerius.kit.engine.world.GameWorld
import com.witerius.kit.engine.world.WorldSettings
import com.witerius.kit.engine.world.meadow.MeadowLand
import com.witerius.kit.engine.world.meadow.drawMeadow

/** The demo has only the plain look of the engine. */
internal val demoSkins = listOf(HudSkin(HudSkin.PLAIN, "KiT", HudTheme()))

private object RobotCat : BaseCharacterType

internal class Kit(position: WorldPosition = WorldPosition(-4.5f, .5f), skin: KitCat = KIT_CATS.first()) :
    BaseCharacter(position, DirectionWay.DOWN, CAT_SPEED) {
    override val type: BaseCharacterType = RobotCat
    override var skin by mutableStateOf(skin)
    override val level = 1
    override val scale get() = skin.scale
}

/** The cat on the land from the engine. [settings] come from the editor. */
internal class Meadow(settings: WorldSettings, val play: PlaySettings, override val player: Kit = Kit()) : GameWorld, MapSource {
    val land = MeadowLand(settings)
    override val fog = if (play.fog.isEnabled) FogOfWar(land.side, play.fog.sight.toFloat()) else null
    override val camera = GameCamera(settings.view.projection).apply { follow(player, instant = true) }
    override val projection get() = camera.projection

    /** Where the cat was after the last step. */
    private var stood = player.position

    /** The controls have already moved the cat. */
    fun update() {
        land.keepOut(player, stood, CAT_RADIUS, player.skin.mobility, if (player.isMoving) CAT_MASS else 0f)
        stood = player.position
    }

    override fun groundFor(character: CharacterInt) = land.groundFor(character.position, CAT_RADIUS, player.skin.mobility)

    override fun DrawScope.drawGround(viewport: Viewport) = drawMeadow(land, viewport)

    /** The cat is alone. */
    override fun forEachCharacterIn(viewport: Viewport, visit: (WorldPosition) -> Unit) = Unit
}

internal class MeadowField(world: Meadow, private val hud: HudSettings, private val onNarrative: () -> Unit) : BaseGameField<Meadow>(world) {
    private val animation = AnimationController()
    private val minimap = MinimapState(world, hud.minimap)

    init {
        controls.modes = world.play.modes
    }

    override val cellSize = 76.dp

    override fun terrainPixelsPerTile(viewport: Viewport) = terrainResolution(viewport.cellSize)

    override fun update(deltaTime: Float) {
        world.update()
        val cat = world.player.skin
        animation.update(cat.art, world.player.isMoving, deltaTime, cat.progressAt)
        monitor.totalObjects = 1
    }

    override fun charactersIn(viewport: Viewport): List<CharacterInt> {
        // The next cat is prepared in advance, otherwise nothing would be drawn right after the switch.
        val next = world.player.skin.next
        (next.art as? AtlasArt)?.preload(viewport.cellSize * next.scale)
        return listOf(world.player).filter { viewport.isVisible(it.position, it.scale) }
    }

    override fun artOf(character: CharacterInt) = world.player.skin.art

    override fun animationOf(character: CharacterInt) = animation.animation

    override fun animationProgressOf(character: CharacterInt) = animation.progress

    override fun animationWeightOf(character: CharacterInt) = animation.weight

    @Composable
    override fun BoxScope.Hud() {
        HudMinimap(minimap, demoSkins.themeOf(hud.minimap.skin))
        val tilePx = with(androidx.compose.ui.platform.LocalDensity.current) { cellSize.toPx() } * world.camera.zoom
        val lod = terrainResolution(tilePx)
        Column(Modifier.align(Alignment.TopStart)) {
            BasicText(
                "${controls.mode}   |   WASD · Click · Q · Scroll · Esc   |   Terrain ${lod} px/tile",
                Modifier
                    .blocksField()
                    .background(Color(0xB3100F25))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                style = TextStyle(color = Color.White, fontSize = 14.sp)
            )
            PerformanceOverlay(monitor)
        }
        Column(Modifier.align(Alignment.TopEnd).padding(16.dp), Arrangement.spacedBy(8.dp), Alignment.End) {
            CatButton(world.player.skin, { world.player.skin = it })
            DemoButton("Narrative editor", onNarrative)
        }
    }

    override fun DrawScope.drawGround(viewport: Viewport) = drawMeadow(world.land, viewport)

    override fun sceneryIn(viewport: Viewport) = world.land.thingsIn(viewport)

    override fun isAboveScenery(character: CharacterInt) = world.player.skin.mobility.usual == MovementType.FLY

    override fun groundOffsetOf(character: CharacterInt) = world.player.skin.groundOffset

    /** The same cat in the same place, but in a world with other [settings], [hud] and [play]. */
    fun reopened(settings: WorldSettings, hud: HudSettings, play: PlaySettings): MeadowField =
        if (settings == world.land.settings && hud == this.hud && play == world.play) this
        else MeadowField(Meadow(settings, play, Kit(world.player.position, world.player.skin)), hud, onNarrative)
}
