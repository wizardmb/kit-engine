package com.witerius.kit.sample

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.witerius.kit.engine.controls.blocksField
import com.witerius.kit.engine.hud.HudState
import com.witerius.kit.engine.hud.HudTheme
import com.witerius.kit.engine.hud.JournalEntry
import com.witerius.kit.engine.hud.inventoryItem
import com.witerius.kit.engine.hud.inventorySections
import com.witerius.kit.engine.narrative.NarrativeCard
import com.witerius.kit.engine.narrative.NarrativeCardType
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

/** The dialogue at the bottom of the screen. It also fills the inventory and the journal of [hud] with what has happened in the [story]. */
@Composable
internal fun BoxScope.StoryHud(story: Story, hud: HudState, theme: HudTheme, silent: String?, onSilenceEnd: () -> Unit) {
    LaunchedEffect(story) { story.loadPictures(storyArts) }
    val tasks = story.runner.tasks.map { task -> story.card(task.data).let { JournalEntry(task.id, it.taskText, it.description) } }
    LaunchedEffect(story, tasks.map { it.id }) { hud.journal.tasks = tasks }
    val items = story.runner.items.map { [id, amount] ->
        val entry = story.item(id)
        val picture = story.picture(entry?.picture.orEmpty())
        story.items.inventoryItem(id, entry?.name?.ifBlank { null } ?: id, amount, entry?.description.orEmpty(), picture, story.codes)
    }
    LaunchedEffect(story, items.map { Triple(it.id, it.amount, it.picture) }) {
        hud.inventory.sections = story.items.inventorySections(story.codes)
        hud.inventory.items = items
    }
    val steps = story.steps
    LaunchedEffect(story, steps.size) {
        val cards = steps.mapIndexedNotNull { i, step -> story.card(step.cardId)?.let { Triple(i, it, step.outcome) } }.asReversed()
        hud.journal.done = cards.filter { it.second.type == NarrativeCardType.ACTION }.map { [i, card, _] -> JournalEntry("$i", card.taskText) }
        hud.journal.events = cards.mapNotNull { [i, card, outcome] ->
            val answer = card.outcomes.find { it.id == outcome }?.text.orEmpty()
            val texts = listOf(card.description, card.dialogue?.text.orEmpty(), if (answer.isBlank()) "" else "— $answer").filter { it.isNotBlank() }
            JournalEntry("$i", card.dialogue?.speakerName?.ifBlank { null } ?: card.taskText, texts.joinToString("\n")).takeIf { texts.isNotEmpty() }
        }
    }
    LaunchedEffect(story, story.notices.size) {
        story.notices.toList().forEach(hud.notices::show)
        story.notices.clear()
    }
    if (silent != null) {
        LaunchedEffect(silent) {
            delay(2.seconds)
            onSilenceEnd()
        }
        BasicText(
            silent, Modifier.align(Alignment.BottomCenter).padding(24.dp).background(theme.colors.background).padding(horizontal = 16.dp, vertical = 10.dp),
            theme.textStyle.copy(theme.colors.text)
        )
    }
    Dialogue(story, theme, Modifier.align(Alignment.BottomCenter).padding(24.dp))
}

/** The open card: a narration, a line and answers. */
@Composable
private fun Dialogue(story: Story, theme: HudTheme, modifier: Modifier) {
    val card = story.card(story.runner.current?.data ?: return)
    val colors = theme.colors
    val speaker = card.dialogue?.speakerId?.let(story::character)
    Row(
        modifier.widthIn(max = 760.dp).fillMaxWidth().blocksField().background(colors.background).border(1.dp, colors.line).padding(20.dp),
        Arrangement.spacedBy(20.dp)
    ) {
        speaker?.let { story.picture(it.picture) }?.let { Image(it, null, Modifier.size(120.dp).background(colors.cell).padding(8.dp)) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(10.dp)) {
            val name = card.dialogue?.speakerName?.ifBlank { null } ?: speaker?.name.orEmpty()
            if (name.isNotBlank()) BasicText(name, style = theme.titleStyle.copy(colors.title, fontWeight = FontWeight.SemiBold))
            if (card.description.isNotBlank()) BasicText(card.description, style = theme.textStyle.copy(colors.muted, fontStyle = FontStyle.Italic))
            card.dialogue?.text?.takeIf { it.isNotBlank() }?.let { BasicText(it, style = theme.textStyle.copy(colors.text)) }
            if (card.outcomes.isEmpty()) Answer(if (demoLanguage.startsWith("ru")) "Далее" else "Continue", theme) { story.runner.choose() }
            card.outcomes.forEachIndexed { i, outcome -> Answer("${i + 1}. ${outcome.text}", theme) { story.runner.choose(outcome.id) } }
        }
    }
}

@Composable
private fun Answer(text: String, theme: HudTheme, onClick: () -> Unit) = BasicText(
    text,
    // The keyboard stays with the field.
    Modifier.fillMaxWidth().background(theme.colors.cell).focusProperties { canFocus = false }.clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
    theme.textStyle.copy(theme.colors.text)
)

private val NarrativeCard.taskText get() = task.ifBlank { title }
