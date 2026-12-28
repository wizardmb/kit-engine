package kz.witerius.thewillbearer.engine.rendering.characters

import androidx.compose.ui.graphics.ImageBitmap
import kz.witerius.thewillbearer.engine.math.DirectionWay

data class CharacterSprites(
    val idle: Map<DirectionWay, List<ImageBitmap>>,
    val walk: Map<DirectionWay, List<ImageBitmap>>
)