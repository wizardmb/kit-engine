package com.witerius.kit.engine.narrative

import kotlinx.serialization.Serializable

/** Ids of events, such as `action:npc:find:item:need-react`. The parts go from the general to the particular. */
object NarrativeEventId {
    const val SEPARATOR = ":"

    fun of(parts: List<String>): String = parts.filter { it.isNotEmpty() }.joinToString(SEPARATOR)

    fun parts(id: String): List<String> = id.split(SEPARATOR).filter { it.isNotEmpty() }

    /** The player has taken the item from the map, see [NarrativeRunner.take]. Any of them, if there are several. */
    fun found(itemId: String): String = FOUND + itemId

    /** The item of an event [found], or null if [id] is another event. */
    internal fun foundItem(id: String): String? = id.takeIf { it.startsWith(FOUND) }?.removePrefix(FOUND)

    private const val FOUND = "event:player:find:"

    /** The closest text that can be a part: without the separator, and with dashes in place of spaces. */
    fun cleanPart(text: String): String = text.replace(SEPARATOR, "").replace(Regex("\\s+"), "-")
}

/**
 * An event that the code of the game sends about one of its characters. Pass the list of them to the editor,
 * and the author picks an event instead of building its id.
 *
 * @param id exactly what the game passes to [NarrativeRunner.emit]
 * @param characterId id of the character in the catalog
 * @param name what happens, shown in the editor
 * @param characterName shown while the character is not in the catalog
 */
class NarrativeGameEvent(val id: String, val characterId: String, val name: String, val characterName: String = characterId)

/** What a part of an event id tells. */
enum class NarrativePartGroup { KIND, WHO, WHAT, TARGET, RESULT }

/**
 * Parts that the editor offers for event ids, `events.json`. They are only buttons:
 * an id that is already on a card does not change with them.
 */
@Serializable
data class NarrativeEventParts(
    val kind: List<String> = listOf("action", "dialog", "event", "quest"),
    val who: List<String> = listOf("player", "npc", "npc-unical", "enemy"),
    val what: List<String> = listOf("meet", "find", "get", "give", "use", "talk", "choose", "kill", "build", "enter", "leave"),
    val target: List<String> = listOf("item", "artifact", "location", "building", "card"),
    val result: List<String> = listOf("success", "fail", "need-react")
) {
    fun of(group: NarrativePartGroup): List<String> = when (group) {
        NarrativePartGroup.KIND -> kind
        NarrativePartGroup.WHO -> who
        NarrativePartGroup.WHAT -> what
        NarrativePartGroup.TARGET -> target
        NarrativePartGroup.RESULT -> result
    }

    fun with(group: NarrativePartGroup, parts: List<String>): NarrativeEventParts = when (group) {
        NarrativePartGroup.KIND -> copy(kind = parts)
        NarrativePartGroup.WHO -> copy(who = parts)
        NarrativePartGroup.WHAT -> copy(what = parts)
        NarrativePartGroup.TARGET -> copy(target = parts)
        NarrativePartGroup.RESULT -> copy(result = parts)
    }
}
