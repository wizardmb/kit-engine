package com.witerius.kit.engine.hud

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

/** What the player sees for a few seconds, for example that a character trusts the player more now. */
class HudNotice(val title: String, val text: String = "", val changes: List<HudChange> = emptyList())

/** The value [name] has grown by [amount], or has become less if it is below zero. */
class HudChange(val name: String, val amount: Int) {
    /** With a sign, such as +10. */
    val amountText: String get() = (if (amount < 0) "−" else "+") + abs(amount.toLong())
}

/** Notices on the screen and those that wait for their turn. */
class NoticesState(val settings: NoticeSettings) {
    private var all by mutableStateOf(emptyList<HudNotice>())

    /** The oldest first. */
    val visible: List<HudNotice> get() = all.take(MAX_VISIBLE)

    /** It goes away by itself. Does nothing if the author has turned notices off. */
    fun show(notice: HudNotice) {
        if (settings.isVisible) all = all + notice
    }

    internal fun remove(notice: HudNotice) {
        all = all.filter { it !== notice }
    }

    private companion object {
        const val MAX_VISIBLE = 4
    }
}

/** Notices in their place. Clicks go through them to the field. */
@Composable
fun BoxScope.HudNotices(notices: NoticesState, theme: HudTheme) {
    val visible = notices.visible
    if (visible.isEmpty()) return
    val settings = notices.settings
    Column(Modifier.align(settings.place.anchor.alignment).hudPadding(settings.place), Arrangement.spacedBy(8.dp)) {
        for (notice in visible) key(notice) {
            theme.Notice(notice, settings)
            LaunchedEffect(Unit) {
                delay(settings.seconds.seconds)
                notices.remove(notice)
            }
        }
    }
}
