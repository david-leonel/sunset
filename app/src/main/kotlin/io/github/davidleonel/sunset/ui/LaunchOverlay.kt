package io.github.davidleonel.sunset.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.hypot

/**
 * Shown while a game starts: black spreads out from the middle of the screen until everything is
 * covered, then "Launching Game..." drifts in. When [active] ends it fades away again.
 */
@Composable
fun LaunchOverlay(active: Boolean, modifier: Modifier = Modifier) {
    val reveal by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(durationMillis = if (active) 380 else 240, easing = FastOutSlowInEasing),
        label = "launchReveal",
    )
    val textAlpha by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (active) 280 else 120,
            delayMillis = if (active) 150 else 0,
        ),
        label = "launchText",
    )
    if (reveal <= 0f && !active) return
    val retro = LocalRetro.current

    Box(
        modifier
            .fillMaxSize()
            // Swallows touches while the game starts.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = hypot(size.width, size.height) / 2f * reveal
            drawCircle(color = if (retro) RetroTheme.Deep else Color.Black, radius = radius, center = center)
        }
        // Retro: "Launching game" typed out over a bar that fills in segments, like an old loading screen.
        if (retro) {
            Column(
                Modifier.align(Alignment.Center).graphicsLayer { alpha = textAlpha },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (active) {
                    RetroTypewriter("Launching game", style = MaterialTheme.typography.titleLarge, color = RetroTheme.Butter)
                    RetroSegments(Modifier.padding(top = 20.dp))
                }
            }
            return@Box
        }
        Text(
            "Launching Game...",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.Center)
                .graphicsLayer {
                    alpha = textAlpha
                    translationY = (1f - textAlpha) * 14.dp.toPx()
                },
        )
    }
}

/**
 * Black while the launcher starts from scratch (for example after Android ended it to free memory
 * for a game): it fades away once the covers are loaded, so the start looks like the return
 * animation instead of artwork popping in.
 */
@Composable
fun BootCurtain(visible: Boolean, modifier: Modifier = Modifier) {
    // The first value is the target, so a visible curtain is black from the very first frame.
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
        label = "bootCurtain",
    )
    if (alpha <= 0f && !visible) return
    val retro = LocalRetro.current
    Box(
        modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha }
            .background(if (retro) RetroTheme.Butter else Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        // Retro: an hourglass and a typed-out line instead of a black screen.
        if (retro) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RetroHourglass(size = 72.dp)
                RetroTypewriter(
                    "Loading library",
                    style = MaterialTheme.typography.titleLarge,
                    color = RetroTheme.Deep,
                    modifier = Modifier.padding(top = 20.dp),
                )
            }
        }
    }
}
