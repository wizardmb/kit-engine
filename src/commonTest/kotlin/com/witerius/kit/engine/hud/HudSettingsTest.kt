package com.witerius.kit.engine.hud

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.witerius.kit.engine.narrative.movedBy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class HudSettingsTest {
    private val minimap = MinimapSettings()

    private fun problemOf(minimap: MinimapSettings) = HudSettings(minimap).problem()

    @Test
    fun wrongSettingsAreNoticed() {
        assertNull(problemOf(minimap))
        assertNotNull(problemOf(minimap.copy(size = 20)))
        assertNotNull(problemOf(minimap.copy(place = HudPlace(HudAnchor.TOP, y = -1))))
        assertNotNull(problemOf(minimap.copy(zooms = emptyList())))
        assertNotNull(problemOf(minimap.copy(zooms = listOf(24, 48, 96))))
        assertNotNull(problemOf(minimap.copy(startZoom = 3)))
        assertNull(HudSettings(notices = NoticeSettings(seconds = 30)).problem())
        assertNotNull(HudSettings(notices = NoticeSettings(seconds = 0)).problem())
        assertNull(HudSettings(uniqueColor = "#FF4fd8").problem())
        assertNotNull(HudSettings(uniqueColor = "pink").problem())
    }

    @Test
    fun noticesWaitForTheirTurn() {
        val notices = NoticesState(NoticeSettings())
        val all = List(6) { HudNotice("$it") }
        all.forEach(notices::show)
        assertEquals(all.take(4), notices.visible)
        notices.remove(all[1])
        assertEquals(listOf(all[0], all[2], all[3], all[4]), notices.visible)
        val off = NoticesState(NoticeSettings(isVisible = false))
        off.show(all[0])
        assertEquals(emptyList(), off.visible)
        assertEquals(listOf("+10", "−5"), listOf(HudChange("", 10), HudChange("", -5)).map { it.amountText })
    }

    @Test
    fun draggedPartStaysAtTheNearestEdge() {
        val size = Size(200f, 200f)
        val corner = HudPlace(HudAnchor.BOTTOM_LEFT, 16, 16)
        assertEquals(corner, corner.movedBy(Offset.Zero, size))
        assertEquals(HudPlace(HudAnchor.BOTTOM_LEFT, 46, 0), corner.movedBy(Offset(30f, 100f), size))
        // 1920x1080: from the left bottom corner right to the top right one.
        assertEquals(HudPlace(HudAnchor.TOP_RIGHT, 10, 20), corner.movedBy(Offset(1920f - 200 - 16 - 10, -(1080f - 200 - 16 - 20)), size))
        assertEquals(corner.copy(anchor = HudAnchor.CENTER), corner.movedBy(Offset(844f, -424f), size))
        assertEquals(corner, corner.movedBy(Offset(844f, -424f), size).movedBy(Offset(-844f, 424f), size))
    }
}
