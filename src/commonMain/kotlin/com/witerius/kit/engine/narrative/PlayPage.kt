package com.witerius.kit.engine.narrative

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.witerius.kit.engine.controls.ControlModes
import com.witerius.kit.engine.controls.PlaySettings
import com.witerius.kit.engine.fog.FogSettings

private val selectedColor = EditorColors.of(NarrativeCardType.DIALOGUE)

/** Modes of control and the fog of war. */
@Composable
internal fun PlayPage(standard: PlaySettings, play: PlaySettings, strings: NarrativeStrings, onChange: (PlaySettings) -> Unit) {
    Label(strings.worldHint, color = EditorColors.muted, size = 13)
    TextButton(strings.standardSettings, { onChange(standard) }, enabled = play != standard)

    FieldGroup(strings.controlModes) {
        SegmentSwitch(ControlModes.entries, play.modes, {
            when (it) {
                ControlModes.BOTH -> strings.modesBoth
                ControlModes.CHARACTER -> strings.modesCharacter
                ControlModes.STRATEGY -> strings.modesStrategy
            }
        }, { selectedColor }, { onChange(play.copy(modes = it)) }, Modifier.fillMaxWidth())
        Label(
            when (play.modes) {
                ControlModes.BOTH -> strings.modesBothHint
                ControlModes.CHARACTER -> strings.modesCharacterHint
                ControlModes.STRATEGY -> strings.modesStrategyHint
            }, color = EditorColors.muted, size = 13
        )
    }

    val fog = play.fog
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Checkbox(strings.fogOfWar, fog.isEnabled) { onChange(play.copy(fog = fog.copy(isEnabled = it))) }
    }
    Label(strings.fogHint, color = EditorColors.muted, size = 13)
    if (fog.isEnabled) {
        Checkbox(strings.alliesLiftFog, fog.allies) { onChange(play.copy(fog = fog.copy(allies = it))) }
        Checkbox(strings.buildingsLiftFog, fog.buildings) { onChange(play.copy(fog = fog.copy(buildings = it))) }
    }
    NumberSlider(strings.sight, fog.sight, FogSettings.SIGHTS, fog.isEnabled) { onChange(play.copy(fog = fog.copy(sight = it))) }
}
