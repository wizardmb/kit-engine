@file:OptIn(InternalComposeUiApi::class)

package com.witerius.kit.engine.core

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.dp
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.camera.GameCamera
import com.witerius.kit.engine.controls.CharacterAction
import com.witerius.kit.engine.controls.blocksField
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BaseGameFieldTest {

    private class Robot(at: WorldPosition, speed: Float) : BaseCharacter(at, DirectionWay.DOWN, speed) {
        override val type = object : BaseCharacterType {}
        override val skin = object : BaseCharacterSkin {}
        override val level = 1
        override val scale = 1f
    }

    private class World : GameWorld {
        override val player = Robot(WorldPosition(0f, 0f), 4f)
        val others = mutableListOf<Robot>()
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
        public override var isPaused by mutableStateOf(false)
        var drawnDirection: DirectionWay? = null
        val actions = mutableMapOf<CharacterInt, CharacterAction>()
        override fun actionsFor(character: CharacterInt) = listOfNotNull(actions[character])

        override val cellSize = 20.dp
        override fun DrawScope.drawGround(viewport: Viewport) {
            groundDraws++
            drawRect(Color.Green)
        }
        override fun DrawScope.drawUnderCharacters(viewport: Viewport, characters: List<CharacterInt>) {
            val player = viewport.worldToScreen(characters.first().position)
            drawRect(Color.Yellow, player, Size(25f, 5f))
        }
        override fun charactersIn(viewport: Viewport): List<CharacterInt> = listOf(world.player) + world.others
        override fun artOf(character: CharacterInt): CharacterArt {
            drawnDirection = character.directionWay
            return RedSquare
        }
        override fun update(deltaTime: Float) {
            updates++
        }

        @Composable
        override fun BoxScope.Hud() {
            Canvas(Modifier.size(10.dp).blocksField()) { drawRect(Color.Blue) }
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

        fun click(at: Offset, button: PointerButton = PointerButton.Primary) {
            val isPrimary = button == PointerButton.Primary
            val pressed = PointerButtons(isPrimaryPressed = isPrimary, isSecondaryPressed = !isPrimary)
            scene.sendPointerEvent(PointerEventType.Press, at, buttons = pressed, button = button)
            scene.sendPointerEvent(PointerEventType.Release, at, buttons = PointerButtons(), button = button)
        }

        fun rightClick(at: Offset) = click(at, PointerButton.Secondary)

        fun key(key: Key, type: KeyEventType) = scene.sendKeyEvent(KeyEvent(key, type))
        private fun nextFrame(): Long = nanos.also { nanos += 16_000_000L }
    }

    @Test
    fun drawsGroundThenCharactersThenHud() {
        for (cached in listOf(true, false)) {
            val run = Run(Field(cached))
            val image = run.frames(3)
            assertEquals(Color.Green.toArgb(), image.getColor(80, 80))
            assertEquals(Color.Red.toArgb(), image.getColor(51, 51))
            assertEquals(Color.Yellow.toArgb(), image.getColor(70, 52))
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

    /** The field is 100 px, a tile is 20 px and the camera starts at the player, so the click is two tiles to the right. */
    @Test
    fun leftClickSendsPlayerUntilKeysOrPause() {
        val target = WorldPosition(2f, 0f)
        val run = Run(Field(cacheTerrain = true))
        val player = run.field.world.player
        run.frames(3)
        run.click(Offset(90f, 50f))
        assertEquals(target, run.field.controls.playerTarget)
        run.frames(60)
        assertEquals(target.x, player.position.x, .1f)
        assertNull(run.field.controls.playerTarget)
        assertEquals(false, player.isMoving)

        run.click(Offset(90f, 50f))
        run.frames(2)
        run.key(Key.A, KeyEventType.KeyDown)
        run.frames(2)
        assertNull(run.field.controls.playerTarget)
        run.key(Key.A, KeyEventType.KeyUp)

        run.click(Offset(90f, 50f))
        run.frames(2)
        assertEquals(true, player.isMoving)
        run.field.isPaused = true
        run.frames(2)
        assertEquals(false, player.isMoving)
        run.click(Offset(90f, 50f))
        assertNull(run.field.controls.playerTarget)
        run.scene.close()
    }

    @Test
    fun clicksOnPanelsAndRightClicksOnGroundMoveNobody() {
        val run = Run(Field(cacheTerrain = true))
        run.frames(3)
        run.click(Offset(5f, 5f))
        assertNull(run.field.controls.playerTarget)
        run.rightClick(Offset(90f, 50f))
        assertNull(run.field.controls.playerTarget)
        run.click(Offset(15f, 15f))
        assertEquals(WorldPosition(-1.75f, -1.75f), run.field.controls.playerTarget)
        run.scene.close()
    }

    /** The player follows a walking character, stops near it and faces it. */
    @Test
    fun rightClickComesUpToCharacterAndActsOnce() {
        val run = Run(Field(cacheTerrain = true))
        val world = run.field.world
        val other = Robot(WorldPosition(2f, 0f), 2f)
        val silent = Robot(WorldPosition(2f, 0f), 2f)
        world.others += listOf(other, silent)
        var times = 0
        run.field.actions[other] = CharacterAction("talk", 1f) { times++ }
        run.frames(3)
        run.rightClick(Offset(90f, 50f))
        assertEquals(other.position, run.field.controls.playerTarget, "the one on top has no actions")
        repeat(300) {
            if (times == 0) other.move(Offset(0f, 1f), .016f)
            run.frames(1)
        }
        assertEquals(1, times)
        assertTrue(other.position.y > .3f)
        assertNull(run.field.controls.playerTarget)
        assertEquals(false, world.player.isMoving)
        val way = Offset(other.position.x - world.player.position.x, other.position.y - world.player.position.y)
        assertEquals(1f, way.getDistance(), .1f)
        assertEquals(DirectionWay.of(way), world.player.directionWay)
        run.scene.close()
    }

    @Test
    fun anotherOrderCancelsAction() {
        val cancels = listOf<Run.() -> Unit>(
            { click(Offset(50f, 90f)) },
            { key(Key.A, KeyEventType.KeyDown); frames(2); key(Key.A, KeyEventType.KeyUp) },
            { field.isPaused = true; frames(2); field.isPaused = false }
        )
        for (cancel in cancels) {
            val run = Run(Field(cacheTerrain = true))
            val other = Robot(WorldPosition(2f, 0f), 2f)
            run.field.world.others += other
            var times = 0
            run.field.actions[other] = CharacterAction("talk", .5f) { times++ }
            run.frames(3)
            run.rightClick(Offset(90f, 50f))
            run.frames(2)
            run.cancel()
            run.frames(120)
            assertEquals(0, times)
            assertNull(run.field.controls.playerTarget)
            run.scene.close()
        }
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
