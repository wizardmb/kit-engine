package com.witerius.kit.engine.narrative

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.witerius.kit.engine.math.Viewport
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

private const val MIN_ZOOM = 0.08f
private const val MAX_ZOOM = 2f
/** Below this zoom a card is a plain block without ports. */
private const val PORTS_ZOOM = 0.35f
/** Below this zoom a card shows only its title. */
private const val DETAILS_ZOOM = 0.6f
private const val DOUBLE_CLICK_MS = 350L

/** The board: draws the visible chunks and turns the mouse into actions. */
@Composable
internal fun BoardCanvas(
    state: NarrativeEditorState,
    strings: NarrativeStrings,
    onPress: () -> Unit,
    /** A card, or null for an empty place, then the place in pixels and on the board. */
    onMenu: (CardNode?, Offset, Offset) -> Unit,
    onEdit: (CardNode) -> Unit,
    onCopy: (List<CardNode>) -> Unit
) {
    val board = state.board
    val measurer = rememberTextMeasurer(cacheSize = 0)
    var pointer by remember { mutableStateOf<Offset?>(null) }
    var hover by remember(board) { mutableStateOf<BoardHit?>(null) }
    val currentOnPress by rememberUpdatedState(onPress)
    val currentOnMenu by rememberUpdatedState(onMenu)
    val currentOnEdit by rememberUpdatedState(onEdit)
    val currentOnCopy by rememberUpdatedState(onCopy)
    /** World point where the frame begins. */
    var frameStart by remember(board) { mutableStateOf<Offset?>(null) }

    val icon = when {
        state.mode is BoardMode.Resetting -> PointerIcon.Default
        state.mode != BoardMode.Browse -> PointerIcon.Crosshair
        hover != null && hover !is BoardHit.Body && hover !is BoardHit.Input -> PointerIcon.Hand
        else -> PointerIcon.Default
    }

    Canvas(
        Modifier.fillMaxSize().clipToBounds().pointerHoverIcon(icon).pointerInput(board) {
            fun world(screen: Offset): Offset {
                val scale = board.zoom * density
                return board.camera + (screen - Offset(size.width / 2f, size.height / 2f)) / scale
            }
            awaitPointerEventScope {
                var pressed: Offset? = null
                var grabbed: CardNode? = null
                /** From the corner of the grabbed card to the mouse. */
                var grip = Offset.Zero
                var dragging = false
                var last = Offset.Zero
                var clickedCard: CardNode? = null
                var clickedAt = 0L
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.first()
                    val at = change.position
                    val point = world(at)
                    when (event.type) {
                        PointerEventType.Scroll -> {
                            val factor = 1.15f.pow(-change.scrollDelta.y)
                            board.zoom = (board.zoom * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
                            board.camera += point - world(at)
                            state.changed()
                        }
                        PointerEventType.Press -> {
                            currentOnPress()
                            val hit = board.hit(point, board.zoom >= PORTS_ZOOM)
                            if (event.buttons.isSecondaryPressed) {
                                if (state.mode != BoardMode.Browse) state.mode = BoardMode.Browse
                                else if (!dragging) currentOnMenu(hit?.node, at, point)
                            } else if (event.buttons.isPrimaryPressed) {
                                when (val mode = state.mode) {
                                    BoardMode.Placing -> {
                                        state.addCard(point - NEW_CARD_GRIP)
                                        state.mode = BoardMode.Browse
                                    }
                                    is BoardMode.Linking -> {
                                        if (hit != null && hit.node !== mode.from) state.connect(mode.from, mode.outcome, hit.node)
                                        state.mode = BoardMode.Browse
                                    }
                                    BoardMode.Copying -> frameStart = point
                                    // The board only moves.
                                    is BoardMode.Resetting -> {
                                        pressed = at
                                        last = at
                                    }
                                    BoardMode.Browse -> when (hit) {
                                        is BoardHit.Plus -> state.mode = BoardMode.Linking(hit.node, hit.outcome)
                                        is BoardHit.Minus -> state.disconnect(hit.link.link)
                                        is BoardHit.Input -> Unit
                                        is BoardHit.Body, null -> {
                                            pressed = at
                                            last = at
                                            grabbed = hit?.node
                                            grip = hit?.let { point - it.node.position } ?: Offset.Zero
                                        }
                                    }
                                }
                                hover = null
                            }
                        }
                        PointerEventType.Release -> if (!event.buttons.isPrimaryPressed) {
                            val corner = frameStart
                            frameStart = null
                            if (corner != null && state.mode == BoardMode.Copying) {
                                val chosen = board.cardsIn(frame(corner, point))
                                // An empty frame is a miss, so the user may draw another one.
                                if (chosen.isNotEmpty()) {
                                    state.mode = BoardMode.Browse
                                    currentOnCopy(chosen)
                                }
                            }
                            val card = grabbed
                            if (dragging) {
                                if (card != null) state.saveGraph()
                            } else if (card != null && pressed != null) {
                                if (clickedCard === card && change.uptimeMillis - clickedAt < DOUBLE_CLICK_MS) {
                                    clickedCard = null
                                    currentOnEdit(card)
                                } else {
                                    clickedCard = card
                                    clickedAt = change.uptimeMillis
                                }
                            }
                            pressed = null
                            grabbed = null
                            dragging = false
                        }
                        PointerEventType.Exit -> pointer = null
                        PointerEventType.Move, PointerEventType.Enter -> {
                            pointer = at
                            val from = pressed
                            if (from == null) {
                                hover = if (state.mode is BoardMode.Resetting) null else board.hit(point, board.zoom >= PORTS_ZOOM)
                            } else {
                                if (!dragging && (at - from).getDistance() > viewConfiguration.touchSlop / 4) {
                                    dragging = true
                                    grabbed?.let(board::raise)
                                }
                                if (dragging) {
                                    val card = grabbed
                                    if (card != null) board.move(card, point - grip)
                                    else board.camera -= (at - last) / (board.zoom * density)
                                    last = at
                                    state.changed()
                                }
                            }
                        }
                    }
                    board.pointer = if (event.type == PointerEventType.Exit) null else world(at)
                }
            }
        }
    ) {
        state.revision
        val scale = board.zoom * density
        val viewport = Viewport(size, board.camera, scale)
        val area = Rect(board.camera - Offset(size.width, size.height) / (2 * scale), size / scale)
        drawRect(EditorColors.board)
        withTransform({
            translate(viewport.origin.x, viewport.origin.y)
            scale(scale, scale, Offset.Zero)
        }) {
            if (board.zoom >= PORTS_ZOOM) drawGrid(area)
            val painter = CardPainter(this, board, state, strings, measurer)
            val highlighted = (hover as? BoardHit.Minus)?.link
            val reset = (state.mode as? BoardMode.Resetting)?.reset
            painter.drawLinks(area, highlighted)
            if (reset != null) painter.drawResetLinks(area, reset)
            val reach = CardLayout.PORT_RADIUS
            for (node in board.cardsIn(area.inflate(reach))) {
                painter.drawCard(node, highlighted)
                if (reset != null) painter.drawResetMark(node, reset)
            }

            val mouse = pointer?.let { board.camera + (it - size.centerOffset()) / scale }
            when (val mode = state.mode) {
                BoardMode.Browse, is BoardMode.Resetting -> Unit
                BoardMode.Copying -> {
                    val corner = frameStart
                    if (corner != null && mouse != null) {
                        val chosen = frame(corner, mouse)
                        val width = 2f / board.zoom
                        for (node in board.cardsIn(chosen)) {
                            drawRoundRect(EditorColors.accent, node.position, node.bounds.size, CORNER, style = Stroke(width * 2))
                        }
                        drawRect(EditorColors.accent.copy(alpha = .12f), chosen.topLeft, chosen.size)
                        drawRect(EditorColors.accent, chosen.topLeft, chosen.size, style = Stroke(width))
                    }
                }
                BoardMode.Placing -> if (mouse != null) {
                    val corner = mouse - NEW_CARD_GRIP
                    drawRoundRect(EditorColors.accent.copy(alpha = .2f), corner, NEW_CARD_SIZE, CORNER)
                    drawRoundRect(EditorColors.accent, corner, NEW_CARD_SIZE, CORNER, style = Stroke(2f / board.zoom))
                    drawGlyph(Glyph.PLUS, corner + Offset(NEW_CARD_SIZE.width, NEW_CARD_SIZE.height) / 2f, 12f, EditorColors.accent, 3f)
                }
                is BoardMode.Linking -> {
                    val start = mode.from.position + mode.from.layout.output(mode.outcome).plus
                    if (mouse != null) drawPath(LinkNode.linkPath(start, mouse), EditorColors.accent, style = Stroke(3f))
                }
            }
        }
    }
}

private val CORNER = CornerRadius(10f)
private val NEW_CARD_SIZE = Size(CardLayout.WIDTH, 64f)
private val NEW_CARD_GRIP = Offset(CardLayout.WIDTH / 2, CardLayout.HEADER / 2)

private fun frame(a: Offset, b: Offset) = Rect(min(a.x, b.x), min(a.y, b.y), max(a.x, b.x), max(a.y, b.y))

private fun Size.centerOffset() = Offset(width / 2, height / 2)

private fun DrawScope.drawGrid(area: Rect) {
    val step = 128f
    val lines = ArrayList<Offset>()
    var x = floor(area.left / step) * step
    while (x <= area.right) {
        lines += Offset(x, area.top)
        lines += Offset(x, area.bottom)
        x += step
    }
    var y = floor(area.top / step) * step
    while (y <= area.bottom) {
        lines += Offset(area.left, y)
        lines += Offset(area.right, y)
        y += step
    }
    drawPoints(lines, PointMode.Lines, EditorColors.grid, 1f)
}

private class CardPainter(
    private val scope: DrawScope,
    private val board: NarrativeBoard,
    private val state: NarrativeEditorState,
    private val strings: NarrativeStrings,
    private val measurer: TextMeasurer
) {
    private val hasPorts = board.zoom >= PORTS_ZOOM
    private val hasDetails = board.zoom >= DETAILS_ZOOM

    fun drawLinks(area: Rect, highlighted: LinkNode?) = with(scope) {
        val links = board.linksIn(area)
        if (hasPorts) {
            for (link in links) if (link !== highlighted) drawPath(link.path, EditorColors.link, style = Stroke(2f))
        } else {
            // Curves do not differ from lines at this size, and lines go in one call.
            val points = ArrayList<Offset>(links.size * 2)
            for (link in links) {
                points += link.start
                points += link.end
            }
            drawPoints(points, PointMode.Lines, EditorColors.link, 1f / board.zoom)
        }
        if (highlighted != null) drawPath(highlighted.path, EditorColors.danger, style = Stroke(4f))
    }

    fun drawResetLinks(area: Rect, reset: NarrativeReset) = with(scope) {
        for (link in board.linksIn(area)) if (link.from.id in reset.cards && link.to.id in reset.cards) {
            drawPath(link.path, EditorColors.danger, style = Stroke(max(3f, 1.5f / board.zoom)))
        }
    }

    /** A frame around a card that will be reset, the others fade. */
    fun drawResetMark(node: CardNode, reset: NarrativeReset) = with(scope) {
        if (node.id in reset.cards || node.id == reset.cardId) {
            val width = if (node.id == reset.cardId) 5f else 3f
            drawRoundRect(EditorColors.danger, node.position, node.bounds.size, CORNER, style = Stroke(max(width, width / 2 / board.zoom)))
        } else {
            drawRoundRect(EditorColors.board.copy(alpha = .65f), node.position, node.bounds.size, CORNER)
        }
    }

    fun drawCard(node: CardNode, highlighted: LinkNode?) = with(scope) {
        val layout = node.layout
        val card = node.shown
        val at = node.position
        val size = Size(CardLayout.WIDTH, layout.height)
        val color = EditorColors.of(card.type)
        val isStart = node.id == board.startId || card.separateStart
        if (!hasPorts) {
            drawRect(color, at, size)
            if (isStart) drawRect(EditorColors.start, at, size, style = Stroke(4f / board.zoom))
            return@with
        }
        drawRoundRect(EditorColors.card, at, size, CORNER)
        drawRoundRect(color, at, Size(CardLayout.WIDTH, CardLayout.HEADER), CORNER)
        drawRect(color, at + Offset(0f, CardLayout.HEADER / 2), Size(CardLayout.WIDTH, CardLayout.HEADER / 2))
        val border = if (isStart) EditorColors.start else EditorColors.line
        drawRoundRect(border, at, size, CORNER, style = Stroke(if (isStart) 2.5f else 1f))
        text(node, "title", card.title.ifBlank { strings.untitled }, Offset(CardLayout.PADDING, 9f), TITLE)
        if (hasDetails) drawDetails(node, isStart)
        drawPorts(node, highlighted)
    }

    private fun DrawScope.drawDetails(node: CardNode, isStart: Boolean) {
        val layout = node.layout
        val card = node.shown
        val own = node.card
        val left = CardLayout.PADDING
        text(node, "type", strings.type(card.type), Offset(left, CardLayout.HEADER + 5f), SMALL, width = 80f)
        if (isStart) {
            val name = if (node.id == board.startId) strings.mainStart else strings.separateStart
            text(node, "start", name, Offset(left + 64f, CardLayout.HEADER + 5f), START, width = CONTENT - 64f)
        }
        text(node, "condition", card.startCondition, Offset(left, layout.conditionY), START)
        if (layout.eventLines > 0) text(node, "event", card.eventId, Offset(left, layout.eventY), EVENT, layout.eventLines)
        if (layout.repeats) text(node, "repeats", strings.repeatable, Offset(left, layout.repeatsY), EVENT)
        val requirements = card.requirements.joinToString { strings.limits(state.relationName(it.relation), it.min, it.max) }
        text(node, "requirements", requirements, Offset(left, layout.requirementsY), RELATION)
        if (card.isFallback) text(node, "fallback", strings.fallback, Offset(left, layout.fallbackY), RELATION)
        text(node, "items", itemsText(card.itemChanges), Offset(left, layout.itemsY), ITEMS)
        if (null in layout.stops) text(node, "stop", strings.mayStop, Offset(left, layout.stopY), WARNING)
        if (layout.taskLines > 0) text(node, "task", card.task.trim(), Offset(left, layout.taskY), BODY.orFaded(own.task), layout.taskLines)
        if (layout.descriptionLines > 0) {
            text(node, "description", card.description.trim(), Offset(left, layout.descriptionY), BODY.orFaded(own.description), layout.descriptionLines)
        }
        card.dialogue?.let {
            val speech = if (it.speakerName.isBlank()) it.text else "${it.speakerName}: ${it.text}"
            text(node, "dialogue", speech, Offset(left, layout.dialogueY), SPEECH.orFaded(own.dialogue?.text.orEmpty()), layout.dialogueLines)
        }
        layout.references.forEachIndexed { i, reference ->
            val entry = state.catalog.find(reference.kind, reference.id)
            val name = entry?.name?.ifBlank { null } ?: reference.id
            val local = Offset(left + i % 2 * CONTENT / 2, layout.referencesY + i / 2 * CardLayout.REFERENCE_ROW)
            val image = state.picture(entry?.picture)
            drawRoundRect(EditorColors.of(reference.kind), node.position + local, Size(24f, 24f), CornerRadius(5f))
            if (image != null) drawFitted(image, node.position + local, Size(24f, 24f))
            else text(node, "letter$i", name.take(1).uppercase(), local + Offset(7f, 3f), BODY, width = 17f)
            text(node, "reference$i", name, local + Offset(29f, 4f), SMALL, width = CONTENT / 2 - 33f)
        }
        card.outcomes.forEachIndexed { i, outcome ->
            val y = layout.outcomeY[i]
            drawLine(EditorColors.line, node.position + Offset(0f, y), node.position + Offset(CardLayout.WIDTH, y), 1f)
            val meeting = strings.meeting(outcome.id)
            val style = if (meeting != null) BODY else BODY.orFaded(own.outcomes[i].text)
            text(node, "outcome$i", meeting ?: outcome.text.ifBlank { strings.outcome }, Offset(left, y + 6f), style)
            val effects = outcome.effects.joinToString { "${state.relationName(it.relation)} ${if (it.amount > 0) "+" else ""}${it.amount}" }
            text(node, "effects$i", effects, Offset(left, y + 25f), RELATION)
            var notesY = y + 25f + if (effects.isEmpty()) 0f else CardLayout.LINE
            val items = itemsText(outcome.itemChanges)
            text(node, "items$i", items, Offset(left, notesY), ITEMS)
            if (items.isNotEmpty()) notesY += CardLayout.LINE
            if (outcome.id in layout.stops) text(node, "stop$i", strings.mayStop, Offset(left, notesY), WARNING)
        }
    }

    private fun itemsText(changes: List<NarrativeItemAmount>): String = changes.joinToString {
        val name = state.catalog.find(NarrativeKind.ITEM, it.item)?.name?.ifBlank { null } ?: it.item
        "$name ${if (it.amount > 0) "+" else ""}${it.amount}"
    }

    private fun DrawScope.drawPorts(node: CardNode, highlighted: LinkNode?) {
        val layout = node.layout
        val linking = state.mode as? BoardMode.Linking
        fun port(place: Offset, glyph: Glyph, active: Boolean) {
            val center = node.position + place
            drawCircle(if (active) EditorColors.accent else EditorColors.panel, CardLayout.PORT_RADIUS, center)
            drawCircle(EditorColors.accent, CardLayout.PORT_RADIUS, center, style = Stroke(1.5f))
            drawGlyph(glyph, center, 5f, if (active) EditorColors.field else EditorColors.accent, 1.8f)
        }
        fun minus(place: Offset, link: LinkNode) {
            val center = node.position + place
            val color = if (link === highlighted) EditorColors.danger else EditorColors.link
            drawCircle(EditorColors.panel, CardLayout.MINUS_RADIUS, center)
            drawCircle(color, CardLayout.MINUS_RADIUS, center, style = Stroke(1.5f))
            drawGlyph(Glyph.MINUS, center, 4f, color, 1.8f)
        }
        port(layout.input, Glyph.ARROW, linking != null && linking.from !== node)
        node.incoming.forEachIndexed { i, link -> minus(layout.inputMinus(i), link) }
        for (output in layout.outputs) {
            port(output.plus, Glyph.PLUS, linking?.from === node && linking.outcome == output.outcome)
            if (output.minuses.isEmpty()) continue
            val links = node.outgoing.filter { it.link.outcome == output.outcome }
            output.minuses.forEachIndexed { i, place -> minus(place, links[i]) }
        }
    }

    private fun DrawScope.text(
        node: CardNode, key: String, value: String, local: Offset, style: TextStyle, lines: Int = 1, width: Float = CONTENT
    ) {
        if (value.isBlank()) return
        // The rest does not fit anyway, and a long text takes long to measure.
        val shown = value.take(lines * 80)
        // The text of a label changes with the language.
        val layout = node.texts[key]?.takeIf { it.layoutInput.text.text == shown && it.layoutInput.style == style }
            ?: measurer.measure(
                shown, style, TextOverflow.Ellipsis, maxLines = lines,
                constraints = Constraints(maxWidth = width.toInt()), density = Density(1f)
            ).also { node.texts[key] = it }
        drawText(layout, topLeft = node.position + local)
    }

    /** Shows that the text has no translation yet and is in another language. */
    private fun TextStyle.orFaded(own: String) = if (own.isBlank()) copy(color = color.copy(alpha = .5f)) else this

    private companion object {
        const val CONTENT = CardLayout.WIDTH - CardLayout.PADDING * 2
        val TITLE = TextStyle(Color.White, 14.sp, FontWeight.SemiBold)
        val BODY = TextStyle(EditorColors.text, 12.sp, lineHeight = CardLayout.LINE.sp)
        val SPEECH = BODY.copy(fontStyle = FontStyle.Italic, color = Color(0xFFBBD4FF))
        val SMALL = TextStyle(EditorColors.muted, 11.sp)
        val START = TextStyle(EditorColors.start, 11.sp)
        val RELATION = TextStyle(Color(0xFFFF9FCB), 11.sp)
        val ITEMS = TextStyle(Color(0xFFE8C46A), 11.sp)
        val WARNING = TextStyle(EditorColors.danger, 11.sp, FontWeight.SemiBold)
        val EVENT = TextStyle(EditorColors.accent, 11.sp)
    }
}
