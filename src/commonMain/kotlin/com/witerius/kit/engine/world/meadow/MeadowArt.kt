package com.witerius.kit.engine.world.meadow

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.witerius.kit.engine.math.Viewport
import com.witerius.kit.engine.rendering.scenery.ScenerySheet
import com.witerius.kit.engine.rendering.scenery.ScenerySprite
import com.witerius.kit.engine.rendering.terrain.drawTerrain

/** Ground of [land], for BaseGameField.drawGround. The larger the tiles, the more details they have. */
fun DrawScope.drawMeadow(land: MeadowLand, viewport: Viewport) = drawTerrain(viewport) { x, y, origin, tile ->
    drawTile(land.groundAt(x, y), x, y, origin, tile)
}

private fun DrawScope.drawTile(ground: MeadowGround, x: Int, y: Int, origin: Offset, tile: Size) {
    drawRect(ground.color, origin, tile)
    if ((x xor y) and 1 == 0) drawRect(Color(0x0DFFFFFF), origin, tile)
    val step = tile.width
    if (step < 12f) return
    val point = origin + Offset(.25f, .68f) * step
    if (ground.isGreen) {
        drawLine(Color(0x5571A379), point, point + Offset(-.05f, -.09f) * step, step * .03f)
        drawLine(Color(0x5571A379), point, point + Offset(.06f, -.07f) * step, step * .03f)
        if (step >= 64f) drawLine(Color(0x88639664), point, point + Offset(.01f, -.13f) * step, step * .018f)
    } else if (ground == MeadowGround.WATER) {
        drawLine(Color(0x66FFFFFF), point, point + Offset(step * .24f, 0f), step * .024f)
    }
}

/** Pictures of [MeadowThing], all on one sheet. */
internal object MeadowArt {
    /** Pixels in a tile of the sheet, enough for the nearest zoom. */
    private const val TILE = 128f
    private const val CELL = 192
    private val FOOT = Offset(CELL / 2f, 152f)

    private val sprites: List<ScenerySprite> by lazy {
        val kinds = MeadowThing.entries
        val sheet = ScenerySheet(image(IntSize(CELL * kinds.size, CELL)) {
            for (kind in kinds) translate(kind.ordinal * CELL + FOOT.x, FOOT.y) { drawThing(kind) }
        }, TILE)
        kinds.map { ScenerySprite(sheet, IntRect(IntOffset(it.ordinal * CELL, 0), IntSize(CELL, CELL)), FOOT) }
    }

    fun sprite(kind: MeadowThing): ScenerySprite = sprites[kind.ordinal]

    /** A single thing for the editor. */
    fun picture(kind: MeadowThing): ImageBitmap = image(IntSize(CELL, CELL)) { translate(FOOT.x, FOOT.y) { drawThing(kind) } }

    /** The thing alone, as large as fits into the whole area. */
    fun DrawScope.drawLarge(kind: MeadowThing) = scale(size.width / CELL, Offset.Zero) { translate(FOOT.x, FOOT.y) { drawThing(kind) } }

    /** A few tiles of ground for the editor. */
    fun picture(ground: MeadowGround): ImageBitmap = image(IntSize(128, 128)) {
        for (y in 0..1) for (x in 0..1) drawTile(ground, x, y, Offset(x * 64f, y * 64f), Size(64f, 64f))
    }

    private fun image(size: IntSize, draw: DrawScope.() -> Unit) = ImageBitmap(size.width, size.height).also {
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(it), Size(size.width.toFloat(), size.height.toFloat()), draw)
    }

    /** The thing stands on (0, 0). */
    private fun DrawScope.drawThing(kind: MeadowThing) = when (kind) {
        MeadowThing.FLOWERS -> {
            drawLine(Color(0x88639664), Offset.Zero, Offset(0f, -.1f) * TILE, TILE * .02f)
            drawCircle(Color(0xFFFFFADE), TILE * .046f, Offset(0f, -.1f) * TILE)
            drawCircle(Color(0xFFFFBA45), TILE * .019f, Offset(0f, -.1f) * TILE)
        }
        MeadowThing.TALL_GRASS -> {
            shadow(.2f)
            for ([x, height] in listOf(-.2f to .24f, .19f to .27f, -.1f to .36f, .09f to .38f, 0f to .44f)) {
                val blade = Path().apply {
                    moveTo((x * .4f - .03f) * TILE, 0f)
                    quadraticTo(x * .5f * TILE, -height * .6f * TILE, x * TILE, -height * TILE)
                    quadraticTo((x * .5f + .05f) * TILE, -height * .5f * TILE, (x * .4f + .03f) * TILE, 0f)
                    close()
                }
                drawPath(blade, if (x < 0f) Color(0xFF63A878) else Color(0xFF74B884))
            }
        }
        MeadowThing.BUSH -> {
            shadow(.46f)
            for ([x, y, radius] in listOf(Triple(-.24f, .2f, .22f), Triple(.24f, .2f, .22f), Triple(0f, .36f, .29f)))
                drawCircle(Color(0xFF5FA377), radius * TILE, Offset(x, -y) * TILE)
            for ([x, y, radius] in listOf(Triple(-.25f, .26f, .14f), Triple(.2f, .28f, .13f), Triple(-.03f, .45f, .18f)))
                drawCircle(Color(0xFF7ABD8A), radius * TILE, Offset(x, -y) * TILE)
        }
        MeadowThing.STONE -> {
            shadow(.44f)
            val stone = Path().apply {
                moveTo(-.4f * TILE, 0f)
                quadraticTo(-.42f * TILE, -.32f * TILE, -.14f * TILE, -.42f * TILE)
                quadraticTo(.24f * TILE, -.5f * TILE, .36f * TILE, -.2f * TILE)
                quadraticTo(.46f * TILE, .04f * TILE, .26f * TILE, .06f * TILE)
                quadraticTo(-.2f * TILE, .1f * TILE, -.4f * TILE, 0f)
                close()
            }
            drawPath(stone, Color(0xFF9DAAB5))
            drawLine(Color(0x99E3EAEE), Offset(-.2f, -.3f) * TILE, Offset(.06f, -.36f) * TILE, TILE * .06f, StrokeCap.Round)
        }
        MeadowThing.STUMP -> {
            shadow(.42f)
            for (x in listOf(-.3f, .3f)) drawOval(BARK, Offset(x - .1f, -.06f) * TILE, Size(.2f, .12f) * TILE)
            drawRect(BARK, Offset(-.28f, -.3f) * TILE, Size(.56f, .3f) * TILE)
            drawOval(BARK, Offset(-.28f, -.08f) * TILE, Size(.56f, .16f) * TILE)
            for (x in listOf(-.16f, .02f, .17f)) drawLine(DARK_BARK, Offset(x, -.18f) * TILE, Offset(x, -.02f) * TILE, TILE * .02f, StrokeCap.Round)
            drawCut(Offset(0f, -.3f), Size(.56f, .22f))
        }
        MeadowThing.LOG -> {
            shadow(.56f)
            drawLine(BARK, Offset(-.36f, -.15f) * TILE, Offset(.34f, -.15f) * TILE, TILE * .34f)
            drawOval(BARK, Offset(-.46f, -.32f) * TILE, Size(.2f, .34f) * TILE)
            drawLine(Color(0xFFB98F68), Offset(-.34f, -.25f) * TILE, Offset(.2f, -.25f) * TILE, TILE * .04f, StrokeCap.Round)
            for ([x, y] in listOf(-.24f to -.14f, 0f to -.07f)) drawLine(DARK_BARK, Offset(x, y) * TILE, Offset(x + .2f, y) * TILE, TILE * .02f, StrokeCap.Round)
            drawCut(Offset(.34f, -.15f), Size(.2f, .34f))
        }
        MeadowThing.FENCE -> {
            shadow(.6f)
            for (y in listOf(-.42f, -.2f)) drawLine(Color(0xFFC9A57C), Offset(-.62f, y) * TILE, Offset(.62f, y) * TILE, TILE * .08f, StrokeCap.Round)
            for (x in listOf(-.45f, 0f, .45f)) {
                val post = Path().apply {
                    moveTo((x - .07f) * TILE, .02f * TILE)
                    lineTo((x - .07f) * TILE, -.52f * TILE)
                    lineTo(x * TILE, -.62f * TILE)
                    lineTo((x + .07f) * TILE, -.52f * TILE)
                    lineTo((x + .07f) * TILE, .02f * TILE)
                    close()
                }
                drawPath(post, Color(0xFFDDBD95))
                drawLine(Color(0xFFB98F68), Offset(x + .05f, -.5f) * TILE, Offset(x + .05f, 0f) * TILE, TILE * .03f)
            }
        }
        MeadowThing.SIGNPOST -> {
            shadow(.22f)
            drawLine(BARK, Offset.Zero, Offset(0f, -.85f) * TILE, TILE * .09f, StrokeCap.Round)
            for ([y, way] in listOf(-.74f to 1f, -.48f to -1f)) {
                val board = Path().apply {
                    moveTo(-.26f * way * TILE, (y - .1f) * TILE)
                    lineTo(.28f * way * TILE, (y - .1f) * TILE)
                    lineTo(.42f * way * TILE, y * TILE)
                    lineTo(.28f * way * TILE, (y + .1f) * TILE)
                    lineTo(-.26f * way * TILE, (y + .1f) * TILE)
                    close()
                }
                drawPath(board, Color(0xFFDDBD95))
                drawLine(DARK_BARK, Offset(-.16f * way, y) * TILE, Offset(.2f * way, y) * TILE, TILE * .025f, StrokeCap.Round)
            }
        }
        MeadowThing.YARN_BALL -> {
            shadow(.34f)
            val tail = Path().apply {
                moveTo(.1f * TILE, -.02f * TILE)
                quadraticTo(.36f * TILE, .1f * TILE, .44f * TILE, -.02f * TILE)
                quadraticTo(.5f * TILE, -.12f * TILE, .6f * TILE, -.02f * TILE)
            }
            drawPath(tail, YARN, style = Stroke(TILE * .035f, cap = StrokeCap.Round))
            val center = Offset(0f, -.25f) * TILE
            drawCircle(YARN, TILE * .27f, center)
            for ([turn, width] in listOf(30f to .5f, 30f to .24f, -40f to .36f)) rotate(turn, center) {
                drawOval(Color(0xFFF7A9B5), center - Offset(.25f, width / 2) * TILE, Size(.5f, width) * TILE, style = Stroke(TILE * .022f))
            }
        }
    }

    private val BARK = Color(0xFF9A7352)
    private val DARK_BARK = Color(0xFF7A5940)
    private val YARN = Color(0xFFE8788C)

    /** The end of a cut tree with its rings. */
    private fun DrawScope.drawCut(center: Offset, size: Size) {
        fun ring(color: Color, share: Float) = drawOval(color, (center - Offset(size.width, size.height) * (share / 2)) * TILE, size * share * TILE)
        ring(Color(0xFFE6C79C), 1f)
        ring(Color(0xFFCFA777), .66f)
        ring(Color(0xFFE6C79C), .5f)
        ring(Color(0xFFCFA777), .2f)
    }

    private fun DrawScope.shadow(radius: Float) =
        drawOval(Color(0x2E2F5D50), Offset(-radius, -radius * .3f) * TILE, Size(radius * 2, radius * .6f) * TILE)
}
