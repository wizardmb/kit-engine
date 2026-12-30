package com.witerius.kit.sample

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.camera.GameCamera
import com.witerius.kit.engine.core.BaseGameField
import com.witerius.kit.engine.debug.PerformanceOverlay
import com.witerius.kit.engine.generation.ValueNoise
import com.witerius.kit.engine.math.*
import com.witerius.kit.engine.rendering.characters.*
import com.witerius.kit.engine.rendering.terrain.drawTerrain
import com.witerius.kit.engine.rendering.terrain.terrainResolution
import com.witerius.kit.engine.world.GameWorld

private object RobotCat : BaseCharacterType

internal class Kit : BaseCharacter(WorldPosition(-4.5f, .5f), DirectionWay.DOWN, 4f) {
    override val type: BaseCharacterType = RobotCat
    override var skin by mutableStateOf(KIT_CATS.first())
    override val level = 1
    override val scale get() = skin.scale
}

internal class Meadow : GameWorld {
    override val player = Kit()
    override val camera = GameCamera().apply { follow(player, instant = true) }
    val terrain = ValueNoise(42L)
}

internal class MeadowField : BaseGameField<Meadow>(Meadow()) {
    private var phase by mutableFloatStateOf(0f)
    private var animation = CharacterAnimation.IDLE
    private var seconds = 0f

    override val cellSize = 76.dp

    override fun terrainPixelsPerTile(viewport: Viewport) = terrainResolution(viewport.cellSize)

    override fun update(deltaTime: Float) {
        val current = animationOf(world.player)
        seconds = if (current == animation) seconds + deltaTime else deltaTime
        animation = current
        phase = world.player.skin.progressAt(current, seconds)
        monitor.totalObjects = 1
    }

    override fun charactersIn(viewport: Viewport): List<CharacterInt> {
        // The next cat is prepared in advance, otherwise nothing would be drawn right after the switch.
        val next = world.player.skin.next
        (next.art as? AtlasArt)?.preload(viewport.cellSize * next.scale)
        return listOf(world.player).filter { viewport.isVisible(it.position, it.scale) }
    }

    override fun artOf(character: CharacterInt) = world.player.skin.art

    override fun animationOf(character: CharacterInt) =
        if (world.player.isMoving) CharacterAnimation.WALK else CharacterAnimation.IDLE

    override fun animationProgressOf(character: CharacterInt) = phase

    @Composable
    override fun BoxScope.Hud() {
        val tilePx = with(androidx.compose.ui.platform.LocalDensity.current) { cellSize.toPx() } * world.camera.zoom
        val lod = terrainResolution(tilePx)
        Column(Modifier.align(Alignment.TopStart)) {
            BasicText(
                "${controls.mode}   |   WASD · Q · Scroll · Esc   |   Terrain ${lod} px/tile",
                Modifier
                    .background(Color(0xB3100F25))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                style = TextStyle(color = Color.White, fontSize = 14.sp)
            )
            PerformanceOverlay(monitor)
        }
        CatButton(world.player.skin, { world.player.skin = it }, Modifier.align(Alignment.TopEnd).padding(16.dp))
    }

    override fun DrawScope.drawGround(viewport: Viewport) = drawTerrain(viewport) { x, y, origin, tile ->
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
        if (step < 12f) return@drawTerrain
        val point = origin + Offset(.25f, .68f) * step
        if (h > .36) {
            drawLine(Color(0x5571A379), point, point + Offset(-.05f, -.09f) * step, step * .03f)
            drawLine(Color(0x5571A379), point, point + Offset(.06f, -.07f) * step, step * .03f)
            if (step >= 64f) {
                drawLine(Color(0x88639664), point, point + Offset(.01f, -.13f) * step, step * .018f)
            }
            if (step >= 32f && (31 * x + 7 * y) % 9 == 0) {
                val flower = point - Offset(0f, step * .1f)
                drawCircle(Color(0xFFFFFADE), step * .046f, flower)
                if (step >= 128f) drawCircle(Color(0xFFFFBA45), step * .019f, flower)
            }
        } else if (h < .26) {
            drawLine(Color(0x66FFFFFF), point, point + Offset(step * .24f, 0f), step * .024f)
        }
    }
}
