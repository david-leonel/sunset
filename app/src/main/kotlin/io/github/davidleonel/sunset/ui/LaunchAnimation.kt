package io.github.davidleonel.sunset.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import io.github.davidleonel.sunset.data.Game
import java.io.File
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Connects the carousel with the launch animation: where the selected game's case is on screen (so
 * it can lift off from there), and which game is lifting (so its own case hides meanwhile).
 */
class LaunchStage {
    /** The case in focus, in the root's coordinates. Written while laying out, so not a State. */
    private var originBounds: Rect? = null
    private var originGameId: Long? = null

    /** The game whose case is flying for a launch, or null. Read while drawing, so a State. */
    var flying by mutableStateOf<Long?>(null)

    /** Called by the carousel for the case in the middle. */
    fun report(gameId: Long, coordinates: LayoutCoordinates) {
        originGameId = gameId
        originBounds = coordinates.boundsInRoot()
    }

    fun originOf(gameId: Long): Rect? = originBounds.takeIf { originGameId == gameId }
}

val LocalLaunchStage = staticCompositionLocalOf { LaunchStage() }

/** The 4x4 Bayer matrix, as thresholds from 0 to 1, for the dithered edge of the dissolve. */
private val BAYER_4 = floatArrayOf(0f, 8f, 2f, 10f, 12f, 4f, 14f, 6f, 3f, 11f, 1f, 9f, 15f, 7f, 13f, 5f).map { (it + 0.5f) / 16f }

/**
 * The Retro theme's launch: the game's case lifts off the carousel and flies to the middle with a
 * spin, a pixel dissolve in deep teal spreads out from it until the screen is covered, and the case
 * then waits there, swaying, while the title types out over a loading bar. When [active] ends (the
 * game took over, or it couldn't start) it all dissolves away again.
 */
@Composable
fun RetroLaunchOverlay(
    active: Boolean,
    game: Game?,
    modifier: Modifier = Modifier,
    /** ScreenScraper's picture of the game's disc or cartridge, if it was downloaded already. */
    discPhoto: (Long) -> File? = { null },
) {
    val stage = LocalLaunchStage.current
    val lift = remember { Animatable(0f) }
    val cover = remember { Animatable(0f) }
    val tilt = remember { Animatable(0f) }
    // The disc or cartridge coming out of the case once it has landed: 0 inside, 1 out.
    val slide = remember { Animatable(0f) }
    var shown by remember { mutableStateOf<Game?>(null) }
    var origin by remember { mutableStateOf<Rect?>(null) }
    var settled by remember { mutableStateOf(false) }

    LaunchedEffect(active) {
        if (active && game != null) {
            origin = stage.originOf(game.id)
            shown = game
            settled = false
            stage.flying = game.id
            lift.snapTo(0f)
            cover.snapTo(0f)
            tilt.snapTo(18f)
            slide.snapTo(0f)
            coroutineScope {
                // A springy flight with a little overshoot, like a cartridge popping out.
                launch { lift.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 260f)) }
                launch {
                    tilt.animateTo(
                        0f,
                        keyframes {
                            durationMillis = 760
                            -34f at 260 using FastOutSlowInEasing
                            16f at 520 using FastOutSlowInEasing
                            -6f at 660
                        },
                    )
                }
                launch {
                    delay(180)
                    cover.animateTo(1f, tween(durationMillis = 560, easing = LinearEasing))
                }
            }
            settled = true
            // Then the disc slides out of the case (a cartridge rises out of it), like taking it out to play.
            delay(120)
            slide.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 90f))
        } else if (shown != null) {
            // Everything in reverse: the disc goes back in, the case flies back into its place as the
            // screen clears.
            settled = false
            coroutineScope {
                launch { slide.animateTo(0f, tween(durationMillis = 260, easing = FastOutSlowInEasing)) }
                launch { cover.animateTo(0f, tween(durationMillis = 380, easing = LinearEasing)) }
                launch { lift.animateTo(0f, tween(durationMillis = 420, easing = FastOutSlowInEasing)) }
                launch { tilt.animateTo(0f, tween(durationMillis = 300)) }
            }
            shown = null
            stage.flying = null
        }
    }

    val playing = shown ?: return
    val sway = rememberCaseSway()
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            // Swallows touches while the game starts.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        val density = LocalDensity.current
        val screenW = with(density) { maxWidth.toPx() }
        val screenH = with(density) { maxHeight.toPx() }
        // Where the case comes to rest: a little above the middle, about half the screen tall.
        val restH = screenH * 0.5f
        val restW = restH * 2f / 3f
        val rest = Rect(Offset((screenW - restW) / 2f, screenH * 0.4f - restH / 2f), Size(restW, restH))
        val from = origin ?: Rect(rest.center - Offset(rest.width * 0.4f, rest.height * 0.4f), Size(rest.width * 0.8f, rest.height * 0.8f))

        PixelDissolve(progress = { cover.value }, center = rest.center, modifier = Modifier.fillMaxSize())

        // A disc slides out of the case's side, so the case moves left to keep the two in the middle.
        val shape = remember(playing.id) { mediaShape(playing.platformId) }
        val caseShift: () -> Float = { if (shape?.disc == true) slide.value * rest.width * 0.24f else 0f }

        // The disc or cartridge, drawn before the case so it comes out from behind it.
        if (shape != null) {
            val photo = remember(playing.id) { discPhoto(playing.id) }
            val pieceH = rest.height * shape.scale
            val pieceW = pieceH * shape.aspect
            // Discs turn, a step at a time like the rest of the theme's motion.
            val tick = LocalRetroTick.current
            GameMediaPiece(
                game = playing,
                shape = shape,
                photo = photo,
                spin = { (retroMillis(tick.value) % 2400L) / 2400f * 360f },
                modifier = Modifier
                    .size(with(density) { pieceW.toDp() }, with(density) { pieceH.toDp() })
                    .graphicsLayer {
                        val s = slide.value
                        alpha = if (s > 0.01f) 1f else 0f
                        val startX = rest.center.x - pieceW / 2f
                        val startY = rest.center.y - pieceH / 2f
                        if (shape.disc) {
                            // Out of the right side, a little over half of it showing.
                            val endX = rest.right - caseShift() - pieceW * 0.42f
                            translationX = lerp(startX, endX, s)
                            translationY = startY
                        } else {
                            // Up out of the top, half of a cartridge (more of a small card) showing.
                            val showing = if (shape == MediaShape.CARD) 0.62f else 0.5f
                            translationX = startX
                            translationY = lerp(startY, rest.top - pieceH * showing, s)
                        }
                    },
            )
        }

        // The flying case. Its size is fixed (the rest size) and scaled, so nothing is laid out again per frame.
        GameBox3D(
            game = playing,
            angle = { tilt.value + if (settled) sway.value * 0.5f else 0f },
            modifier = Modifier
                .size(with(density) { restW.toDp() }, with(density) { restH.toDp() })
                .graphicsLayer {
                    val t = lift.value
                    val cx = lerp(from.center.x, rest.center.x, t)
                    val cy = lerp(from.center.y, rest.center.y, t)
                    val scale = lerp(from.height / rest.height, 1f, t)
                    translationX = cx - rest.width / 2f - caseShift()
                    translationY = cy - rest.height / 2f
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            GameCard(game = playing, onClick = {}, onLongClick = {}, dim = { 0f }, inCase = true, modifier = Modifier.fillMaxSize())
        }

        // Once the screen is covered: the title typed out, over a filling bar.
        if (settled && active) {
            Column(
                Modifier
                    .offset { IntOffset(0, (rest.bottom + 28.dp.toPx()).roundToInt()) }
                    .align(Alignment.TopCenter)
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RetroTypewriter(
                    playing.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = RetroTheme.Butter,
                )
                Spacer(Modifier.height(18.dp))
                RetroSegments()
            }
        }
    }
}

/**
 * Deep teal squares covering the screen as [progress] goes from 0 to 1: first near [center], then
 * outwards, with a dithered (Bayer) edge, like the screen transitions of 8-bit games. The order of
 * the squares is worked out once per size; each frame only draws the ones already covered.
 */
@Composable
private fun PixelDissolve(progress: () -> Float, center: Offset, modifier: Modifier) {
    Spacer(
        modifier.drawWithCache {
            val cell = 12.dp.toPx().roundToInt().coerceAtLeast(4).toFloat()
            val cols = ceil(size.width / cell).toInt()
            val rows = ceil(size.height / cell).toInt()
            val reach = maxOf(
                hypot(center.x, center.y),
                hypot(size.width - center.x, center.y),
                hypot(center.x, size.height - center.y),
                hypot(size.width - center.x, size.height - center.y),
            )
            // When each square turns: mostly by its distance from the case, partly by the dither pattern.
            val order = FloatArray(cols * rows)
            for (y in 0 until rows) for (x in 0 until cols) {
                val d = hypot((x + 0.5f) * cell - center.x, (y + 0.5f) * cell - center.y) / reach
                order[y * cols + x] = d * 0.72f + BAYER_4[(y and 3) * 4 + (x and 3)] * 0.28f
            }
            onDrawBehind {
                val p = progress()
                if (p <= 0f) return@onDrawBehind
                for (i in order.indices) {
                    if (order[i] < p) {
                        drawRect(RetroTheme.Deep, Offset((i % cols) * cell, (i / cols) * cell), Size(cell, cell))
                    }
                }
            }
        },
    )
}
