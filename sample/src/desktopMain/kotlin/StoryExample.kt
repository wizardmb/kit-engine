package com.witerius.kit.sample

import com.witerius.kit.engine.items.ItemDetails
import com.witerius.kit.engine.items.ItemSettings
import com.witerius.kit.engine.items.MapItem
import com.witerius.kit.engine.math.WorldPosition
import com.witerius.kit.engine.narrative.NarrativeCardData
import com.witerius.kit.engine.narrative.NarrativeCardText
import com.witerius.kit.engine.narrative.NarrativeCardType
import com.witerius.kit.engine.narrative.NarrativeCatalogData
import com.witerius.kit.engine.narrative.NarrativeEffect
import com.witerius.kit.engine.narrative.NarrativeEntryData
import com.witerius.kit.engine.narrative.NarrativeEntryText
import com.witerius.kit.engine.narrative.NarrativeEventId
import com.witerius.kit.engine.narrative.NarrativeExample
import com.witerius.kit.engine.narrative.NarrativeGraph
import com.witerius.kit.engine.narrative.NarrativeItemAmount
import com.witerius.kit.engine.narrative.NarrativeLink
import com.witerius.kit.engine.narrative.NarrativePlacement
import com.witerius.kit.engine.narrative.NarrativeProject
import com.witerius.kit.engine.narrative.NarrativeStore
import com.witerius.kit.engine.narrative.NarrativeTab
import com.witerius.kit.engine.world.meadow.MeadowLand
import com.witerius.kit.engine.world.meadow.MeadowThing

/**
 * What a new user finds in the editor: Kolobok has lost his ball of yarn and asks KiT to bring it.
 * It is saved once, at the first start of the demo, as the same cards, items and places that an author makes by hand.
 */
internal object StoryExample {
    const val YARN = "ball-of-yarn"
    const val MEET = "event:player:meet:${Kolobok.ID}"
    const val TALK = "event:player:talk:${Kolobok.ID}"

    /** KiT sees it from the start, but has to walk there. */
    private val yarnPlace = WorldPosition(-8.5f, 3.5f)

    /** @param language of the titles, which are common to all languages */
    fun make(land: MeadowLand, language: String): NarrativeExample {
        val isRussian = language.substringBefore('-') == "ru"
        fun title(en: String, ru: String) = if (isRussian) ru else en
        val cards = linkedMapOf(
            "kolobok-hello" to said(
                title("Kolobok asks for help", "Колобок просит о помощи"), MEET,
                en = NarrativeCardText(
                    "A round ginger cat sits on the meadow and looks around sadly.", "Kolobok",
                    "Meow! I am Kolobok. I was playing with my ball of yarn, and it rolled away from me. I am round, but the yarn is rounder. Will you bring it to me?",
                    mapOf("yes" to "I will. Wait here.", "no" to "Not now, I am busy.")
                ),
                ru = NarrativeCardText(
                    "На лугу сидит круглый рыжий кот и грустно смотрит по сторонам.", "Колобок",
                    "Мяу! Я Колобок. Я играл с клубком, а он от меня укатился. Я круглый, но клубок круглее. Принесёшь его мне?",
                    mapOf("yes" to "Принесу. Жди здесь.", "no" to "Не сейчас, я занят.")
                )
            ).copy(
                type = NarrativeCardType.EVENT, outcomes = listOf("yes", "no"), effects = mapOf("yes" to sympathy(10), "no" to sympathy(-5)),
                startCondition = title("KiT comes up to Kolobok for the first time", "KiT в первый раз подошёл к Колобку")
            ),
            "kolobok-find" to NarrativeCardData(
                title("Find the yarn", "Найти клубок"), NarrativeCardType.ACTION, eventId = NarrativeEventId.found(YARN), items = listOf(YARN),
                startCondition = title("KiT picks the yarn up from the ground", "KiT поднял клубок с земли"),
                texts = mapOf("en" to NarrativeCardText(task = "Find Kolobok's ball of yarn"), "ru" to NarrativeCardText(task = "Найти клубок Колобка"))
            ),
            "kolobok-bring" to said(
                title("Bring the yarn", "Отнести клубок"), MEET,
                en = NarrativeCardText(
                    speakerName = "Kolobok", speech = "My yarn! Purr! You are a true friend. Now I will hold it with all four paws.",
                    outcomes = mapOf("care" to "Take care of it.", "play" to "Shall we play together?"), task = "Bring the yarn to Kolobok"
                ),
                ru = NarrativeCardText(
                    speakerName = "Колобок", speech = "Мой клубок! Мур! Ты настоящий друг. Теперь буду держать его всеми четырьмя лапами.",
                    outcomes = mapOf("care" to "Береги его.", "play" to "Поиграем вместе?"), task = "Отнести клубок Колобку"
                )
            ).copy(
                type = NarrativeCardType.ACTION, outcomes = listOf("care", "play"), effects = mapOf("care" to sympathy(10), "play" to sympathy(20)),
                itemChanges = listOf(NarrativeItemAmount(YARN, -1)), items = listOf(YARN),
                startCondition = title("KiT comes back to Kolobok with the yarn", "KiT вернулся к Колобку с клубком")
            ),
            "kolobok-hint" to said(
                title("Kolobok gives a hint", "Колобок подсказывает"), TALK,
                en = NarrativeCardText(speakerName = "Kolobok", speech = "The yarn is pink and could not roll far. Look around on the grass."),
                ru = NarrativeCardText(speakerName = "Колобок", speech = "Клубок розовый и далеко укатиться не мог. Поищи вокруг, в траве.")
            ).copy(isRepeatable = true, startCondition = rightClick(isRussian)),
            "kolobok-again" to said(
                title("Kolobok asks again", "Колобок просит ещё раз"), TALK,
                en = NarrativeCardText(speakerName = "Kolobok", speech = "You are back! Maybe you can look for my yarn now?", outcomes = mapOf("yes" to "All right, I will find it.", "no" to "Later.")),
                ru = NarrativeCardText(speakerName = "Колобок", speech = "Ты вернулся! Может, теперь поищешь мой клубок?", outcomes = mapOf("yes" to "Хорошо, найду.", "no" to "Потом."))
            ).copy(outcomes = listOf("yes", "no"), effects = mapOf("yes" to sympathy(10)), isRepeatable = true, startCondition = rightClick(isRussian)),
            "kolobok-friend" to said(
                title("Kolobok is happy", "Колобок доволен"), TALK,
                en = NarrativeCardText(speakerName = "Kolobok", speech = "Purr-purr! The yarn is with me, and so are you. What a good day!"),
                ru = NarrativeCardText(speakerName = "Колобок", speech = "Мур-мур! И клубок со мной, и ты рядом. Хороший день!")
            ).copy(isRepeatable = true, startCondition = rightClick(isRussian))
        )
        val places = listOf(
            "kolobok-hello" to (0 to 0), "kolobok-find" to (1 to 0), "kolobok-bring" to (2 to 0), "kolobok-friend" to (3 to 0),
            "kolobok-again" to (0 to 1), "kolobok-hint" to (1 to 1)
        ).map { [id, place] -> NarrativePlacement(id, place.first * COLUMN, place.second * ROW, folderOf(id, cards.getValue(id).title)) }
        val links = listOf(
            NarrativeLink("kolobok-hello", "kolobok-find", "yes"), NarrativeLink("kolobok-hello", "kolobok-hint", "yes"),
            NarrativeLink("kolobok-hello", "kolobok-again", "no"),
            NarrativeLink("kolobok-again", "kolobok-find", "yes"), NarrativeLink("kolobok-again", "kolobok-hint", "yes"),
            NarrativeLink("kolobok-find", "kolobok-bring"), NarrativeLink("kolobok-bring", "kolobok-friend")
        )
        val catalog = NarrativeCatalogData(
            characters = listOf(NarrativeEntryData(
                Kolobok.ID, "art:KIT_KOLOBOK", isUnique = true, texts = mapOf(
                    "en" to NarrativeEntryText("Kolobok", "A round cat who loves everything round."),
                    "ru" to NarrativeEntryText("Колобок", "Круглый кот, который любит всё круглое.")
                )
            )),
            items = listOf(NarrativeEntryData(
                YARN, "art:${MeadowThing.YARN_BALL.name}", texts = mapOf(
                    "en" to NarrativeEntryText("Ball of yarn", "Pink, soft and a little chewed. It belongs to Kolobok."),
                    "ru" to NarrativeEntryText("Клубок", "Розовый, мягкий и немного пожёванный. Это клубок Колобка.")
                )
            ))
        )
        val yarn = land.dryPlaceNear(yarnPlace)
        return NarrativeExample(
            NarrativeProject(
                NarrativeGraph(listOf(NarrativeTab(title("Kolobok", "Колобок"), "kolobok-hello", places, links))), cards, catalog, NarrativeStore.DEFAULT_LANGUAGES
            ),
            ItemSettings.Standard.with(YARN, ItemDetails(category = "quest")),
            listOf(MapItem("kolobok-yarn", YARN, yarn.x, yarn.y))
        )
    }

    private fun said(title: String, eventId: String, en: NarrativeCardText, ru: NarrativeCardText) =
        NarrativeCardData(title, eventId = eventId, speakerId = Kolobok.ID, texts = mapOf("en" to en, "ru" to ru))

    private fun sympathy(amount: Int) = listOf(NarrativeEffect("sympathy", amount))

    private fun rightClick(isRussian: Boolean) = if (isRussian) "Правая кнопка мыши по Колобку" else "A right click on Kolobok"

    /** The store writes the same name when it saves everything. */
    private fun folderOf(id: String, title: String) = "${title}_$id"

    /** Distance between cards on the board. */
    private const val COLUMN = 400
    private const val ROW = 420
}
