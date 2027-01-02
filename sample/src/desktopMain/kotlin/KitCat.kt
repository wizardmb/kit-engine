package com.witerius.kit.sample

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.animation.CharacterAnimation.WALK
import com.witerius.kit.engine.mascot.KitArt
import com.witerius.kit.engine.movement.Mobility
import com.witerius.kit.engine.rendering.characters.AtlasArt
import com.witerius.kit.engine.rendering.characters.BaseCharacterSkin
import com.witerius.kit.engine.rendering.characters.CharacterArt
import com.witerius.kit.engine.rendering.characters.toAtlasArt

/**
 * One of the bodies KiT can have in the demo. It knows nothing about skeletons: any [CharacterArt] will do.
 *
 * @param name shown on the button
 * @param scale size in tiles
 * @param groundOffset how far below the middle of the picture it stands, as a share of [scale]
 * @param mobility decides which biomes and things of the meadow let it through
 * @param progressAt phase from 0 to 1 after the given number of seconds of an animation
 */
internal class KitCat(
    val name: String,
    val art: CharacterArt,
    val scale: Float,
    val groundOffset: Float,
    val mobility: Mobility = Mobility.WALKER,
    val progressAt: (CharacterAnimation, seconds: Float) -> Float
) : BaseCharacterSkin {
    /** Sprite sheets and everything that went through [toAtlasArt] count the phase themselves. */
    constructor(name: String, art: AtlasArt, scale: Float, groundOffset: Float, mobility: Mobility = Mobility.WALKER) :
        this(name, art, scale, groundOffset, mobility, art::progressAt)

    /** The cat the button selects after this one. */
    val next: KitCat get() = KIT_CATS[(KIT_CATS.indexOf(this) + 1) % KIT_CATS.size]
}

/** Tiles per second. */
internal const val CAT_SPEED = 4f

/** Of the body on the ground, in tiles. The same for all cats. */
internal const val CAT_RADIUS = .4f

/** Decides how fast it pushes things aside. */
internal const val CAT_MASS = 1.5f

/** The button goes through these cats in a circle. To add another one, add it here. */
internal val KIT_CATS = listOf(
    KitCat("Classic", KitArt, 1.65f, groundOffset = .36f) { animation, seconds ->
        if (animation == WALK) seconds * KitArt.cyclesPerSecond(CAT_SPEED, 1.65f) % 1f else 0f
    },
    KitCat(
        "Humanoid",
        HumanoidKitArt().toAtlasArt(
            frameCount = HumanoidKitArt.FRAMES, idleFramesPerSecond = 9f, walkFramesPerSecond = HumanoidKitArt.WALK_FPS, keepSharp = true
        ),
        HumanoidKitArt.SCALE,
        groundOffset = .4f
    ),
    segmented("Ball", BallKitArt(), 1.7f),
    segmented("Snake", SnakeKitArt(), 2.4f, groundOffset = .145f),
    segmented("Six legs", SixLeggedKitArt(), 2.2f),
    segmented("Flying", FlyingKitArt(), 2.2f, mobility = Mobility.FLYER),
    segmented("Jumping", JumpingKitArt(), 2.2f, mobility = Mobility.JUMPER)
)

/** KiT's friend from the example of the story. He is not one of the bodies of KiT. */
internal val KOLOBOK = segmented("Kolobok", BallKitArt(Color(0xFFF5A93B), listOf(Color(0xFFD9772B), Color(0xFFD9772B))), 1.5f)

private fun segmented(
    name: String, art: SegmentedKitArt, scale: Float, groundOffset: Float = .28f, mobility: Mobility = Mobility.WALKER
) = KitCat(name, art.toAtlas(CAT_SPEED, scale, frameCount = 16, keepSharp = true), scale, groundOffset, mobility)

/** Shows the current cat, a click selects the next one. */
@Composable
internal fun CatButton(cat: KitCat, onSelect: (KitCat) -> Unit, modifier: Modifier = Modifier) {
    DemoButton("KiT: ${cat.name}   ${KIT_CATS.indexOf(cat) + 1}/${KIT_CATS.size}   >", { onSelect(cat.next) }, modifier)
}

@Composable
internal fun DemoButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    BasicText(
        text,
        modifier
            // The field must keep the focus, otherwise the keys stop working after a click.
            .focusProperties { canFocus = false }
            .clickable(role = Role.Button) { onClick() }
            .background(Color(0xE6862BDF))
            .padding(horizontal = 18.dp, vertical = 12.dp),
        style = TextStyle(color = Color.White, fontSize = 16.sp)
    )
}
