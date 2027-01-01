package com.witerius.kit.engine.narrative

/** Texts of the editor. [code] is the language they are in. */
class NarrativeStrings(
    val code: String = "en",
    val back: String = "Back",
    val toStart: String = "To the start",
    val settings: String = "Settings",
    val relations: String = "Attitude to the main character",
    val useRelations: String = "Use in the game",
    val relationsHint: String = "Every character has values of its own. Answers in cards change them, and conditions of cards check them.",
    val relationsOff: String = "Turned off: effects and conditions in cards are hidden and do nothing, but they stay in the files and come back.",
    val parameterName: String = "Name",
    val min: String = "Min",
    val max: String = "Max",
    val initial: String = "At first",
    val relationRule: String = "The minimum has to be less than the maximum, and the first value between them.",
    val relationsLost: (String) -> String = { "Saving also removes from cards: $it" },
    val newRelation: String = "New parameter",
    val requirements: String = "Condition: attitude of the character (optional)",
    val requirementsHint: String = "The card opens only if the value fits. Otherwise it is skipped, and a card with an event waits for the next one.",
    val fallback: String = "Open if the others did not fit",
    val fallbackHint: String = "The card opens when no other card opens after the same answer.",
    /** On the board, so it has to be short. */
    val mayStop: String = "May stop here: no fallback card",
    val from: String = "from",
    val to: String = "to",
    val effect: String = "Effect",
    val needsCharacter: String = "Pick a character: it is their attitude that is checked and changed.",
    val addCard: String = "Add a card",
    val hintIdle: String = "To link cards, click the plus on the right of a card, then the circle on the left of another one. " +
        "A minus removes its link.\nDrag a card to move it. Right-click it for the menu. Drag the board to look around, scroll to zoom.",
    val hintPlacing: String = "Click a place for the new card. Esc cancels.",
    val hintLinking: String = "Now click the circle on the left of the card to lead to. Esc cancels.",
    val hintCopying: String = "Draw a frame around the cards to copy, or click one. Scroll to zoom if they do not fit. Esc cancels.",
    val copyCards: String = "Copy a chain",
    val paste: String = "Paste",
    val copied: (Int) -> String = { "Copied cards: $it. To paste, right-click the board or press Ctrl+V." },
    /** How many cards, and how many starts among them have to get a new event id. */
    val pasted: (Int, Int) -> String = { cards, starts -> "Pasted cards: $cards." + if (starts > 0) " Starts that need a new event id: $starts." else "" },
    val edit: String = "Edit",
    val delete: String = "Delete",
    val save: String = "Save",
    val cancel: String = "Cancel",
    val close: String = "Close",
    val retry: String = "Try again",
    val loading: String = "Loading",
    val loadFailed: String = "The narrative could not be opened",
    val saveFailed: String = "Could not save",
    val needsRestart: String = "The program was probably built again while running. Close it and start it again.",
    val search: String = "Search by name or id",
    val firstTab: String = "Story",
    val tabs: String = "Tabs",
    val newTab: String = "New tab",
    val renameTab: String = "Tab name",
    val tabNameTaken: String = "There is a tab or a folder with this name already",
    val tabNameRule: String = "The name becomes a folder: up to 40 characters, without \\ / : * ? \" < > | and without a dot at the end.",
    val recreated: (Int) -> String = { "Cards without files: $it. New empty ones were created in their place, and the links stayed." },
    val startTitle: String = "Start",
    val untitled: String = "Untitled",
    val deleteCard: (String) -> String = { "Delete the card \"$it\" with its links?" },
    val deleteTab: (String, Int) -> String = { name, cards -> "Delete the tab \"$name\" with all its cards ($cards)?" },
    val deleteEntry: (String, Int) -> String = { name, cards -> "Delete \"$name\"? Cards that will lose it: $cards." },
    val title: String = "Title (the same in all languages)",
    val dialogue: String = "Dialogue",
    val action: String = "Action",
    val event: String = "Event",
    val mainStart: String = "Main start",
    val separateStart: String = "Separate starting point",
    val startCondition: String = "Condition that starts the event (for the developer)",
    val eventId: String = "Event id",
    val eventIdEmpty: String = "Click the parts below to build the id",
    val eventIdOfStart: String = "A start opens when the game sends this event. Without an id it never opens.",
    val eventIdOfTask: String = "The task is done when the game sends this event. Without an id it does not get to the list of tasks.",
    val eventIdOfOther: String = "Usually not needed: the card opens right after the previous one. With an id it waits until the game sends this event.",
    val meetings: String = "Tell meetings apart",
    val meetingsHint: String = "One card opens the first time the event happens, and another one every time after that. A certain number may have a card of its own.",
    val meetingsBegin: String = "The cards appear on the board after saving. The line, the answers and the links of this card go to the card of the first meeting.",
    val meetingsEnd: String = "After saving, this card leads to the card of the first meeting. The other cards stay on the board without a link.",
    val firstMeeting: String = "First meeting",
    val repeatMeeting: String = "Next meetings",
    val numberedMeeting: (Long) -> String = { "Meeting No. $it" },
    val meetingNumber: String = "Meeting number",
    val repeatable: String = "Can open again",
    val repeatableHint: String = "The card opens every time the game sends the event, but ordinary cards with the same event go first. " +
        "Of several such cards, the one the story came to last opens.",
    val copy: String = "Copy",
    val clear: String = "Clear",
    val editParts: String = "Edit the buttons",
    val done: String = "Done",
    val newPart: String = "New button",
    val partRule: String = "A colon cannot be entered, it separates the parts. Spaces become dashes. Click a button to delete it, the ids on cards do not change.",
    val fromCatalog: String = "From the lists",
    val sameEvent: (String) -> String = { "Also starts: $it" },
    val partKind: String = "Type",
    val partWho: String = "Who",
    val partWhat: String = "Does what",
    val partTarget: String = "With what",
    val partResult: String = "Result",
    val description: String = "Description",
    val taskText: String = "Text of the task for the player",
    val narration: String = "Narration before the line, for the player (optional)",
    val character: String = "Character",
    val speech: String = "NPC line (optional)",
    val outcomes: String = "Answers and results",
    val outcome: String = "Answer or result",
    val characters: String = "Characters",
    val items: String = "Items",
    val locations: String = "Locations",
    val create: String = "Create",
    val emptyList: String = "Nothing here yet",
    val name: String = "Name",
    val id: String = "Id",
    val idRule: String = "Latin letters, digits, - and _. It must not repeat and cannot be changed later.",
    val sprite: String = "Sprite",
    val screenshot: String = "Screenshot",
    val spritePath: String = "Path to the sprite",
    val screenshotPath: String = "Path to the screenshot",
    val browse: String = "Browse",
    val noPicture: String = "No picture",
    val fromGame: String = "From the game",
    val gameArts: String = "Pictures from the code of the game",
    val missingArt: String = "The game has no such picture",
    val codePicture: String = "This is code, not a picture. To use what it draws, click \"From the game\".",
    val badPicture: String = "There is no such file, or it is not a picture",
    val unique: String = "Unique NPC",
    val uniqueHint: String = "The only one in the world. It does not change the id.",
    val sharedPicture: String = "Use for all localizations",
    val newLanguage: String = "New language",
    val languageName: String = "Name of the language",
    val languageCode: String = "Code",
    val nothingFound: String = "Nothing found",
    val alreadyAdded: String = "already added",
    val add: String = "Add",
    val deleteLanguage: (String) -> String = {
        "Remove the language \"$it\"? Its texts will no longer be shown, but they stay in the files and come back if you add it again."
    },
    val lastLanguage: String = "There must be at least one language. Add a new one, then you can remove this one."
) {
    /** Such as "Trust from 30 to 60". */
    fun limits(name: String, min: Int?, max: Int?): String =
        listOfNotNull(name, min?.let { "$from $it" }, max?.let { "$to $it" }).joinToString(" ")

    fun kind(kind: NarrativeKind): String = when (kind) {
        NarrativeKind.CHARACTER -> characters
        NarrativeKind.ITEM -> items
        NarrativeKind.LOCATION -> locations
    }

    fun pictureType(type: NarrativePictureType): String = when (type) {
        NarrativePictureType.SPRITE -> sprite
        NarrativePictureType.SCREENSHOT -> screenshot
    }

    fun partGroup(group: NarrativePartGroup): String = when (group) {
        NarrativePartGroup.KIND -> partKind
        NarrativePartGroup.WHO -> partWho
        NarrativePartGroup.WHAT -> partWhat
        NarrativePartGroup.TARGET -> partTarget
        NarrativePartGroup.RESULT -> partResult
    }

    /** The name of an exit from [NarrativeMeetings], or null if [exit] is an answer. */
    fun meeting(exit: String): String? = when (exit) {
        NarrativeMeetings.FIRST -> firstMeeting
        NarrativeMeetings.REPEAT -> repeatMeeting
        else -> NarrativeMeetings.numberOf(exit)?.let(numberedMeeting)
    }

    fun type(type: NarrativeCardType): String = when (type) {
        NarrativeCardType.DIALOGUE -> dialogue
        NarrativeCardType.ACTION -> action
        NarrativeCardType.EVENT -> event
    }

    companion object {
        val English = NarrativeStrings()

        /** Russian for Russian and English for all other languages. */
        fun of(code: String): NarrativeStrings = if (code.substringBefore('-') == "ru") Russian else English

        val Russian = NarrativeStrings(
            code = "ru",
            back = "Назад",
            toStart = "К старту",
            settings = "Настройки",
            relations = "Отношение к главному герою",
            useRelations = "Использовать в игре",
            relationsHint = "У каждого персонажа свои значения. Ответы в карточках меняют их, а условия карточек проверяют.",
            relationsOff = "Отключено: последствия и условия в карточках не видны и не действуют, но остаются в файлах и вернутся при включении.",
            parameterName = "Название",
            min = "От",
            max = "До",
            initial = "В начале",
            relationRule = "«От» должно быть меньше «До», а начальное значение между ними.",
            relationsLost = { "После сохранения пропадёт и из карточек: $it" },
            newRelation = "Новый параметр",
            requirements = "Условие: отношение персонажа (необязательно)",
            requirementsHint = "Карточка откроется, только если значение подходит. Иначе она пропускается, а карточка с событием ждёт следующего.",
            fallback = "Открыть, если остальные не подошли",
            fallbackHint = "Карточка откроется, когда после того же ответа не открылась ни одна другая.",
            mayStop = "Может оборваться: нет запасной",
            from = "от",
            to = "до",
            effect = "Последствие",
            needsCharacter = "Выберите персонажа: проверяется и меняется именно его отношение.",
            addCard = "Добавить карточку",
            hintIdle = "Чтобы связать карточки, нажмите плюс справа на одной, затем кружок слева на другой. Минус убирает свою связь.\n" +
                "Карточку можно перетащить, правая кнопка открывает её меню. Схему двигайте за пустое место, масштаб меняет колесо.",
            hintPlacing = "Щёлкните место для новой карточки. Esc отменяет.",
            hintLinking = "Теперь нажмите кружок слева на карточке, куда ведёт связь. Esc отменяет.",
            hintCopying = "Обведите рамкой карточки, которые надо скопировать, или щёлкните одну. Если не помещаются, отдалите схему колесом. Esc отменяет.",
            copyCards = "Скопировать цепочку",
            paste = "Вставить",
            copied = { "Скопировано карточек: $it. Вставить: правая кнопка на схеме или Ctrl+V." },
            pasted = { cards, starts -> "Вставлено карточек: $cards." + if (starts > 0) " Стартов, которым нужен новый id события: $starts." else "" },
            edit = "Отредактировать",
            delete = "Удалить",
            save = "Сохранить",
            cancel = "Отменить",
            close = "Закрыть",
            retry = "Повторить",
            loading = "Загрузка",
            loadFailed = "Не удалось открыть нарратив",
            saveFailed = "Не удалось сохранить",
            needsRestart = "Похоже, программу пересобрали, пока она работала. Закройте её и запустите снова.",
            search = "Поиск по имени или id",
            firstTab = "Сюжет",
            tabs = "Вкладки",
            newTab = "Новая вкладка",
            renameTab = "Название вкладки",
            tabNameTaken = "Вкладка или каталог с таким названием уже есть",
            tabNameRule = "По названию создаётся каталог: до 40 знаков, без \\ / : * ? \" < > | и без точки в конце.",
            recreated = { "Карточек без файлов: $it. Вместо них созданы новые пустые, связи остались." },
            startTitle = "Старт",
            untitled = "Без названия",
            deleteCard = { "Удалить карточку «$it» вместе с её связями?" },
            deleteTab = { name, cards -> "Удалить вкладку «$name» со всеми карточками ($cards)?" },
            deleteEntry = { name, cards -> "Удалить «$name»? Карточек, где запись исчезнет: $cards." },
            title = "Название (одно на все языки)",
            dialogue = "Диалог",
            action = "Действие",
            event = "Событие",
            mainStart = "Основной старт",
            separateStart = "Обособленная точка старта",
            startCondition = "Условие, которое запускает событие (для разработчика)",
            eventId = "Id события",
            eventIdEmpty = "Соберите id из кнопок ниже",
            eventIdOfStart = "Стартовая карточка откроется, когда игра пришлёт это событие. Без id она не откроется.",
            eventIdOfTask = "Задание выполнится, когда игра пришлёт это событие. Без id оно не попадёт в список заданий.",
            eventIdOfOther = "Обычно не нужен: карточка откроется сразу после предыдущей. С id она будет ждать, пока игра пришлёт это событие.",
            meetings = "Различать встречи",
            meetingsHint = "В первый раз событие откроет одну карточку, а во все следующие другую. Для встречи с нужным номером можно добавить свою.",
            meetingsBegin = "Карточки появятся на схеме после сохранения. Реплика, ответы и связи этой карточки перейдут в карточку первой встречи.",
            meetingsEnd = "После сохранения эта карточка будет вести к карточке первой встречи. Остальные останутся на схеме без связи.",
            firstMeeting = "Первая встреча",
            repeatMeeting = "Повторные встречи",
            numberedMeeting = { "Встреча № $it" },
            meetingNumber = "Номер встречи",
            repeatable = "Можно открывать снова",
            repeatableHint = "Карточка открывается каждый раз, когда игра присылает событие, но сначала идут обычные карточки с тем же событием. " +
                "Из нескольких таких карточек открывается та, до которой история дошла последней.",
            copy = "Скопировать",
            clear = "Очистить",
            editParts = "Изменить кнопки",
            done = "Готово",
            newPart = "Новая кнопка",
            partRule = "Двоеточие ввести нельзя, оно разделяет части. Пробел станет дефисом. Нажмите на кнопку, чтобы удалить её, id в карточках не изменятся.",
            fromCatalog = "Из списков",
            sameEvent = { "Также запускает: $it" },
            partKind = "Вид",
            partWho = "Кто",
            partWhat = "Что делает",
            partTarget = "С чем",
            partResult = "Итог",
            description = "Описание",
            taskText = "Текст задания для игрока",
            narration = "Рассказ перед репликой, для игрока (необязательно)",
            character = "Персонаж",
            speech = "Реплика NPC (необязательно)",
            outcomes = "Варианты ответов и результатов",
            outcome = "Ответ или результат",
            characters = "Персонажи",
            items = "Предметы",
            locations = "Локации",
            create = "Создать",
            emptyList = "Пока ничего нет",
            name = "Имя",
            id = "Id",
            idRule = "Латинские буквы, цифры, - и _. Не должен повторяться, потом его не изменить.",
            sprite = "Спрайт",
            screenshot = "Принтскрин",
            spritePath = "Путь до спрайта",
            screenshotPath = "Путь до принтскрина",
            browse = "Обзор",
            noPicture = "Нет картинки",
            fromGame = "Из игры",
            gameArts = "Рисунки из кода игры",
            missingArt = "В игре нет такого рисунка",
            codePicture = "Это код, а не картинка. Чтобы взять то, что он рисует, нажмите «Из игры».",
            badPicture = "Такого файла нет, или это не картинка",
            unique = "Уникальный NPC",
            uniqueHint = "Такой персонаж в мире один. На id это не влияет.",
            sharedPicture = "Использовать для всех локализаций",
            newLanguage = "Новый язык",
            languageName = "Название языка",
            languageCode = "Код",
            nothingFound = "Ничего не найдено",
            alreadyAdded = "уже добавлен",
            add = "Добавить",
            deleteLanguage = {
                "Удалить язык «$it»? Его тексты перестанут показываться, но останутся в файлах и вернутся, если добавить его снова."
            },
            lastLanguage = "Должен быть хотя бы 1 язык. Добавьте новый, после этого можно будет удалить этот."
        )
    }
}
