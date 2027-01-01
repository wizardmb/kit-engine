package com.witerius.kit.engine.narrative

/**
 * Exits of a start that tells meetings apart, see [NarrativeCard.meetings]. Links begin from them as from answers.
 * The ids cannot be the same as ids of answers, which have no dash.
 */
internal object NarrativeMeetings {
    private const val PREFIX = "meeting-"

    /** For all the numbers that have no exit of their own. */
    const val REPEAT = PREFIX + "repeat"
    val FIRST = exitOf(1)

    fun exitOf(number: Long): String = PREFIX + number

    /** Null if it is not an exit for a certain number. */
    fun numberOf(exit: String): Long? = if (exit.startsWith(PREFIX)) exit.removePrefix(PREFIX).toLongOrNull() else null
}

/** Ids that links from the card may have as [NarrativeLink.outcome]: its answers, or meetings if it tells them apart. */
internal val NarrativeCardData.exits: List<String>
    get() = if (meetings.isEmpty()) outcomes else meetings.sorted().map(NarrativeMeetings::exitOf) + NarrativeMeetings.REPEAT

/** Where the card leads when its event happens for the time [number]. */
internal fun NarrativeCardData.exitAt(number: Long): String =
    if (number in meetings) NarrativeMeetings.exitOf(number) else NarrativeMeetings.REPEAT

/** What stays on a start that begins to tell meetings apart. It shows nothing by itself. */
internal fun NarrativeCardData.withoutContent(): NarrativeCardData = NarrativeCardData(
    title, type, separateStart, startCondition, eventId, speakerId, texts = speakerNames(), requirements = requirements, meetings = meetings
)

/** What such a start gives to the card of the first meeting. */
internal fun NarrativeCardData.contentOnly(title: String): NarrativeCardData = copy(
    title = title, type = if (type == NarrativeCardType.ACTION) NarrativeCardType.DIALOGUE else type, separateStart = false, startCondition = "",
    eventId = "", requirements = emptyList(), isFallback = false, isRepeatable = false, meetings = emptyList()
)

/** An empty card with the same character. */
internal fun NarrativeCardData.sameSpeaker(title: String) = NarrativeCardData(title, speakerId = speakerId, texts = speakerNames())

private fun NarrativeCardData.speakerNames() =
    texts.mapValues { NarrativeCardText(speakerName = it.value.speakerName) }.filterValues { it != NarrativeCardText() }
