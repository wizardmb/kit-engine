package com.witerius.kit.engine.branding

import com.witerius.kit.engine.rendering.asKitDrawScope
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.witerius.kit.engine.animation.CharacterAnimation
import com.witerius.kit.engine.mascot.KitArt
import com.witerius.kit.engine.math.DirectionWay
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/** Call once at the application root. See LICENSE for conditions on skipping the splash. */
@Composable
fun KitStartup(showSplash: Boolean = true, content: @Composable () -> Unit) {
    var finished by remember { mutableStateOf(false) }
    if (finished || !showSplash) {
        content()
        return
    }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        delay(2500.milliseconds)
        finished = true
    }
    KitSplashScreen()
}

@Composable
fun KitSplashScreen() {
    Column(
        Modifier.fillMaxSize().background(Color(0xFF100F25)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Canvas(Modifier.size(168.dp)) {
            KitArt.draw(this.asKitDrawScope(), center, size.minDimension, DirectionWay.DOWN, 0, CharacterAnimation.IDLE, 0f)
        }
        Spacer(Modifier.height(18.dp))
        BasicText(
            "Powered by KiT Engine",
            style = TextStyle(color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        )
    }
}
