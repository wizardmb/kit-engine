package com.witerius.kit.engine.narrative

/** Languages of the editor. [label] is what the switch shows. */
enum class NarrativeLanguage(val code: String, val label: String) {
    ENGLISH("en", "EN"),
    RUSSIAN("ru", "RU");

    val strings: NarrativeStrings get() = if (this == RUSSIAN) NarrativeStrings.Russian else NarrativeStrings.English

    companion object {
        /** English for languages the editor does not have. */
        fun of(code: String?): NarrativeLanguage = entries.find { it.code == code } ?: ENGLISH
    }
}

/** Texts of the editor. */
class NarrativeStrings(
    val back: String = "Back",
    val toStart: String = "To the start",
    val addCard: String = "Add a card",
    val hintIdle: String = "To link cards, click the plus on the right of a card, then the circle on the left of another one. " +
        "A minus removes its link.\nDrag a card to move it. Right-click it for the menu. Drag the board to look around, scroll to zoom.",
    val hintPlacing: String = "Click a place for the new card. Esc cancels.",
    val hintLinking: String = "Now click the circle on the left of the card to lead to. Esc cancels.",
    val edit: String = "Edit",
    val delete: String = "Delete",
    val save: String = "Save",
    val cancel: String = "Cancel",
    val close: String = "Close",
    val retry: String = "Try again",
    val loading: String = "Loading",
    val loadFailed: String = "The narrative could not be opened",
    val saveFailed: String = "Could not save",
    val firstTab: String = "Story",
    val newTab: String = "New tab",
    val renameTab: String = "Tab name",
    val startTitle: String = "Start",
    val untitled: String = "Untitled",
    val deleteCard: (String) -> String = { "Delete the card \"$it\" with its links?" },
    val deleteTab: (String, Int) -> String = { name, cards -> "Delete the tab \"$name\" with all its cards ($cards)?" },
    val deleteEntry: (String, Int) -> String = { name, cards -> "Delete \"$name\"? Cards that will lose it: $cards." },
    val title: String = "Title",
    val dialogue: String = "Dialogue",
    val action: String = "Action",
    val event: String = "Event",
    val mainStart: String = "Main start",
    val separateStart: String = "Separate starting point",
    val startCondition: String = "Condition that starts the chain",
    val description: String = "Description",
    val speakerName: String = "Character name",
    val speakerId: String = "Character id",
    val speech: String = "Line (optional)",
    val pickSpeaker: String = "Pick from the list",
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
    val chooseIcon: String = "Choose an icon",
    val badIcon: String = "This file is not a picture that can be opened"
) {
    fun kind(kind: NarrativeKind): String = when (kind) {
        NarrativeKind.CHARACTER -> characters
        NarrativeKind.ITEM -> items
        NarrativeKind.LOCATION -> locations
    }

    fun type(type: NarrativeCardType): String = when (type) {
        NarrativeCardType.DIALOGUE -> dialogue
        NarrativeCardType.ACTION -> action
        NarrativeCardType.EVENT -> event
    }

    companion object {
        val English = NarrativeStrings()
        val Russian = NarrativeStrings(
            back = "Назад",
            toStart = "К старту",
            addCard = "Добавить карточку",
            hintIdle = "Чтобы связать карточки, нажмите плюс справа на одной, затем кружок слева на другой. Минус убирает свою связь.\n" +
                "Карточку можно перетащить, правая кнопка открывает её меню. Схему двигайте за пустое место, масштаб меняет колесо.",
            hintPlacing = "Щёлкните место для новой карточки. Esc отменяет.",
            hintLinking = "Теперь нажмите кружок слева на карточке, куда ведёт связь. Esc отменяет.",
            edit = "Отредактировать",
            delete = "Удалить",
            save = "Сохранить",
            cancel = "Отменить",
            close = "Закрыть",
            retry = "Повторить",
            loading = "Загрузка",
            loadFailed = "Не удалось открыть нарратив",
            saveFailed = "Не удалось сохранить",
            firstTab = "Сюжет",
            newTab = "Новая вкладка",
            renameTab = "Название вкладки",
            startTitle = "Старт",
            untitled = "Без названия",
            deleteCard = { "Удалить карточку «$it» вместе с её связями?" },
            deleteTab = { name, cards -> "Удалить вкладку «$name» со всеми карточками ($cards)?" },
            deleteEntry = { name, cards -> "Удалить «$name»? Карточек, где запись исчезнет: $cards." },
            title = "Название",
            dialogue = "Диалог",
            action = "Действие",
            event = "Событие",
            mainStart = "Основной старт",
            separateStart = "Обособленная точка старта",
            startCondition = "Условие, которое запускает цепочку",
            description = "Описание",
            speakerName = "Имя персонажа",
            speakerId = "Id персонажа",
            speech = "Реплика (необязательно)",
            pickSpeaker = "Выбрать из списка",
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
            chooseIcon = "Выбрать иконку",
            badIcon = "Этот файл не открывается как картинка"
        )
    }
}
