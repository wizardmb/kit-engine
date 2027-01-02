package com.witerius.kit.engine.narrative

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.witerius.kit.engine.world.DifficultyLevel
import com.witerius.kit.engine.world.DifficultySettings

internal class DifficultyStrings private constructor(
    val title: String = "Difficulty",
    val isEnabled: String = "The player chooses the difficulty",
    val hint: String = "The player sees these levels in the settings of the game, in the same order. Until they choose, the default one is used.",
    val off: String = "Turned off: there is no choice of difficulty in the settings of the game. The levels stay in the file and come back.",
    val isDefault: String = "Default",
    val fewest: String = "Two levels is the minimum, so these cannot be deleted. To do without difficulty, turn it off.",
    val add: String = "Add a level",
    val newLevel: String = "New level",
    val newLevelHint: String = "It goes to the end of the list, arrows move it up."
) {
    companion object {
        private val english = DifficultyStrings()
        private val russian = DifficultyStrings(
            title = "Сложность",
            isEnabled = "Игрок выбирает сложность",
            hint = "Эти уровни игрок видит в настройках игры, в том же порядке. Пока он не выбрал, действует уровень по умолчанию.",
            off = "Отключено: выбора сложности в настройках игры нет. Уровни остаются в файле и вернутся при включении.",
            isDefault = "По умолчанию",
            fewest = "Меньше двух уровней быть не может, поэтому удалить эти нельзя. Чтобы обойтись без сложности, отключите её.",
            add = "Добавить уровень",
            newLevel = "Новый уровень",
            newLevelHint = "Он встанет в конец списка, стрелки поднимают его выше."
        )

        /** @param code of the language, as in [NarrativeStrings.code] */
        fun of(code: String): DifficultyStrings = if (code == "ru") russian else english
    }
}

/** Levels of difficulty: their names, order and the default one. */
@Composable
internal fun DifficultyFields(
    standard: DifficultySettings, difficulty: DifficultySettings, language: NarrativeLanguage, codes: List<String>, strings: NarrativeStrings,
    onChange: (DifficultySettings) -> Unit
) = Column(
    Modifier.fillMaxWidth().background(EditorColors.board, RoundedCornerShape(8.dp)).padding(12.dp), Arrangement.spacedBy(8.dp)
) {
    val own = DifficultyStrings.of(strings.code)
    var isAdding by remember { mutableStateOf(false) }
    Label(own.title, size = 16, bold = true)
    Checkbox(own.isEnabled, difficulty.isEnabled) { onChange(difficulty.copy(isEnabled = it)) }
    Label(if (difficulty.isEnabled) own.hint else own.off, color = EditorColors.muted, size = 12)
    if (!difficulty.isEnabled) return@Column

    for ([index, level] in difficulty.levels.withIndex()) key(level.id) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // A field of another language must not take over the cursor and the undo history.
            key(language.code) {
                InputField(
                    "${strings.parameterName} (${language.name}), id: ${level.id}", level.names[language.code].orEmpty(),
                    { onChange(difficulty.with(level.copy(names = level.names.with(language, it)))) }, Modifier.weight(1f), placeholder = level.name(codes)
                )
            }
            Box(Modifier.padding(bottom = 4.dp)) {
                // One level is always the default, so a click on it changes nothing.
                Checkbox(own.isDefault, level.id == difficulty.default, small = true) { onChange(difficulty.copy(default = level.id)) }
            }
            Box(Modifier.padding(bottom = 4.dp).size(28.dp)) { if (index > 0) GlyphButton(Glyph.UP, { onChange(difficulty.raised(level.id)) }) }
            if (difficulty.canDelete) GlyphButton(Glyph.MINUS, { onChange(difficulty.without(level.id)) }, Modifier.padding(bottom = 4.dp))
        }
    }
    if (!difficulty.canDelete) Label(own.fewest, color = EditorColors.muted, size = 12)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(if (isAdding) strings.cancel else own.add, { isAdding = !isAdding })
        TextButton(strings.standardSettings, { onChange(standard) }, enabled = difficulty != standard)
    }
    if (isAdding) NewEntry(own.newLevel, own.newLevelHint, difficulty.levels.map { it.id }, language, strings) { id, names ->
        onChange(difficulty.copy(levels = difficulty.levels + DifficultyLevel(id, names)))
        isAdding = false
    }
}
