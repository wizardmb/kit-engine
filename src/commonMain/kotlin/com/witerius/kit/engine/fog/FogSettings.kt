package com.witerius.kit.engine.fog

import kotlinx.serialization.Serializable

/**
 * @param sight how far everyone who lifts the fog sees, in tiles
 * @param allies allied units lift the fog too, see [FogRevealer]
 * @param buildings allied buildings lift the fog too
 */
@Serializable
data class FogSettings(val isEnabled: Boolean = true, val sight: Int = 20, val allies: Boolean = true, val buildings: Boolean = true) {
    internal fun problem(): String? =
        if (sight in SIGHTS) null else "has a sight that is not from ${SIGHTS.first} to ${SIGHTS.last} tiles"

    companion object {
        val SIGHTS = 3..100
    }
}
