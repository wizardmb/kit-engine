package com.witerius.kit.engine.controls

import com.witerius.kit.engine.fog.FogSettings
import kotlinx.serialization.Serializable

/** Which modes of control the game has. */
@Serializable
enum class ControlModes(internal val first: ControlMode) {
    /** The player switches between them with a key, and the game begins with the character. */
    BOTH(ControlMode.CHARACTER),
    /** The movement keys always move the character, and the camera follows it. */
    CHARACTER(ControlMode.CHARACTER),
    /** The movement keys always move the camera. The character walks to clicks. */
    STRATEGY(ControlMode.STRATEGY);

    operator fun contains(mode: ControlMode): Boolean = this == BOTH || mode == first

    /** The player can look at other places without going there. */
    val isCameraFree: Boolean get() = ControlMode.STRATEGY in this
}

/** Rules of playing on the field, `play.json` of the narrative folder. The author sets them up in the editor. */
@Serializable
data class PlaySettings(val modes: ControlModes = ControlModes.BOTH, val fog: FogSettings = FogSettings()) {
    /** What is wrong with the settings, or null. */
    fun problem(): String? = fog.problem()?.let { "the fog of war $it" }
}
