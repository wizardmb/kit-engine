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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as GraphicsCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.camera.GameCamera
import com.witerius.kit.engine.controls.CharacterAction
import com.witerius.kit.engine.controls.ControlMode
import com.witerius.kit.engine.controls.ControlModes
import com.witerius.kit.engine.controls.KeyBindings
import com.witerius.kit.engine.controls.blocksField
import com.witerius.kit.engine.fog.FogOfWar
import com.witerius.kit.engine.fog.FogRevealer
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.math.Projection
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.pathfinding.PathGround
import com.witerius.kit.engine.rendering.KitDrawScope
import com.witerius.kit.engine.rendering.characters.BaseCharacter
import com.witerius.kit.engine.rendering.characters.BaseCharacterSkin
import com.witerius.kit.engine.rendering.characters.BaseCharacterType
import com.witerius.kit.engine.rendering.characters.CharacterArt
import com.witerius.kit.engine.rendering.characters.CharacterInt
import com.witerius.kit.engine.rendering.scenery.Scenery
import com.witerius.kit.engine.rendering.scenery.ScenerySheet
import com.witerius.kit.engine.rendering.scenery.ScenerySprite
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

    private class World(projection: Projection) : GameWorld {
        override val player = Robot(WorldPosition(0f, 0f), 4f)
        override var fog: FogOfWar? = null
        var ground: PathGround = PathGround.Open
        override fun groundFor(character: CharacterInt) = ground
        override val revealers = mutableListOf<FogRevealer>()
        val others = mutableListOf<Robot>()
        override val camera = GameCamera(projection).apply { follow(player, instant = true) }
    }

    private class Recorder : CharacterArt {
        /** The animation of every picture drawn. */
        val animations = mutableListOf<CharacterAnimation>()

        override fun draw(
            scope: KitDrawScope, center: Offset, sidePx: Float, direction: DirectionWay,
            frameIndex: Int, animation: CharacterAnimation, progress: Float
        ) {
            animations += animation
            scope.drawRect(Color.Red, center - Offset(sidePx, sidePx) / 2f, Size(sidePx, sidePx))
        }
    }

    private class Field(
        override val cacheTerrain: Boolean, projection: Projection = Projection.TOP_DOWN, private val offset: Float = 0f
    ) : BaseGameField<World>(World(projection)) {
        override fun groundOffsetOf(character: CharacterInt) = offset

        var groundDraws = 0
        var updates = 0
        public override var isPaused by mutableStateOf(false)
        public override var simplifyBelow = 0.dp
        override fun animationOf(character: CharacterInt) = CharacterAnimation.WALK
        val art = Recorder()
        var drawnDirection: DirectionWay? = null
        val actions = mutableMapOf<CharacterInt, CharacterAction>()
        override fun actionsFor(character: CharacterInt) = listOfNotNull(actions[character])

        /** What the player can do with a thing, by its subject. */
        val thingActions = mutableMapOf<Any?, CharacterAction>()
        var things = emptyList<Scenery>()
        override fun sceneryIn(viewport: Viewport) = things
        override fun actionsFor(thing: Scenery) = listOfNotNull(thingActions[thing.subject])
        override val highlightColor = Color.Magenta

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
            return art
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

        fun point(at: Offset) = scene.sendPointerEvent(PointerEventType.Move, at)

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

    @Test
    fun keysCanBeReassigned() {
        val run = Run(Field(cacheTerrain = true))
        val player = run.field.world.player
        run.frames(3)
        run.key(Key.D, KeyEventType.KeyDown)
        run.field.keyBindings = KeyBindings(right = Key.DirectionRight, switchMode = Key.Tab)
        run.frames(3)
        assertEquals(0f, player.position.x, "the old key is forgotten even while it is held")
        run.key(Key.DirectionRight, KeyEventType.KeyDown)
        run.frames(10)
        assertTrue(player.position.x > .3f)
        run.key(Key.DirectionRight, KeyEventType.KeyUp)
        for (type in listOf(KeyEventType.KeyDown, KeyEventType.KeyUp)) run.key(Key.Q, type)
        assertEquals(ControlMode.CHARACTER, run.field.controls.mode)
        for (type in listOf(KeyEventType.KeyDown, KeyEventType.KeyUp)) run.key(Key.Tab, type)
        assertEquals(ControlMode.STRATEGY, run.field.controls.mode)
        run.scene.close()
    }

    /** With only one mode the key does nothing and is left to the game. */
    @Test
    fun modesAreLimited() {
        val run = Run(Field(cacheTerrain = true))
        val controls = run.field.controls
        fun press(key: Key) = listOf(KeyEventType.KeyDown, KeyEventType.KeyUp).map { run.key(key, it) }
        run.frames(3)
        controls.modes = ControlModes.CHARACTER
        assertEquals(listOf(false, false), press(Key.Q))
        controls.enableStrategy()
        assertEquals(ControlMode.CHARACTER, controls.mode)

        controls.modes = ControlModes.STRATEGY
        assertEquals(ControlMode.STRATEGY, controls.mode)
        press(Key.Q)
        assertEquals(ControlMode.STRATEGY, controls.mode)
        run.key(Key.D, KeyEventType.KeyDown)
        run.frames(20)
        assertEquals(0f, run.field.world.player.position.x)
        assertTrue(run.field.world.camera.position.x > 1f)
        run.key(Key.D, KeyEventType.KeyUp)
        controls.modes = ControlModes.BOTH
        press(Key.Q)
        assertEquals(ControlMode.CHARACTER, controls.mode)
        run.scene.close()
    }

    /** The field shows 5 x 5 tiles, and the player sees only one and a half around. */
    @Test
    fun fogHidesGroundAndCharacters() {
        for (projection in listOf(Projection.TOP_DOWN, Projection.ISOMETRIC)) {
            val field = Field(cacheTerrain = true, projection)
            val fog = FogOfWar(50, 1.5f)
            field.world.fog = fog
            val near = Robot(WorldPosition(0f, -1f), 0f)
            val far = Robot(WorldPosition(-1.5f, 1.5f), 0f)
            field.world.others += listOf(near, far)
            val pressed = mutableListOf<CharacterInt>()
            for (character in listOf(near, far)) field.actions[character] = CharacterAction("act", 5f) { pressed += character }
            val run = Run(field)
            val image = run.frames(1)
            fun darkness(at: Offset) = image.getColor(at.x.toInt(), at.y.toInt()).let { maxOf(it shr 16 and 255, it shr 8 and 255) }
            assertTrue(darkness(Offset(51f, 52f)) > 230, "already the first picture is open around the player")
            val corner = if (projection.isTopDown) Offset(97f, 97f) else Offset(50f, 97f)
            assertTrue(darkness(corner) < 10, "${darkness(corner)}")
            assertEquals(2, field.art.animations.size, "the player and the near one")

            val viewport = field.world.camera.createViewport(Size(100f, 100f), 20f)
            run.rightClick(viewport.worldToScreen(far.position))
            run.frames(2)
            assertEquals(emptyList(), pressed)
            run.rightClick(viewport.worldToScreen(near.position))
            run.frames(2)
            assertEquals(listOf<CharacterInt>(near), pressed)

            // The camera sees nothing by itself.
            field.controls.enableStrategy()
            field.world.camera.moveTo(Offset(20f, 20f))
            run.frames(3)
            assertEquals(false, fog.isExplored(WorldPosition(20f, 20f)))
            run.scene.close()
        }
    }

    @Test
    fun alliesAndBuildingsLiftFog() {
        class Revealer(x: Float, override var revealsAs: FogRevealer.Kind?) : FogRevealer {
            override val position = WorldPosition(x, 0f)
        }
        val tower = Revealer(10f, FogRevealer.Kind.BUILDING)
        val soldier = Revealer(20f, null)
        val field = Field(cacheTerrain = true)
        val fog = FogOfWar(50, 1.5f, buildings = false)
        field.world.fog = fog
        field.world.revealers += listOf(tower, soldier)
        val run = Run(field)
        run.frames(2)
        fun seen() = listOf(field.world.player, tower, soldier).map { fog.isVisible(it.position) }
        assertEquals(listOf(true, false, false), seen())
        soldier.revealsAs = FogRevealer.Kind.ALLY
        run.frames(2)
        assertEquals(listOf(true, false, true), seen())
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

    private fun Bitmap.count(color: Color) = (0 until width).sumOf { x -> (0 until height).count { y -> getColor(x, y) == color.toArgb() } }

    /** A tile is 20 px. The picture is 40 x 40 px, but only the right half of it is painted. */
    private fun box(at: WorldPosition, subject: Any?, mirrored: Boolean = false): Scenery {
        val image = ImageBitmap(64, 64)
        GraphicsCanvas(image).drawRect(Rect(32f, 0f, 64f, 64f), Paint().apply { color = Color.Cyan })
        return Scenery(ScenerySprite(ScenerySheet(image, 32f), IntRect(0, 0, 64, 64), Offset(32f, 64f)), at, mirrored, subject)
    }

    @Test
    fun outlineShowsWhatCanBeClicked() {
        val run = Run(Field(cacheTerrain = true))
        val field = run.field
        val robot = Robot(WorldPosition(-2f, 0f), 2f)
        field.world.others += robot
        field.things = listOf(box(WorldPosition(1f, 2f), "heap"))
        run.frames(3)
        val onRobot = Offset(10f, 50f)
        val onHeap = Offset(80f, 70f)
        for (place in listOf(onRobot, onHeap)) {
            run.point(place)
            assertEquals(0, run.frames(2).count(Color.Magenta), "there is nothing to do")
        }
        field.actions[robot] = CharacterAction("talk", 1f) {}
        field.thingActions["heap"] = CharacterAction("search", 1f) {}
        run.point(onRobot)
        val robotEdge = run.frames(2)
        assertEquals(Color.Magenta.toArgb(), robotEdge.getColor(21, 50))
        assertEquals(Color.Red.toArgb(), robotEdge.getColor(10, 50))
        run.point(onHeap)
        val heapEdge = run.frames(2)
        assertEquals(Color.Magenta.toArgb(), heapEdge.getColor(91, 70))
        assertEquals(Color.Cyan.toArgb(), heapEdge.getColor(80, 70))
        assertEquals(Color.Green.toArgb(), heapEdge.getColor(21, 50))
        run.point(Offset(58f, 70f))
        assertEquals(0, run.frames(2).count(Color.Magenta), "the empty half of the picture")
        run.point(onHeap)
        field.isPaused = true
        assertEquals(0, run.frames(2).count(Color.Magenta))
        field.isPaused = false
        run.point(Offset(5f, 5f))
        assertEquals(0, run.frames(2).count(Color.Magenta), "a panel")
        field.things = listOf(box(WorldPosition(1f, 2f), "heap", mirrored = true))
        run.point(Offset(60f, 70f))
        assertTrue(run.frames(2).count(Color.Magenta) > 0)
        run.scene.close()
    }

    @Test
    fun rightClickComesUpToThing() {
        val run = Run(Field(cacheTerrain = true))
        var times = 0
        run.field.things = listOf(box(WorldPosition(1f, 2f), "heap"))
        run.field.thingActions["heap"] = CharacterAction("search", 1f) { times++ }
        run.frames(3)
        run.rightClick(Offset(80f, 70f))
        assertEquals(WorldPosition(1f, 2f), run.field.controls.playerTarget)
        run.frames(120)
        assertEquals(1, times)
        val at = run.field.world.player.position
        assertEquals(1f, Offset(1f - at.x, 2f - at.y).getDistance(), .1f)
        run.scene.close()
    }

    /** The heap stands on closed tiles, and the way ends two tiles away from its middle. */
    @Test
    fun wideThingIsReachedFromItsEdge() {
        for (farthest in listOf(1f, 3f)) {
            val run = Run(Field(cacheTerrain = true))
            run.field.world.ground = PathGround { x, _ -> if (x >= 2) PathGround.IMPASSABLE else 1f }
            var times = 0
            run.frames(3)
            run.field.controls.approach(WorldPosition(3.5f, .5f), 1f, farthest) { times++ }
            run.frames(200)
            assertEquals(if (farthest == 1f) 0 else 1, times)
            assertNull(run.field.controls.playerTarget)
            run.scene.close()
        }
    }

    /** Both are under the pointer. Whoever is nearer to the viewer covers the other. */
    @Test
    fun thingWinsOnlyInFrontOfCharacter() {
        for (depth in listOf(1.8f, 2.2f)) {
            val run = Run(Field(cacheTerrain = true))
            val robot = Robot(WorldPosition(1.5f, depth), 2f)
            run.field.world.others += robot
            run.field.things = listOf(box(WorldPosition(1f, 2f), "heap"))
            val done = mutableListOf<String>()
            run.field.actions[robot] = CharacterAction("talk", 5f) { done += "robot" }
            run.field.thingActions["heap"] = CharacterAction("search", 5f) { done += "heap" }
            run.frames(3)
            run.rightClick(Offset(80f, 89f))
            run.frames(2)
            assertEquals(listOf(if (depth < 2f) "heap" else "robot"), done)
            run.scene.close()
        }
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

    /** In a turned and squashed field clicks, keys, ground and characters agree with each other. */
    @Test
    fun isometricFieldWorksLikeTheSquareOne() {
        for (cached in listOf(true, false)) {
            val run = Run(Field(cached, Projection.ISOMETRIC, offset = .5f))
            val player = run.field.world.player
            val image = run.frames(3)
            // The ground covers every corner, and the character stands on its position instead of being around it.
            for ([x, y] in listOf(99 to 0, 0 to 99, 99 to 99)) assertEquals(Color.Green.toArgb(), image.getColor(x, y))
            assertEquals(Color.Red.toArgb(), image.getColor(50, 35))
            assertEquals(Color.Green.toArgb(), image.getColor(50, 55))

            run.click(Offset(90f, 50f))
            val target = run.field.controls.playerTarget!!
            assertEquals(1.414f, target.x, .01f)
            assertEquals(-1.414f, target.y, .01f)
            run.frames(60)
            assertEquals(target.x, player.position.x, .1f)
            assertEquals(DirectionWay.TOP_RIGHT, player.directionWay)

            val before = player.position
            run.key(Key.W, KeyEventType.KeyDown)
            run.frames(20)
            run.key(Key.W, KeyEventType.KeyUp)
            assertEquals(player.position.x - before.x, player.position.y - before.y, .01f)
            assertTrue(player.position.y < before.y - .3f)
            run.scene.close()
        }
    }

    /** Characters are 20 px here. The player keeps walking at any size. */
    @Test
    fun smallCharactersStandStillExceptPlayer() {
        val run = Run(Field(cacheTerrain = true))
        run.field.world.others += Robot(WorldPosition(2f, 0f), 1f)
        run.frames(3)
        assertEquals(setOf(CharacterAnimation.WALK), run.field.art.animations.toSet())
        run.field.simplifyBelow = 21.dp
        run.field.art.animations.clear()
        run.field.world.camera.moveTo(Offset(.1f, 0f))
        run.frames(2)
        // The idle picture comes from the cache, so it is drawn just once.
        assertEquals(1, run.field.art.animations.count { it == CharacterAnimation.IDLE })
        assertTrue(CharacterAnimation.WALK in run.field.art.animations)
        run.scene.close()
    }

    /** The picture is above the position, so that is where the click finds it. */
    @Test
    fun clickFindsPictureInIsometricField() {
        val run = Run(Field(cacheTerrain = true, Projection.ISOMETRIC, offset = .5f))
        val other = Robot(WorldPosition(1.4142f, -1.4142f), 2f)
        run.field.world.others += other
        run.field.actions[other] = CharacterAction("talk", 1f) {}
        run.frames(3)
        run.rightClick(Offset(90f, 60f))
        assertNull(run.field.controls.playerTarget)
        run.rightClick(Offset(90f, 40f))
        assertEquals(other.position, run.field.controls.playerTarget)
        run.scene.close()
    }
}
