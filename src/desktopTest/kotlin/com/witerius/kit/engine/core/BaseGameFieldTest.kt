@file:OptIn(InternalComposeUiApi::class)

package com.witerius.kit.engine.core

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.dp
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.camera.GameCamera
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.rendering.KitDrawScope
import com.witerius.kit.engine.rendering.characters.BaseCharacter
import com.witerius.kit.engine.rendering.characters.BaseCharacterSkin
import com.witerius.kit.engine.rendering.characters.BaseCharacterType
import com.witerius.kit.engine.rendering.characters.CharacterArt
import com.witerius.kit.engine.rendering.characters.CharacterInt
import com.witerius.kit.engine.world.GameWorld
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BaseGameFieldTest {

    private class World : GameWorld {
        override val player = object : BaseCharacter(WorldPosition(0f, 0f), DirectionWay.DOWN, 4f) {
            override val type = object : BaseCharacterType {}
            override val skin = object : BaseCharacterSkin {}
            override val level = 1
            override val scale = 1f
        }
        override val camera = GameCamera().apply { follow(player, instant = true) }
    }

    private object RedSquare : CharacterArt {
        override fun draw(
            scope: KitDrawScope, center: Offset, sidePx: Float, direction: DirectionWay,
            frameIndex: Int, animation: CharacterAnimation, progress: Float
        ) = scope.drawRect(Color.Red, center - Offset(sidePx, sidePx) / 2f, Size(sidePx, sidePx))
    }

    private class Field(override val cacheTerrain: Boolean) : BaseGameField<World>(World()) {
        var groundDraws = 0
        var updates = 0
        var drawnDirection: DirectionWay? = null

        override val cellSize = 20.dp
        override fun DrawScope.drawGround(viewport: Viewport) {
            groundDraws++
            drawRect(Color.Green)
        }
        override fun charactersIn(viewport: Viewport): List<CharacterInt> = listOf(world.player)
        override fun artOf(character: CharacterInt): CharacterArt {
            drawnDirection = character.directionWay
            return RedSquare
        }
        override fun update(deltaTime: Float) {
            updates++
        }

        @Composable
        override fun BoxScope.Hud() {
            Canvas(Modifier.size(10.dp)) { drawRect(Color.Blue) }
        }
    }

    private class Run(val field: Field) {
        var backs = 0
        private var nanos = 0L
        val scene = ImageComposeScene(100, 100) { field.Content(onBack = { backs++ }) }

        fun frames(count: Int): Bitmap {
            repeat(count - 1) { scene.render(nextFrame()).close() }
            return Bitmap.makeFromImage(scene.render(nextFrame()))
        }

        fun key(key: Key, type: KeyEventType) = scene.sendKeyEvent(KeyEvent(key, type))
        private fun nextFrame(): Long = nanos.also { nanos += 16_000_000L }
    }

    @Test
    fun drawsGroundThenCharactersThenHud() {
        for (cached in listOf(true, false)) {
            val run = Run(Field(cached))
            val image = run.frames(3)
            assertEquals(Color.Green.toArgb(), image.getColor(80, 80))
            assertEquals(Color.Red.toArgb(), image.getColor(50, 50))
            assertEquals(Color.Blue.toArgb(), image.getColor(2, 2))
            run.scene.close()
        }
    }

    @Test
    fun keysMovePlayerAndCameraFollows() {
        val run = Run(Field(cacheTerrain = true))
        run.frames(3)
        run.key(Key.D, KeyEventType.KeyDown)
        run.frames(30)
        val x = run.field.world.player.position.x
        assertTrue(x > 1f)
        assertTrue(run.field.world.camera.position.x > 0f)
        assertTrue(run.field.updates >= 30)

        run.key(Key.D, KeyEventType.KeyUp)
        run.frames(2)
        assertEquals(x, run.field.world.player.position.x)

        run.key(Key.Escape, KeyEventType.KeyDown)
        assertEquals(1, run.backs)
        run.scene.close()
    }

    @Test
    fun cacheAvoidsRedrawingGround() {
        fun drawsWhileMoving(cached: Boolean): Int {
            val run = Run(Field(cached))
            run.frames(3)
            run.key(Key.D, KeyEventType.KeyDown)
            run.field.groundDraws = 0
            run.frames(20)
            run.scene.close()
            return run.field.groundDraws
        }
        assertEquals(0, drawsWhileMoving(cached = true))
        assertTrue(drawsWhileMoving(cached = false) >= 15)
    }

    /** The player is Compose state, so a turn is drawn even if nothing else on the field changes. */
    @Test
    fun turningInPlaceRedraws() {
        val run = Run(Field(cacheTerrain = true))
        run.frames(3)
        val start = run.field.world.player.position
        for (step in listOf(Offset(1f, 0f), Offset(0f, -1f), Offset(-1f, 1f))) {
            run.field.world.player.move(step, 0f)
            run.frames(2)
            assertEquals(start, run.field.world.player.position)
            assertEquals(DirectionWay.of(step), run.field.drawnDirection)
        }
        run.scene.close()
    }
}
