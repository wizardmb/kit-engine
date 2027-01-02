package com.witerius.kit.engine.hud

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.witerius.kit.engine.entities.Positionable
import com.witerius.kit.engine.math.Projection
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.math.WorldPosition
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorldMapTest {
    private class TestPlanet : PlanetSource {
        override val side = 100
        override val projection = Projection.ISOMETRIC
        override val player = object : Positionable { override val position = WorldPosition(130f, -60f) }
        override fun DrawScope.drawGround(viewport: Viewport) {}
        override fun forEachCharacterIn(viewport: Viewport, visit: (WorldPosition, Boolean) -> Unit) {}
    }

    private val size = Size(1000f, 500f)
    private val map = WorldMapState(TestPlanet(), WorldMapSettings())

    @Test
    fun playerIsShownOnThePlanetAfterAWalkAroundIt() = assertEquals(WorldPosition(30f, 40f), map.player)

    @Test
    fun theWholePlanetFitsAtFirst() {
        val viewport = map.viewport(size)
        for (x in listOf(-50f, 50f)) for (y in listOf(-50f, 50f)) {
            val at = viewport.worldToScreen(WorldPosition(x, y))
            assertTrue(at.x in -.5f..1000.5f && at.y in -.5f..500.5f, "$at")
        }
    }

    @Test
    fun zoomKeepsThePlaceUnderThePointer() {
        val at = Offset(600f, 300f)
        val before = map.viewport(size).screenToWorld(at)
        map.zoom(3f, at, size)
        val after = map.viewport(size).screenToWorld(at)
        assertEquals(before.x, after.x, .01f)
        assertEquals(before.y, after.y, .01f)
        map.drag(Offset(-99999f, 0f), size)
        map.zoom(-99f, at, size)
        assertEquals(Offset(500f, 250f), map.viewport(size).worldToScreen(WorldPosition(0f, 0f)))
    }

    @Test
    fun nothingIsPointedAtOutsideThePlanet() {
        map.point(Offset(500f, 250f), size)
        assertEquals(WorldPosition(0f, 0f), map.pointed)
        map.point(Offset(1f, 1f), size)
        assertNull(map.pointed)
    }

    @Test
    fun windowOpensOnlyWhenItIsAllowed() {
        val hud = HudState(TestPlanet(), HudSettings(), { HudTheme() })
        hud.toggle(HudWindow.MAP)
        assertEquals(HudWindow.MAP, hud.window)
        assertTrue(hud.close())
        assertFalse(hud.close())
        val forbidden = HudState(TestPlanet(), HudSettings(), { HudTheme() }) { false }
        forbidden.toggle(HudWindow.MAP)
        assertNull(forbidden.window)
        val turnedOff = HudState(TestPlanet(), HudSettings(map = WorldMapSettings(isVisible = false)), { HudTheme() })
        turnedOff.toggle(HudWindow.MAP)
        assertNull(turnedOff.window)
    }
}
