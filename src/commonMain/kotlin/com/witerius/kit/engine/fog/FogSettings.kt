package com.witerius.kit.engine.fog

import kotlinx.serialization.Serializable

/**
 * @param sight how far the player sees, in tiles
 */
@Serializable
data class FogSettings(val isEnabled: Boolean = true, val sight: Int = 12) {
    internal fun problem(): String? =
        if (sight in SIGHTS) null else "has a sight that is not from ${SIGHTS.first} to ${SIGHTS.last} tiles"

    companion object {
        val SIGHTS = 6..40
    }
}
