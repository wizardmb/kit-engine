package com.witerius.kit.sample

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.witerius.kit.engine.controls.blocksField
import com.witerius.kit.engine.hud.HudColors
import com.witerius.kit.engine.hud.HudNotice
import com.witerius.kit.engine.hud.NoticeSettings
import com.witerius.kit.engine.hud.HudSkin
import com.witerius.kit.engine.hud.HudStrings
import com.witerius.kit.engine.hud.HudTheme
import com.witerius.kit.engine.hud.InventoryItem
import com.witerius.kit.engine.hud.JournalEntry
import com.witerius.kit.engine.hud.JournalPage
import com.witerius.kit.engine.hud.MinimapState
import com.witerius.kit.engine.hud.MinimapView
import com.witerius.kit.engine.hud.TaskListSettings
import java.util.Locale

/** The code of the language of the system. */
internal val demoLanguage: String = Locale.getDefault(Locale.Category.DISPLAY).toLanguageTag()

/** What can be chosen in the editor of the demo. The ids are saved to `hud.json`, so they must not change. */
internal val demoSkins: List<HudSkin> = run {
    val isRussian = demoLanguage.substringBefore('-') == "ru"
    listOf(
        HudSkin(HudSkin.PLAIN, if (isRussian) "KiT, простой" else "KiT, plain", HudTheme()),
        HudSkin("cat", if (isRussian) "Кошачьи ушки" else "Cat ears", CatTheme)
    )
}

/** An example of a theme: the same parts in warm colors, with round corners and ears on every frame. */
private object CatTheme : HudTheme() {
    private val frame = RoundedCornerShape(22.dp)
    private val small = RoundedCornerShape(12.dp)

    override val colors = HudColors(
        background = Color(0xF53A2530), line = Color(0xFFB9784F), title = Color(0xFFFFE3C2), text = Color(0xFFF8E9DC), muted = Color(0xFFD0AFA2),
        cell = Color(0xFF553746), accent = Color(0xFFF0A35E), onAccent = Color(0xFF3A2530), player = Color(0xFFFFE3C2)
    )
    override val windowPadding = 22.dp

    @Composable
    override fun Window(title: String, strings: HudStrings, onClose: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) =
        Column(modifier.catFrame().padding(windowPadding), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BasicText(title, Modifier.weight(1f), titleStyle.copy(colors.title))
                CloseButton(strings, onClose)
            }
            content()
        }

    @Composable
    override fun Minimap(map: MinimapState) = Box(Modifier.catFrame().padding(7.dp)) {
        MinimapView(map, colors, Modifier.size(map.settings.size.dp).clip(RoundedCornerShape(16.dp)))
    }

    @Composable
    override fun Cell(item: InventoryItem?, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) =
        super.Cell(item, isSelected, modifier.clip(small).drawWithContent {
            drawContent()
            // The plain border is square, and its corners are cut off.
            val width = (if (isSelected) 2.dp else 1.dp).toPx()
            val color = if (isSelected) colors.accent else colors.line.copy(alpha = .6f)
            drawRoundRect(color, Offset(width, width) / 2f, Size(size.width - width, size.height - width), CornerRadius(12.dp.toPx() - width / 2), Stroke(width))
        }, onClick)

    @Composable
    override fun Tab(name: String, isOpen: Boolean, onClick: () -> Unit) = BasicText(
        name,
        Modifier.clip(small).background(if (isOpen) colors.accent else colors.cell)
            // The keyboard stays with the field.
            .focusProperties { canFocus = false }.clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
        textStyle.copy(if (isOpen) colors.onAccent else colors.text), maxLines = 1
    )

    @Composable
    override fun Entry(entry: JournalEntry, page: JournalPage) = Box(Modifier.clip(small)) { super.Entry(entry, page) }

    @Composable
    override fun TaskList(tasks: List<JournalEntry>, settings: TaskListSettings, strings: HudStrings) =
        Column(Modifier.width(settings.width.dp).blocksField().catFrame().padding(16.dp), Arrangement.spacedBy(6.dp)) {
            BasicText(strings.tasks, style = textStyle.copy(colors.title, fontWeight = FontWeight.SemiBold))
            for (task in tasks.take(settings.count)) BasicText("• ${task.title}", style = textStyle.copy(colors.text))
            if (tasks.size > settings.count) BasicText("+${tasks.size - settings.count}", style = textStyle.copy(colors.muted))
        }

    @Composable
    override fun Notice(notice: HudNotice, settings: NoticeSettings) =
        Column(Modifier.width(settings.width.dp).catFrame().padding(horizontal = 18.dp, vertical = 12.dp), Arrangement.spacedBy(4.dp)) { NoticeContent(notice) }

    /** The ears stick out above the frame and take no place, so the part stays where the author has put it. */
    private fun Modifier.catFrame() = drawBehind {
        val ear = 30.dp.toPx()
        val height = 14.dp.toPx()
        for (left in listOf(20.dp.toPx(), size.width - 20.dp.toPx() - ear)) {
            fun triangle(inset: Float) = Path().apply {
                moveTo(left + inset, 2.dp.toPx())
                lineTo(left + ear / 2, -height + inset)
                lineTo(left + ear - inset, 2.dp.toPx())
                close()
            }
            drawPath(triangle(0f), colors.line)
            drawPath(triangle(5.dp.toPx()), colors.cell)
        }
    }.background(colors.background, frame).border(2.dp, colors.line, frame)
}
