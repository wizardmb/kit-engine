package com.witerius.kit.engine.core

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.controls.CharacterAction
import com.witerius.kit.engine.controls.ControlManager
import com.witerius.kit.engine.controls.KeyBindings
import com.witerius.kit.engine.controls.blocksField
import com.witerius.kit.engine.controls.handleGameKeyEvent
import com.witerius.kit.engine.controls.handleGamePointerInput
import com.witerius.kit.engine.debug.PerformanceMonitor
import com.witerius.kit.engine.fog.FogPainter
import com.witerius.kit.engine.input.InputManager
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.rendering.characters.AtlasArt
import com.witerius.kit.engine.rendering.characters.CharacterArt
import com.witerius.kit.engine.rendering.characters.CharacterInt
import com.witerius.kit.engine.rendering.characters.drawCharacter
import com.witerius.kit.engine.rendering.scenery.Scenery
import com.witerius.kit.engine.rendering.drawOutline
import com.witerius.kit.engine.rendering.scenery.boundsIn
import com.witerius.kit.engine.rendering.scenery.boundsOnScreen
import com.witerius.kit.engine.rendering.scenery.draw
import com.witerius.kit.engine.rendering.scenery.isAt
import com.witerius.kit.engine.rendering.terrain.TerrainCache
import com.witerius.kit.engine.rendering.terrain.drawProjected
import com.witerius.kit.engine.rendering.terrain.terrainResolution
import com.witerius.kit.engine.world.GameWorld
import com.witerius.kit.engine.rendering.SpriteBatch
import com.witerius.kit.engine.rendering.SpriteCache
import kotlinx.coroutines.Dispatchers
import kotlin.time.measureTime

/**
 * Game field: loop, input, camera and draw order (terrain, characters, fog, HUD).
 *
 * A game extends this class and must define the world, tile size, terrain, visible characters,
 * their appearance and the update step. Override the rest as needed.
 *
 * An instance holds the field state, so create it with remember inside a composable.
 */
abstract class BaseGameField<W : GameWorld>(val world: W) {

    val monitor = PerformanceMonitor()

    private val input = InputManager()
    val controls = ControlManager(world, input)

    /** The player may change it at any time, for example in the settings of the game. */
    var keyBindings: KeyBindings by input::bindings

    private val focusRequester = FocusRequester()

    private val spriteBatch = SpriteBatch()
    private val terrainCache by lazy { TerrainCache(dispatcher = if (paintGroundInBackground) Dispatchers.Default else null) }

    private val fogPainter = FogPainter()

    /** What the player sees now, in draw order. */
    private var drawnCharacters = emptyList<CharacterInt>()
    private var drawnScenery = emptyList<Scenery>()
    private var drawnViewport: Viewport? = null

    /** On the screen in pixels, null while it is not over the field. */
    private var pointer by mutableStateOf<Offset?>(null)

    /** Tile size at zoom = 1. */
    protected abstract val cellSize: Dp

    /**
     * Draws the tiles of [viewport]. With [cacheTerrain] this is a cache region, not the whole screen.
     * The viewport always looks straight from above, and the engine applies the projection of the camera to the result.
     */
    protected abstract fun DrawScope.drawGround(viewport: Viewport)

    /**
     * Draws on top of the terrain and under all [characters], for example ropes between them or marks on the ground.
     * Called on every frame, unlike [drawGround].
     */
    protected open fun DrawScope.drawUnderCharacters(viewport: Viewport, characters: List<CharacterInt>) {}

    /** Characters to draw, in draw order. The engine itself leaves out those hidden by the fog of the world. */
    protected abstract fun charactersIn(viewport: Viewport): List<CharacterInt>

    /**
     * Trees, stones and other still things, from far to near by Projection.depthOf. Characters must be in the same order:
     * then those behind a tree are hidden by it, and those in front of it are not.
     */
    protected open fun sceneryIn(viewport: Viewport): List<Scenery> = emptyList()

    /** Flying characters, for example. They are drawn over all [sceneryIn] and must be the last in [charactersIn]. */
    protected open fun isAboveScenery(character: CharacterInt): Boolean = false

    /** Lifts the fog of the world around the player and the revealers of the world. The camera itself sees nothing. */
    private fun lookAround() {
        val fog = world.fog ?: return
        val revealers = world.revealers
        val eyes = ArrayList<WorldPosition>(revealers.size + 1)
        eyes += world.player.position
        for (revealer in revealers) if (revealer !== world.player && fog.isLiftedBy(revealer)) eyes += revealer.position
        fog.look(eyes)
    }

    protected abstract fun artOf(character: CharacterInt): CharacterArt

    /**
     * How far above its position the middle of the picture is, as a share of the character scale. With 0 the position is
     * the middle of the picture. Return CharacterDefinition.groundOffset to make characters stand on their positions.
     */
    protected open fun groundOffsetOf(character: CharacterInt): Float = 0f

    /** World step in seconds. Input is already applied; the engine updates world.camera right after. */
    protected abstract fun update(deltaTime: Float)

    /** Disable for dynamic terrain. Flat biomes need just one cached pixel per tile. */
    protected open val cacheTerrain: Boolean get() = true

    /**
     * For ground that takes long to paint: a change of zoom then shows a coarse picture for a moment instead of a pause.
     * [drawGround] is called on several threads at once and must not read Compose state.
     */
    protected open val paintGroundInBackground: Boolean get() = false

    /**
     * Override for detailed terrain. The viewport already includes zoom and display density.
     * One pixel is enough for flat tiles seen from above. Edges of turned tiles would be jagged with it.
     */
    protected open fun terrainPixelsPerTile(viewport: Viewport): Int =
        if (viewport.projection.isTopDown) 1 else terrainResolution(viewport.cellSize).coerceIn(8, 32)

    protected open fun animationOf(character: CharacterInt): CharacterAnimation = CharacterAnimation.IDLE

    /** Animation phase from 0 to 1. The idle frame at phase 0 comes from the cache. */
    protected open fun animationProgressOf(character: CharacterInt): Float = 0f

    /** From 0, the idle pose, to 1, [animationOf] alone. AnimationController counts it for smooth starts and stops. */
    protected open fun animationWeightOf(character: CharacterInt): Float = 1f

    /**
     * Characters smaller than this on the screen are drawn as soft still pictures: their steps cannot be made out anyway.
     * The player is always drawn in full. With 0 everyone is.
     */
    protected open val simplifyBelow: Dp get() = 0.dp

    /** Holds character graphics. To change the memory limit, set limitBytes before the field opens. */
    protected open val spriteCache: SpriteCache get() = SpriteCache.shared

    /**
     * Art of characters that may appear suddenly. Small still pictures of them stay in memory and are shown
     * until the real frames are ready. See [SpriteCache.keepStills].
     */
    protected open val preparedArts: Collection<AtlasArt> get() = emptyList()

    /** While true, the world and the controls stand still, for example behind a dialogue. Must be backed by Compose state. */
    protected open val isPaused: Boolean get() = false

    /** Keys of the game itself. Called before the keys of the engine, returns true if the key is taken. */
    protected open fun onKey(event: KeyEvent): Boolean = false

    /** Left click on the field, not called while [isPaused]. By default the player walks there, see [GameWorld.groundFor]. */
    protected open fun onPrimaryClick(target: WorldPosition) = controls.walkPlayerTo(target)

    /** What the player can do with [character], the main action first. By default nothing. */
    protected open fun actionsFor(character: CharacterInt): List<CharacterAction> = emptyList()

    /**
     * What the player can do with a [thing] from [sceneryIn], the main action first. By default nothing.
     * See [Scenery.subject] to find out what it is.
     */
    protected open fun actionsFor(thing: Scenery): List<CharacterAction> = emptyList()

    protected fun actionsFor(target: FieldTarget): List<CharacterAction> = when (target) {
        is FieldTarget.Character -> actionsFor(target.character)
        is FieldTarget.Thing -> actionsFor(target.scenery)
    }

    /**
     * Right click on the field, not called while [isPaused]. By default the player comes up to the character or the thing
     * there and does the first of [actionsFor].
     */
    protected open fun onSecondaryClick(target: WorldPosition) {
        targetAt(target)?.let { approach(it, actionsFor(it).first()) }
    }

    /** Sends the player to [target] to do [action] there. */
    protected fun approach(target: FieldTarget, action: CharacterAction) = when (target) {
        is FieldTarget.Character -> controls.approach(target.character, action.distance, action.perform)
        is FieldTarget.Thing -> controls.approach(target.position, action.distance, action.farthest, action.perform)
    }

    /**
     * What has an outline now, not asked while [isPaused]. By default this is what a right click would choose.
     * A menu over the field may keep its owner outlined.
     *
     * @param pointer null if it is not over the field
     */
    protected open fun highlightedAt(pointer: WorldPosition?): FieldTarget? = pointer?.let(::targetAt)

    protected open val highlightColor: Color get() = Color(0xFFFFD96A)

    /**
     * A character or a thing drawn at [point] that the player can do something with, see [actionsFor]. Of several characters
     * it is the one whose middle is the closest, because their pictures overlap. A thing wins only where it covers the character.
     */
    protected fun targetAt(point: WorldPosition): FieldTarget? {
        val viewport = drawnViewport ?: return null
        val character = charactersAt(point).filter { actionsFor(it).isNotEmpty() }.minByOrNull { distanceToMiddle(it, point) }
        if (character != null && isAboveScenery(character)) return FieldTarget.Character(character)
        val depth = character?.let { viewport.projection.depthOf(it.position.x, it.position.y) } ?: Float.NEGATIVE_INFINITY
        val screen = viewport.worldToScreen(point)
        val thing = drawnScenery.lastOrNull {
            viewport.projection.depthOf(it.position.x, it.position.y) > depth && it.boundsIn(viewport).inflate(POINT_REACH).contains(screen) &&
                world.fog?.isNoticed(it.position) != false && actionsFor(it).isNotEmpty() && it.isAt(screen, viewport, POINT_REACH)
        }
        return thing?.let(FieldTarget::Thing) ?: character?.let(FieldTarget::Character)
    }

    /** Characters drawn at [point], without the player, the topmost first. */
    protected fun charactersAt(point: WorldPosition): List<CharacterInt> =
        drawnCharacters.filter { it !== world.player && distanceToMiddle(it, point) <= it.scale * CLICK_RADIUS }.asReversed()

    /** From the middle of the picture, in tiles on the screen. */
    private fun distanceToMiddle(character: CharacterInt, point: WorldPosition): Float {
        val way = Offset(character.position.x - point.x, character.position.y - point.y)
        return (world.camera.projection.toScreen(way) - Offset(0f, groundOffsetOf(character) * character.scale)).getDistance()
    }

    /** UI on top of the field. A click between its buttons goes to the field, so give panels [blocksField]. */
    @Composable
    protected open fun BoxScope.Hud() {
    }

    /** Gives the keyboard back to the field, for example after a menu over it has closed. Call it while [Content] is shown. */
    fun requestFocus() {
        focusRequester.requestFocus()
    }

    @Composable
    fun Content(onBack: () -> Unit, modifier: Modifier = Modifier) = key(this) {
        val currentOnBack by rememberUpdatedState(onBack)
        // The first picture is drawn before the first step.
        remember { lookAround() }

        Box(modifier.fillMaxSize()) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .focusRequester(focusRequester)
                    .onFocusChanged { if (!it.hasFocus) input.clear() }
                    .onPreviewKeyEvent { onKey(it) || handleGameKeyEvent(it, input, controls) { currentOnBack() } }
                    .pointerInput(Unit) {
                        handleGamePointerInput(
                            world, cellSize.toPx(),
                            onPrimaryClick = { if (!isPaused) onPrimaryClick(it) },
                            onSecondaryClick = { if (!isPaused) onSecondaryClick(it) },
                            onPoint = { pointer = it }
                        )
                    }
                    .focusable()
            ) {
                drawField()
            }
            Hud()
        }

        GameLoop(monitor) { deltaTime ->
            if (isPaused) {
                controls.stop()
            } else {
                controls.update(deltaTime)
                update(deltaTime)
            }
            lookAround()
            world.camera.update(deltaTime)
        }

        LaunchedEffect(Unit) { focusRequester.requestFocus() }

        // Switching windows keeps focus inside Compose, but key releases are not delivered.
        val windowInfo = LocalWindowInfo.current
        LaunchedEffect(windowInfo) {
            snapshotFlow { windowInfo.isWindowFocused }.collect { focused ->
                if (!focused) input.clear()
            }
        }

        // The field may outlive the screen, and key releases no longer arrive after leaving it.
        DisposableEffect(Unit) { onDispose { input.clear() } }
    }

    private fun DrawScope.drawField() {
        val viewport = world.camera.createViewport(size, cellSize.toPx())

        val terrainDuration = measureTime {
            if (cacheTerrain) {
                terrainCache.draw(this, viewport, terrainPixelsPerTile(viewport)) { drawGround(it) }
            } else {
                drawProjected(viewport) { drawGround(it) }
            }
        }

        val charactersDuration = measureTime {
            val fog = world.fog
            val characters = charactersIn(viewport).let { all ->
                if (fog == null) all else all.filter { it === world.player || fog.isVisible(it.position) }
            }
            val scenery = sceneryIn(viewport)
            drawnCharacters = characters
            drawnScenery = scenery
            drawnViewport = viewport
            val highlighted = if (isPaused) null else highlightedAt(pointer?.let(viewport::screenToWorld))
            val highlightedCharacter = (highlighted as? FieldTarget.Character)?.character
            val highlightedThing = (highlighted as? FieldTarget.Thing)?.scenery
            val outlineWidth = OUTLINE_WIDTH.toPx()
            drawUnderCharacters(viewport, characters)
            val cache = spriteCache
            cache.groundSquash = viewport.projection.squash
            cache.keepStills(preparedArts)
            cache.beginFrame()
            spriteBatch.begin(monitor.batchingEnabled)
            val simplifyBelowPx = simplifyBelow.toPx()
            var nextScenery = 0
            fun depthOfScenery(index: Int) = if (index == scenery.size) Float.POSITIVE_INFINITY else
                scenery[index].position.let { viewport.projection.depthOf(it.x, it.y) }
            var nextDepth = depthOfScenery(0)
            fun drawScenery(item: Scenery) {
                // The top of a tree would stick out of the fog where the tree itself is still covered.
                if (fog?.isNoticed(item.position) == false) {
                    item.opacity = 0f
                    return
                }
                if (item === highlightedThing) {
                    spriteBatch.flush(this)
                    drawOutline(item.boundsIn(viewport), highlightColor, outlineWidth) {
                        spriteBatch.draw(this, item, viewport)
                        spriteBatch.flush(this)
                    }
                }
                spriteBatch.draw(this, item, viewport, fadeOf(item, viewport))
            }
            characters.forEach { character ->
                if (nextScenery < scenery.size) {
                    val depth = if (isAboveScenery(character)) Float.POSITIVE_INFINITY else
                        character.position.let { viewport.projection.depthOf(it.x, it.y) }
                    while (nextScenery < scenery.size && nextDepth <= depth) {
                        drawScenery(scenery[nextScenery++])
                        nextDepth = depthOfScenery(nextScenery)
                    }
                }
                val simplified = character.scale * viewport.cellSize < simplifyBelowPx && character !== world.player
                fun DrawScope.drawPicture() = drawCharacter(
                    character = character,
                    art = artOf(character),
                    frameIndex = 0,
                    animation = if (simplified) CharacterAnimation.IDLE else animationOf(character),
                    progress = if (simplified) 0f else animationProgressOf(character),
                    simplified = simplified,
                    batch = spriteBatch,
                    viewport = viewport,
                    cache = cache,
                    weight = if (simplified) 1f else animationWeightOf(character),
                    groundOffset = groundOffsetOf(character)
                )
                if (character === highlightedCharacter) {
                    spriteBatch.flush(this)
                    val side = character.scale * viewport.cellSize
                    val middle = viewport.worldToScreen(character.position) - Offset(0f, groundOffsetOf(character) * side)
                    // Long limbs may stick out of the square.
                    drawOutline(Rect(middle, side), highlightColor, outlineWidth) {
                        drawPicture()
                        spriteBatch.flush(this)
                    }
                }
                drawPicture()
            }
            while (nextScenery < scenery.size) drawScenery(scenery[nextScenery++])
            spriteBatch.flush(this)
            if (fog != null) fogPainter.draw(this, fog, viewport)
            monitor.spriteCalls = spriteBatch.calls
            monitor.visibleObjects = characters.size
            monitor.spriteBytes = cache.usedBytes
            monitor.spritesReduced = cache.isReduced
        }

        monitor.drawTimeTerrain = terrainDuration.inWholeNanoseconds / 1_000_000f
        monitor.drawTimeCharacters = charactersDuration.inWholeNanoseconds / 1_000_000f
    }

    /** A tree in front of the player becomes transparent little by little. */
    private fun DrawScope.fadeOf(item: Scenery, viewport: Viewport): Float {
        val player = world.player
        val projection = viewport.projection
        val isNearer = projection.depthOf(item.position.x, item.position.y) >
            projection.depthOf(player.position.x, player.position.y)
        val side = player.scale * viewport.cellSize
        val middle = viewport.worldToScreen(player.position) - Offset(0f, groundOffsetOf(player) * side)
        val covers = isNearer && item.sprite.boundsOnScreen(item, viewport).deflate(side * .2f).contains(middle)
        // One that has just come out of the fog starts from zero.
        item.opacity = if (covers && item.opacity > HIDING_OPACITY) (item.opacity - FADE_STEP).coerceAtLeast(HIDING_OPACITY)
        else (item.opacity + FADE_STEP).coerceAtMost(if (covers) HIDING_OPACITY else 1f)
        return item.opacity
    }

    private companion object {
        const val HIDING_OPACITY = .4f
        const val FADE_STEP = .05f

        /** Of the character scale. The corners of its square are usually empty. */
        const val CLICK_RADIUS = .4f

        /** In pixels. Small things and thin edges are easier to hit with it. */
        const val POINT_REACH = 4f
        val OUTLINE_WIDTH = 2.dp
    }
}
