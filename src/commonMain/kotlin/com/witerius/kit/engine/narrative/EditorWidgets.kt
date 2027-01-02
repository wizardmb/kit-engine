package com.witerius.kit.engine.narrative

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

internal object EditorColors {
    val board = Color(0xFF15161C)
    val grid = Color(0xFF20222B)
    val panel = Color(0xFF232631)
    val card = Color(0xFF2A2D3A)
    val field = Color(0xFF181A22)
    val line = Color(0xFF454A5E)
    val text = Color(0xFFECEDF3)
    val muted = Color(0xFFA3A8BA)
    val accent = Color(0xFF7FB2FF)
    val link = Color(0xFF7C86A8)
    val danger = Color(0xFFFF8A80)
    val start = Color(0xFFFFD166)

    fun of(type: NarrativeCardType) = when (type) {
        NarrativeCardType.DIALOGUE -> Color(0xFF3E6FB5)
        NarrativeCardType.ACTION -> Color(0xFF3F8560)
        NarrativeCardType.EVENT -> Color(0xFF9A5B3C)
    }

    fun of(kind: NarrativeKind) = when (kind) {
        NarrativeKind.CHARACTER -> Color(0xFF6C5BB0)
        NarrativeKind.ITEM -> Color(0xFF9A7A2E)
        NarrativeKind.LOCATION -> Color(0xFF2F7F88)
    }
}

/** Picks a whole number from 0 to [max]. [onStart] is called before the first [onChange] of every drag. */
@Composable
internal fun Slider(
    label: String, value: Int, max: Int, onStart: () -> Unit, onChange: (Int) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true
) {
    val start by rememberUpdatedState(onStart)
    val change by rememberUpdatedState(onChange)
    Canvas(
        modifier.height(28.dp).semantics {
            contentDescription = label
            progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 0f..max.toFloat())
            if (enabled) setProgress {
                start()
                change(it.roundToInt().coerceIn(0, max))
                true
            }
        }.pointerInput(enabled, max) {
            if (!enabled) return@pointerInput
            val knob = KNOB.toPx()
            fun set(x: Float) = change(((x - knob) / (size.width - 2 * knob) * max).roundToInt().coerceIn(0, max))
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                start()
                set(down.position.x)
                drag(down.id) {
                    it.consume()
                    set(it.position.x)
                }
            }
        }
    ) {
        val knob = KNOB.toPx()
        val from = Offset(knob, center.y)
        val to = Offset(size.width - knob, center.y)
        val at = from + (to - from) * (value.toFloat() / max).coerceIn(0f, 1f)
        val color = if (enabled) EditorColors.accent else EditorColors.line
        drawLine(EditorColors.line, from, to, 4.dp.toPx(), StrokeCap.Round)
        drawLine(color, from, at, 4.dp.toPx(), StrokeCap.Round)
        drawCircle(color, knob, at)
    }
}

private val KNOB = 8.dp

internal enum class Glyph { PLUS, MINUS, CLOSE, PENCIL, ARROW, CHECK, LEFT, RIGHT, UP }

/** Drawn with lines, because fonts of the system may lack such symbols. */
internal fun DrawScope.drawGlyph(glyph: Glyph, center: Offset, radius: Float, color: Color, width: Float) {
    fun line(x0: Float, y0: Float, x1: Float, y1: Float) =
        drawLine(color, center + Offset(x0, y0) * radius, center + Offset(x1, y1) * radius, width, StrokeCap.Round)
    when (glyph) {
        Glyph.PLUS -> {
            line(-1f, 0f, 1f, 0f)
            line(0f, -1f, 0f, 1f)
        }
        Glyph.MINUS -> line(-1f, 0f, 1f, 0f)
        Glyph.LEFT -> {
            line(.4f, -.9f, -.5f, 0f)
            line(-.5f, 0f, .4f, .9f)
        }
        Glyph.RIGHT -> {
            line(-.4f, -.9f, .5f, 0f)
            line(.5f, 0f, -.4f, .9f)
        }
        Glyph.UP -> {
            line(-.9f, .4f, 0f, -.5f)
            line(0f, -.5f, .9f, .4f)
        }
        Glyph.CLOSE -> {
            line(-.8f, -.8f, .8f, .8f)
            line(-.8f, .8f, .8f, -.8f)
        }
        Glyph.CHECK -> {
            line(-.9f, 0f, -.25f, .7f)
            line(-.25f, .7f, 1f, -.7f)
        }
        Glyph.PENCIL -> {
            line(-1f, 1f, -.75f, .3f)
            line(-1f, 1f, -.3f, .75f)
            line(-.75f, .3f, .55f, -1f)
            line(-.3f, .75f, 1f, -.55f)
            line(.55f, -1f, 1f, -.55f)
        }
        Glyph.ARROW -> {
            line(-.9f, 0f, .8f, 0f)
            line(.1f, -.7f, .8f, 0f)
            line(.1f, .7f, .8f, 0f)
        }
    }
}

@Composable
internal fun Label(
    text: String, modifier: Modifier = Modifier, color: Color = EditorColors.text,
    size: Int = 14, bold: Boolean = false, maxLines: Int = Int.MAX_VALUE
) = BasicText(
    text, modifier, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
    style = TextStyle(color, size.sp, if (bold) FontWeight.SemiBold else FontWeight.Normal)
)

@Composable
internal fun TextButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    primary: Boolean = false, enabled: Boolean = true, color: Color = EditorColors.text
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier.clip(shape)
            .background(if (primary && enabled) EditorColors.accent else EditorColors.card)
            .border(1.dp, if (primary && enabled) EditorColors.accent else EditorColors.line, shape)
            .clickable(enabled, onClick = onClick)
            .defaultMinSize(minHeight = 36.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Label(text, color = if (!enabled) EditorColors.muted else if (primary) EditorColors.field else color, maxLines = 1)
    }
}

@Composable
internal fun GlyphButton(glyph: Glyph, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 28.dp) {
    Canvas(modifier.size(size).clip(CircleShape).background(EditorColors.card).clickable(onClick = onClick)) {
        drawGlyph(glyph, center, this.size.minDimension * .2f, EditorColors.text, 1.6.dp.toPx())
    }
}

@Composable
internal fun Checkbox(text: String, checked: Boolean, small: Boolean = false, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).clickable { onChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val shape = RoundedCornerShape(5.dp)
        Canvas(
            Modifier.size(20.dp).clip(shape).background(if (checked) EditorColors.accent else EditorColors.field)
                .border(1.dp, if (checked) EditorColors.accent else EditorColors.line, shape)
        ) { if (checked) drawGlyph(Glyph.CHECK, center, 5.dp.toPx(), EditorColors.field, 2.dp.toPx()) }
        Label(text, Modifier.padding(start = if (small) 6.dp else 10.dp), size = if (small) 12 else 14)
    }
}

@Composable
internal fun InputField(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier,
    lines: Int = 1, focused: Boolean = false, enabled: Boolean = true, placeholder: String = ""
) {
    var hasFocus by remember { mutableStateOf(false) }
    val requester = remember { FocusRequester() }
    if (focused) LaunchedEffect(Unit) { requester.requestFocus() }
    Column(modifier) {
        if (label.isNotEmpty()) Label(label, Modifier.padding(bottom = 4.dp), EditorColors.muted, 12)
        val shape = RoundedCornerShape(8.dp)
        BasicTextField(
            value, onChange,
            Modifier.fillMaxWidth().focusRequester(requester).onFocusChanged { hasFocus = it.isFocused }
                .background(EditorColors.field, shape)
                .border(1.dp, if (hasFocus) EditorColors.accent else EditorColors.line, shape)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            enabled = enabled,
            singleLine = lines == 1,
            minLines = lines,
            textStyle = TextStyle(if (enabled) EditorColors.text else EditorColors.muted, 14.sp),
            cursorBrush = SolidColor(EditorColors.accent)
        ) { field ->
            Box {
                if (value.isEmpty()) Label(placeholder, color = EditorColors.muted.copy(alpha = .6f), maxLines = lines)
                field()
            }
        }
    }
}

/** The picture of an entry, or its first letter if there is none. */
@Composable
internal fun EntryPreview(kind: NarrativeKind, name: String, image: ImageBitmap?, width: Dp, height: Dp) {
    Box(
        Modifier.size(width, height).clip(RoundedCornerShape(6.dp)).background(EditorColors.of(kind)),
        contentAlignment = Alignment.Center
    ) {
        if (image == null) Label(name.take(1).uppercase(), bold = true)
        else Canvas(Modifier.fillMaxSize()) { drawFitted(image, Offset.Zero, this.size) }
    }
}

/** Fits the whole picture into the area. */
internal fun DrawScope.drawFitted(image: ImageBitmap, topLeft: Offset, area: Size) {
    val scale = minOf(area.width / image.width, area.height / image.height)
    val width = image.width * scale
    val height = image.height * scale
    drawImage(
        image,
        dstOffset = IntOffset((topLeft.x + (area.width - width) / 2).toInt(), (topLeft.y + (area.height - height) / 2).toInt()),
        dstSize = IntSize(width.toInt().coerceAtLeast(1), height.toInt().coerceAtLeast(1)),
        filterQuality = FilterQuality.Medium
    )
}

/** Fills the whole area and cuts off what does not fit. */
internal fun DrawScope.drawCovering(image: ImageBitmap) {
    val scale = maxOf(size.width / image.width, size.height / image.height)
    val part = IntSize((size.width / scale).toInt().coerceAtMost(image.width), (size.height / scale).toInt().coerceAtMost(image.height))
    drawImage(
        image, IntOffset((image.width - part.width) / 2, (image.height - part.height) / 2), part,
        dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Medium
    )
}

/** The same picture if it is small enough, or a copy with the longer side of [side]. */
internal fun ImageBitmap.shrunk(side: Int): ImageBitmap {
    val scale = side.toFloat() / maxOf(width, height)
    if (scale >= 1f) return this
    val size = IntSize((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1))
    val copy = ImageBitmap(size.width, size.height)
    Canvas(copy).drawImageRect(this, dstSize = size, paint = Paint().apply { filterQuality = FilterQuality.Medium })
    return copy
}

/** Covers everything below, takes the focus and calls [onDismiss] on Esc. [refocus] changes when a nested modal closes. */
@Composable
internal fun Modal(onDismiss: () -> Unit, refocus: Any? = Unit, content: @Composable BoxScope.() -> Unit) {
    val requester = remember { FocusRequester() }
    LaunchedEffect(refocus) { requester.requestFocus() }
    Box(
        Modifier.fillMaxSize()
            .onEscape(onDismiss)
            .focusRequester(requester).focusable()
            .background(Color.Black.copy(alpha = .55f))
            .pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
            },
        content = content
    )
}

internal fun Modifier.onEscape(action: () -> Unit) = onKeyEvent {
    if (it.key != Key.Escape) return@onKeyEvent false
    if (it.type == KeyEventType.KeyDown) action()
    true
}

/** Picks one of a few options, all of them visible. */
@Composable
internal fun <T> SegmentSwitch(
    options: List<T>, selected: T, name: (T) -> String, color: (T) -> Color, onSelect: (T) -> Unit, modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(8.dp)
    Row(modifier.clip(shape).border(1.dp, EditorColors.line, shape)) {
        for (option in options) {
            val isSelected = option == selected
            Box(
                Modifier.weight(1f).background(if (isSelected) color(option) else EditorColors.field)
                    .clickable { onSelect(option) }.padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Label(name(option), color = if (isSelected) Color.White else EditorColors.muted, maxLines = 1)
            }
        }
    }
}
