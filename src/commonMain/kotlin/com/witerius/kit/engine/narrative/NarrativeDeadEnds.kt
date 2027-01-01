package com.witerius.kit.engine.narrative

private const val MAX_CHECKS = 10_000

/** The card stays until its event happens, and checks its requirements then. */
internal val NarrativeCardData.waitsForEvent: Boolean get() = eventId.isNotEmpty() && (type != NarrativeCardType.ACTION || meetings.isNotEmpty())

/** Opens every time its event happens, see [NarrativeCard.isRepeatable] and [NarrativeCard.meetings]. */
internal val NarrativeCardData.repeats: Boolean get() = (isRepeatable || meetings.isNotEmpty()) && waitsForEvent

/**
 * True if there are values of [relations] with which none of the cards that an answer leads to opens, so the dialogue stops there.
 * [effects] are what the answer itself does to its [speakerId]: after trust +10 there is no trust below 10.
 * Cards that need trust from 30 and up to 29 leave no such value. Having no [targets] at all is an ending on purpose.
 */
internal fun mayStop(
    targets: List<NarrativeCardData>, relations: List<NarrativeRelation>, speakerId: String = "", effects: List<NarrativeEffect> = emptyList()
): Boolean {
    if (targets.isEmpty() || targets.any { it.waitsForEvent }) return false
    val parameters = relations.associateBy { it.id }
    val conditions = targets.map { card ->
        if (card.speakerId.isEmpty()) emptyMap()
        else card.requirements.filter { it.relation in parameters }.associateBy { card.speakerId to it.relation }
    }
    if (conditions.any { it.isEmpty() }) return false

    // Whether a card opens changes only at the edges of the limits, so other values need no check.
    val edges = conditions.flatMap { it.keys }.distinct().map { key ->
        val parameter = parameters.getValue(key.second)
        val change = if (key.first == speakerId) effects.filter { it.relation == key.second }.sumOf { it.amount } else 0
        val lowest = (parameter.min + change).coerceIn(parameter.min, parameter.max)
        val highest = (parameter.max + change).coerceIn(parameter.min, parameter.max)
        val limits = conditions.mapNotNull { it[key] }
        val inner = limits.mapNotNull { it.min } + limits.mapNotNull { limit -> limit.max?.takeIf { it < highest }?.plus(1) }
        key to (inner.filter { it in lowest..highest } + lowest).distinct()
    }
    var checks = 0
    val values = HashMap<Pair<String, String>, Int>()
    fun stopsFrom(index: Int): Boolean {
        if (index == edges.size) {
            // With so many conditions it is safer to warn.
            return ++checks > MAX_CHECKS || conditions.none { card -> card.all { [key, limit] -> limit.isMetBy(values.getValue(key)) } }
        }
        val [key, points] = edges[index]
        return points.any { point ->
            values[key] = point
            stopsFrom(index + 1)
        }
    }
    return stopsFrom(0)
}
