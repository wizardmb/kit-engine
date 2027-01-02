package com.witerius.kit.engine.narrative

import androidx.compose.ui.geometry.Offset
import kotlin.math.max

/**
 * Where everything is on a card, relative to its top-left corner. One unit is one dp at zoom 1.
 *
 * The right edge holds a plus for the card and for every outcome, the left edge holds the input.
 * Every link adds a minus under the plus it starts from and under the input it comes to.
 */
internal class CardLayout(
    card: NarrativeCard, outgoing: List<NarrativeLink>, incoming: Int,
    /** Answers after which the dialogue may stop, see [mayStop]. Null is the card itself, if it has no answers. */
    val stops: Set<String?> = emptySet()
) {

    val conditionY: Float
    val eventY: Float
    val eventLines = lines(card.eventId, 2)
    /** Without an event there is nothing to repeat. */
    val repeats = card.isRepeatable && card.eventId.isNotEmpty() && card.type != NarrativeCardType.ACTION
    val repeatsY: Float
    val requirementsY: Float
    val fallbackY: Float
    val taskY: Float
    val taskLines = if (card.type == NarrativeCardType.ACTION) lines(card.task, 2) else 0
    val descriptionY: Float
    val descriptionLines = lines(card.description, 3)
    val dialogueY: Float
    val dialogueLines = card.dialogue?.let { lines("${it.speakerName}: ${it.text}", 2) } ?: 0
    val referencesY: Float
    val references: List<Reference> = NarrativeKind.entries.flatMap { kind -> card.references(kind).map { Reference(kind, it) } }
    val itemsY: Float
    /** The warning of a card without answers. */
    val stopY: Float
    val outcomeY: List<Float>
    val height: Float
    val input = Offset(0f, PORT_Y)

    class Reference(val kind: NarrativeKind, val id: String)
    /** The place to start a link from. [minuses] are in the order of the links. */
    class Output(val outcome: String?, val plus: Offset, val minuses: List<Offset>)

    val outputs: List<Output>

    init {
        var y = HEADER + 24f
        conditionY = y
        if (card.startCondition.isNotBlank()) y += LINE + 4f
        eventY = y
        if (eventLines > 0) y += eventLines * LINE + 4f
        repeatsY = y
        if (repeats) y += LINE + 4f
        requirementsY = y
        if (card.requirements.isNotEmpty()) y += LINE + 4f
        fallbackY = y
        if (card.isFallback) y += LINE + 4f
        taskY = y
        if (taskLines > 0) y += taskLines * LINE + 6f
        descriptionY = y
        if (descriptionLines > 0) y += descriptionLines * LINE + 6f
        dialogueY = y
        if (dialogueLines > 0) y += dialogueLines * LINE + 6f
        referencesY = y
        if (references.isNotEmpty()) y += (references.size + 1) / 2 * REFERENCE_ROW + 4f
        itemsY = y
        if (card.itemChanges.isNotEmpty()) y += LINE + 4f
        stopY = y
        if (null in stops) y += LINE + 4f

        val outputs = mutableListOf<Output>()
        fun output(outcome: String?, plusY: Float): Float {
            val count = outgoing.count { it.outcome == outcome }
            outputs += Output(outcome, Offset(WIDTH, plusY), List(count) { Offset(WIDTH, plusY + MINUS_STEP * (it + 1)) })
            return plusY + MINUS_STEP * count + PORT_Y
        }
        y = max(y, output(null, PORT_Y))
        outcomeY = card.outcomes.map { outcome ->
            val top = y
            y = output(outcome.id, top + OUTCOME_ROW / 2)
            val notes = (if (outcome.effects.isNotEmpty()) 1 else 0) + (if (outcome.itemChanges.isNotEmpty()) 1 else 0) + (if (outcome.id in stops) 1 else 0)
            y = max(y, top + OUTCOME_ROW + LINE * notes)
            top
        }
        this.outputs = outputs
        height = max(y, PORT_Y * 2 + MINUS_STEP * incoming) + 4f
    }

    fun output(outcome: String?): Output = outputs.first { it.outcome == outcome }
    fun inputMinus(index: Int) = Offset(0f, PORT_Y + MINUS_STEP * (index + 1))

    companion object {
        const val WIDTH = 260f
        const val HEADER = 36f
        const val LINE = 17f
        const val PADDING = 18f
        const val REFERENCE_ROW = 28f
        const val OUTCOME_ROW = 30f
        const val PORT_Y = 18f
        const val PORT_RADIUS = 10f
        const val MINUS_RADIUS = 8f
        const val MINUS_STEP = 21f
        private const val LETTERS_IN_LINE = 28

        /** An estimate, so that the size does not depend on fonts. Longer text gets an ellipsis. */
        private fun lines(text: String, limit: Int): Int = when {
            text.isBlank() -> 0
            else -> text.lineSequence().take(limit).sumOf { it.length / LETTERS_IN_LINE + 1 }.coerceAtMost(limit)
        }
    }
}
