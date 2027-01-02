package com.witerius.kit.sample

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.decodeToImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.witerius.kit.engine.hud.HudChange
import com.witerius.kit.engine.hud.HudNotice
import com.witerius.kit.engine.hud.HudStrings
import com.witerius.kit.engine.items.ItemSettings
import com.witerius.kit.engine.items.MapItem
import com.witerius.kit.engine.items.MapItems
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.narrative.NarrativeArt
import com.witerius.kit.engine.narrative.NarrativeCard
import com.witerius.kit.engine.narrative.NarrativeCardData
import com.witerius.kit.engine.narrative.NarrativeEntry
import com.witerius.kit.engine.narrative.NarrativeGameEvent
import com.witerius.kit.engine.narrative.NarrativeItemChange
import com.witerius.kit.engine.narrative.NarrativeKind
import com.witerius.kit.engine.narrative.NarrativeProgress
import com.witerius.kit.engine.narrative.NarrativeProject
import com.witerius.kit.engine.narrative.NarrativeRecord
import com.witerius.kit.engine.narrative.NarrativeRelationChange
import com.witerius.kit.engine.narrative.NarrativeRunner
import com.witerius.kit.engine.narrative.NarrativeStep
import com.witerius.kit.engine.narrative.NarrativeStore
import com.witerius.kit.engine.rendering.scenery.ScenerySprite
import com.witerius.kit.engine.rendering.scenery.itemSprite
import com.witerius.kit.engine.world.meadow.MeadowLand
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the demo tells the editor about Kolobok. */
internal val storyEvents: List<NarrativeGameEvent> = (demoLanguage.substringBefore('-') == "ru").let { isRussian ->
    listOf(
        NarrativeGameEvent(StoryExample.MEET, Kolobok.ID, if (isRussian) "KiT подошёл" else "KiT comes up", Kolobok.NAME),
        NarrativeGameEvent(StoryExample.TALK, Kolobok.ID, if (isRussian) "KiT заговорил, правая кнопка мыши" else "KiT talks to him, right click", Kolobok.NAME)
    )
}

/**
 * What KiT has done since the program was started. The editor can reset cards in it. A real game keeps the records on disk,
 * but here the example has to begin anew every time.
 */
internal class StoryHistory : NarrativeProgress {
    val records = mutableStateListOf<NarrativeRecord>()

    override suspend fun load() = records.toList()

    override suspend fun save(history: List<NarrativeRecord>) {
        records.clear()
        records += history
    }
}

/** The cards from the editor while KiT walks on the meadow. */
internal class Story(
    private val store: NarrativeStore, private val project: NarrativeProject, private val places: List<MapItem>, val items: ItemSettings,
    private val history: StoryHistory, side: Int
) {
    private val languages = project.languages.map { it.code }
    private val language = demoLanguage.substringBefore('-')

    /** First the language of the system. */
    val codes: List<String> = listOf(language) + (languages - language)

    private val strings = HudStrings.of(demoLanguage)

    /** What the player has to be told about. */
    val notices = mutableStateListOf<HudNotice>()

    /** The state at the beginning, to see later if the author has reset something. */
    private val begun = history.records.toList()
    private var last = begun

    val runner = NarrativeRunner(project, begun) { record ->
        history.records += record
        last = history.records.toList()
        when (record) {
            is NarrativeItemChange -> notices += HudNotice(item(record.itemId)?.name ?: record.itemId, changes = listOf(HudChange(strings.inventory, record.amount)))
            is NarrativeRelationChange -> project.relations.parameters.find { it.id == record.relationId }?.let {
                notices += HudNotice(character(record.characterId)?.name ?: record.characterId, changes = listOf(HudChange(it.name(codes), record.amount)))
            }
            else -> Unit
        }
    }

    val mapItems = MapItems(places, runner, side)
    val hasKolobok = character(Kolobok.ID) != null
    val steps: List<NarrativeStep> get() = history.records.filterIsInstance<NarrativeStep>()

    private val sprites = HashMap<String, ScenerySprite>()
    private val pictures = mutableStateMapOf<String, ImageBitmap>()

    fun card(id: String): NarrativeCard? = project.cards[id]?.let(::card)

    fun card(data: NarrativeCardData): NarrativeCard = data.inLanguage(language, languages)

    fun character(id: String): NarrativeEntry? = project.catalog.find(NarrativeKind.CHARACTER, id)?.inLanguage(language, languages)

    fun item(id: String): NarrativeEntry? = project.catalog.find(NarrativeKind.ITEM, id)?.inLanguage(language, languages)

    /** Null until it is loaded, or if there is none. */
    fun picture(path: String): ImageBitmap? = pictures[path]

    fun spriteOf(itemId: String): ScenerySprite? {
        val path = item(itemId)?.picture ?: return null
        return sprites[itemId] ?: pictures[path.ifBlank { NO_PICTURE }]?.let { picture -> itemSprite(picture).also { sprites[itemId] = it } }
    }

    suspend fun loadPictures(arts: List<NarrativeArt>) {
        pictures[NO_PICTURE] = withContext(Dispatchers.Default) { NarrativeArt("parcel", "Parcel") { drawCircle(Color(0xFFFFCB79)) }.render() }
        for (entry in project.catalog.inLanguage(language, languages).let { it.items + it.characters }) {
            val path = entry.picture
            if (path.isBlank() || path in pictures) continue
            val picture = withContext(Dispatchers.Default) {
                try {
                    when (val art = NarrativeArt.idOf(path)) {
                        null -> store.readPicture(path)?.decodeToImageBitmap()
                        else -> arts.find { it.id == art }?.render()
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null // The item is shown without a picture of its own.
                }
            }
            (picture ?: pictures[NO_PICTURE])?.let { pictures[path] = it }
        }
    }

    /** Null until the first step: whoever KiT knows and stands next to is not met again. */
    private var isNear: Boolean? = null

    /** Call it after every step. A meeting happens by itself. */
    fun meet(kolobok: Kolobok, player: WorldPosition) {
        val distance = (player - kolobok.position).getDistance()
        val wasNear = (isNear ?: (runner.count(StoryExample.MEET) > 0)) && distance <= Kolobok.LEAVE_DISTANCE
        // KiT may have got the task to come here while standing here.
        val isExpected = runner.tasks.any { it.data.eventId == StoryExample.MEET }
        val meets = distance <= Kolobok.MEET_DISTANCE && (!wasNear || isExpected)
        isNear = wasNear || meets
        if (!meets) return
        kolobok.lookAt(player)
        runner.emit(StoryExample.MEET)
    }

    /** Returns false if he has nothing to say. */
    fun talk(kolobok: Kolobok, player: WorldPosition): Boolean {
        kolobok.lookAt(player)
        return runner.emit(StoryExample.TALK)
    }

    fun silence(kolobok: Kolobok): String {
        val name = character(kolobok.entityId)?.name?.ifBlank { null } ?: Kolobok.NAME
        return if (language == "ru") "$name молчит" else "$name says nothing"
    }

    /** Enter and the space bar go on, digits choose an answer. */
    fun handleKey(event: KeyEvent): Boolean {
        val outcomes = runner.current?.data?.outcomes ?: return false
        val index = digits.indexOf(event.key).takeIf { it >= 0 }
            ?: if (event.key == Key.Enter || event.key == Key.Spacebar) 0 else return false
        if (event.type != KeyEventType.KeyUp) return true
        if (outcomes.isEmpty()) runner.choose()
        else if (outcomes.size == 1 || event.key in digits) outcomes.getOrNull(index)?.let(runner::choose)
        return true
    }

    /** The author has changed nothing since [other] was opened. Then it may go on. */
    fun isSameAs(other: Story?): Boolean = other != null && project.graph == other.project.graph && project.cards == other.project.cards &&
        project.catalog == other.project.catalog && project.relations == other.project.relations && project.languages == other.project.languages &&
        places == other.places && items == other.items && begun == other.last

    companion object {
        private val digits = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)
        private const val NO_PICTURE = "no-picture"

        /** Null if there are no cards. Throws NarrativeFormatException if a file is damaged. */
        fun load(store: NarrativeStore, land: MeadowLand, history: StoryHistory): Story? {
            store.startWith { StoryExample.make(land, demoLanguage) }
            val project = store.load() ?: return null
            return Story(store, project, store.loadMapItems(), store.loadItems() ?: ItemSettings.Standard, history, land.side)
        }
    }
}
