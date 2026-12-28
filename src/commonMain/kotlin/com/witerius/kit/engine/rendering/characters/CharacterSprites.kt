package com.witerius.kit.engine.rendering.characters

import androidx.compose.ui.graphics.ImageBitmap
import com.witerius.kit.engine.math.DirectionWay

data class CharacterSprites(
    val idle: Map<DirectionWay, List<ImageBitmap>>,
    val walk: Map<DirectionWay, List<ImageBitmap>>
)