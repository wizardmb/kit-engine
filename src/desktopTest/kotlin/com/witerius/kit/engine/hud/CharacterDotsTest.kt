package com.witerius.kit.engine.hud

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.test.Test
import kotlin.test.assertEquals

class CharacterDotsTest {
    private val colors = HudColors()
    private val dots = CharacterDots()

    /** The color in the middle of the unique character, who stands at (20, 20) in a crowd. */
    private fun colorOfUnique(kind: MapCharacters, color: String? = null): Color {
        val picture = ImageBitmap(40, 40)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(picture), Size(40f, 40f)) {
            dots.draw(this, kind, colors, color) { mark ->
                mark(Offset(20f, 20f), true)
                for (i in 0..8) mark(Offset(16f + i, 21f), false)
            }
        }
        return picture.toPixelMap()[20, 20]
    }

    @Test
    fun uniqueIsSeenInCrowd() {
        for (kind in listOf(MapCharacters.GROUPS, MapCharacters.EVERYONE)) {
            assertEquals(colors.unique, colorOfUnique(kind))
            assertEquals(Color(0xFF3D8BFF), colorOfUnique(kind, "#3D8BFF"))
        }
        assertEquals(Color.Transparent, colorOfUnique(MapCharacters.NONE))
    }
}
