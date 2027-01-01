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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.controls.ControlManager
import com.witerius.kit.engine.controls.handleGameKeyEvent
import com.witerius.kit.engine.controls.handleGamePointerInput
import com.witerius.kit.engine.debug.PerformanceMonitor
import com.witerius.kit.engine.input.InputManager
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.rendering.characters.CharacterArt
import com.witerius.kit.engine.rendering.characters.CharacterInt
import com.witerius.kit.engine.rendering.characters.drawCharacter
import com.witerius.kit.engine.rendering.terrain.TerrainCache
import com.witerius.kit.engine.world.GameWorld
import com.witerius.kit.engine.rendering.SpriteBatch
import com.witerius.kit.engine.rendering.SpriteCache
import kotlin.time.measureTime

/**
 * Game field: loop, input, camera and draw order (terrain, characters, HUD).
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

    private val spriteBatch = SpriteBatch()
    private val terrainCache = TerrainCache()

    /** Tile size at zoom = 1. */
    protected abstract val cellSize: Dp

    /** Draws the tiles of [viewport]. With [cacheTerrain] this is a cache region, not the whole screen. */
    protected abstract fun DrawScope.drawGround(viewport: Viewport)

    /** Characters to draw, in draw order. */
    protected abstract fun charactersIn(viewport: Viewport): List<CharacterInt>

    protected abstract fun artOf(character: CharacterInt): CharacterArt

    /** World step in seconds. Input is already applied; the engine updates world.camera right after. */
    protected abstract fun update(deltaTime: Float)

    /** Disable for dynamic terrain. Flat biomes need just one cached pixel per tile. */
    protected open val cacheTerrain: Boolean get() = true

    /** Override for detailed terrain. The viewport already includes zoom and display density. */
    protected open fun terrainPixelsPerTile(viewport: Viewport): Int = 1

    protected open fun animationOf(character: CharacterInt): CharacterAnimation = CharacterAnimation.IDLE

    /** Animation phase from 0 to 1. The idle frame at phase 0 comes from the cache. */
    protected open fun animationProgressOf(character: CharacterInt): Float = 0f

    /** From 0, the idle pose, to 1, [animationOf] alone. AnimationController counts it for smooth starts and stops. */
    protected open fun animationWeightOf(character: CharacterInt): Float = 1f

    /** Holds character graphics. To change the memory limit, set limitBytes before the field opens. */
    protected open val spriteCache: SpriteCache get() = SpriteCache.shared

    /** While true, the world and the controls stand still, for example behind a dialogue. Must be backed by Compose state. */
    protected open val isPaused: Boolean get() = false

    /** Keys of the game itself. Called before the keys of the engine, returns true if the key is taken. */
    protected open fun onKey(event: KeyEvent): Boolean = false

    /** Right click on the field, not called while [isPaused]. By default the player walks there, see [GameWorld.groundFor]. */
    protected open fun onSecondaryClick(target: WorldPosition) = controls.walkPlayerTo(target)

    /** UI on top of the field. */
    @Composable
    protected open fun BoxScope.Hud() {
    }

    @Composable
    fun Content(onBack: () -> Unit, modifier: Modifier = Modifier) = key(this) {
        val currentOnBack by rememberUpdatedState(onBack)
        val focusRequester = remember { FocusRequester() }

        Box(modifier.fillMaxSize()) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .focusRequester(focusRequester)
                    .onFocusChanged { if (!it.hasFocus) input.clear() }
                    .onPreviewKeyEvent { onKey(it) || handleGameKeyEvent(it, input, controls) { currentOnBack() } }
                    .pointerInput(Unit) {
                        handleGamePointerInput(world, cellSize.toPx()) { if (!isPaused) onSecondaryClick(it) }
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
                drawGround(viewport)
            }
        }

        val charactersDuration = measureTime {
            val characters = charactersIn(viewport)
            val cache = spriteCache
            cache.beginFrame()
            spriteBatch.begin(monitor.batchingEnabled)
            characters.forEach { character ->
                drawCharacter(
                    character = character,
                    art = artOf(character),
                    frameIndex = 0,
                    animation = animationOf(character),
                    progress = animationProgressOf(character),
                    batch = spriteBatch,
                    viewport = viewport,
                    cache = cache,
                    weight = animationWeightOf(character)
                )
            }
            spriteBatch.flush(this)
            monitor.spriteCalls = spriteBatch.calls
            monitor.visibleObjects = characters.size
            monitor.spriteBytes = cache.usedBytes
            monitor.spritesReduced = cache.isReduced
        }

        monitor.drawTimeTerrain = terrainDuration.inWholeNanoseconds / 1_000_000f
        monitor.drawTimeCharacters = charactersDuration.inWholeNanoseconds / 1_000_000f
    }
}
