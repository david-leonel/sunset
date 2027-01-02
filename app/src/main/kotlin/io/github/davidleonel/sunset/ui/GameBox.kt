package io.github.davidleonel.sunset.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.davidleonel.sunset.data.Game
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt

/** How thick a case is, as a fraction of its width (a DVD-style game case is about an eighth). */
private const val DEPTH = 0.18f

/**
 * Android turns a layer with a positive rotationY so that its left edge comes towards the viewer.
 * The side faces are folded back by 90 degrees in the matching direction.
 */
private const val FOLD = 90f

/**
 * A game as a 3D case: the [front] (the cover, usually a [GameCard]) with a spine on its left and
 * the case's edge on its right. [angle] turns it around its vertical axis, in degrees: positive
 * brings the left edge forward and the spine into view, negative the right edge.
 *
 * Compose layers are flat, so the case is three flat layers: the front, and a side face folded back
 * from one of its edges. Every layer turns around the same edge of the front, so they share one
 * perspective and their edges meet exactly. Only the side facing the viewer is drawn.
 */
@Composable
fun GameBox3D(
    game: Game,
    angle: () -> Float,
    modifier: Modifier = Modifier,
    /**
     * The back of the case, for angles past 90 degrees (the case turned around). Seen from behind, a
     * case is the same box turned by 180 degrees less, with the back where the front was and the
     * spine and the open edge changing sides, so it is drawn that way.
     */
    back: (@Composable () -> Unit)? = null,
    front: @Composable () -> Unit,
) {
    val currentAngle by rememberUpdatedState(angle)
    // Only crossing 90 degrees recomposes (to swap the faces); turning itself is read in the layers.
    val turned by remember(back != null) {
        derivedStateOf { back != null && abs(normalizedAngle(currentAngle())) > 90f }
    }
    // The angle the faces are drawn at: seen from the front, or from behind.
    val facing: () -> Float = {
        val a = normalizedAngle(angle())
        when {
            back == null || abs(a) <= 90f -> a
            a > 0f -> a - 180f
            else -> a + 180f
        }
    }
    // A flat shadow on the floor under the case, in pixel steps. It doesn't turn with the case.
    val floor = Modifier.drawBehind {
        val u = 3.dp.toPx().roundToInt().toFloat()
        val top = size.height + u
        drawRect(RetroTheme.Shadow, Offset(size.width * 0.04f + u, top), Size(size.width * 0.92f - 2 * u, 3 * u))
        drawRect(RetroTheme.Shadow, Offset(size.width * 0.04f, top + u), Size(size.width * 0.92f, u))
    }
    BoxWithConstraints(modifier.then(floor)) {
        val width = maxWidth
        val depth = width * DEPTH
        // Far enough that a case turned halfway still looks like a box, not a wedge.
        val camera = 18f

        // The face on the left: the spine, folded back from the front's left edge (seen from behind,
        // the open edge is on the left instead).
        Box(
            Modifier
                .offset(x = -depth)
                .width(depth)
                .fillMaxHeight()
                .graphicsLayer {
                    val a = facing()
                    alpha = if (a > 0.5f) 1f else 0f
                    rotationY = a - FOLD
                    transformOrigin = TransformOrigin(1f, 0.5f)
                    translationX = recentre(a, width.toPx())
                    cameraDistance = camera * density
                },
        ) { if (turned) CaseEdge() else Spine(game) }

        // The face on the right: the case's open edge, folded back from the front's right edge.
        Box(
            Modifier
                .offset(x = width)
                .width(depth)
                .fillMaxHeight()
                .graphicsLayer {
                    val a = facing()
                    alpha = if (a < -0.5f) 1f else 0f
                    rotationY = a + FOLD
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    translationX = recentre(a, width.toPx())
                    cameraDistance = camera * density
                },
        ) { if (turned) Spine(game) else CaseEdge() }

        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val a = facing()
                    rotationY = a
                    // The edge the side face hangs from, so both share one perspective.
                    transformOrigin = TransformOrigin(if (a >= 0f) 0f else 1f, 0.5f)
                    translationX = recentre(a, width.toPx())
                    cameraDistance = camera * density
                },
        ) { if (turned && back != null) back() else front() }
    }
}

/**
 * The spine: the left strip of the cover art, as if it wrapped around the case, darkened and with
 * the title running down it. Without artwork, a plain paper spine.
 */
@Composable
private fun Spine(game: Game) {
    val uri = game.artworkUri
    var art by remember(uri) { mutableStateOf(uri?.let { CoverCache.peek(it)?.asImageBitmap() }) }
    LaunchedEffect(uri) {
        if (art == null && uri != null) art = CoverCache.load(uri)?.asImageBitmap()
    }
    val image = art
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                if (image != null) drawSpineArt(image) else drawRect(RetroTheme.Sand)
                // Turned away from the light: a little darker than the front.
                drawRect(RetroTheme.Ink.copy(alpha = if (image != null) 0.45f else 0.12f))
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            game.title,
            style = RetroTheme.typography.labelLarge,
            color = if (image != null) RetroTheme.Paper else RetroTheme.Deep,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.vertical().rotate(90f).padding(horizontal = 12.dp),
        )
    }
}

/** The left strip of [image], as tall as the spine, stretched to fill it. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSpineArt(image: ImageBitmap) {
    val stripWidth = (image.height * size.width / size.height).roundToInt().coerceIn(1, image.width)
    drawImage(
        image,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(stripWidth, image.height),
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        filterQuality = FilterQuality.Low,
    )
}

/** The case's open edge: paper-coloured plastic with the seam down the middle. */
@Composable
private fun CaseEdge() {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(lerp(RetroTheme.Paper, RetroTheme.Khaki, 0.55f))
        val seam = 2.dp.toPx().roundToInt().toFloat()
        drawRect(RetroTheme.Khaki, Offset((size.width - seam) / 2f, 0f), Size(seam, size.height))
        drawRect(Color.Black.copy(alpha = 0.08f))
    }
}

/** Lays the content out sideways: measured with width and height swapped, for text rotated 90 degrees. */
private fun Modifier.vertical(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(
        constraints.copy(minWidth = 0, maxWidth = constraints.maxHeight, minHeight = 0, maxHeight = constraints.maxWidth),
    )
    layout(placeable.height, placeable.width) {
        placeable.place(-(placeable.width - placeable.height) / 2, -(placeable.height - placeable.width) / 2)
    }
}

/**
 * The turn of a case at [offset] pages from the middle of the carousel (negative: to the left).
 * The cases on either side face the middle a little, so the row looks like a curved shelf.
 */
fun caseAngle(offset: Float): Float = -34f * offset.coerceIn(-1.3f, 1.3f)

/**
 * The turn of the case in focus: held at an angle so its spine shows, like a box on display, and
 * swaying slowly between 10 and 26 degrees (3.5 seconds per swing). Read it while drawing (in a
 * layer), so it never recomposes anything.
 */
@Composable
fun rememberCaseSway(): State<Float> {
    // With animations off the case is held still, halfway through its swing.
    if (!LocalAnimations.current) return remember { mutableFloatStateOf(18f) }
    // Stepped by the theme's clock, like the background: 15 small steps a second instead of a
    // redraw on every display frame. Eased at both ends, as a swing slows before it turns.
    val tick = LocalRetroTick.current
    return remember(tick) {
        derivedStateOf {
            val t = (retroMillis(tick.value) % SWAY_PERIOD_MS).toFloat() / SWAY_PERIOD_MS
            18f - 8f * cos(2f * PI.toFloat() * t)
        }
    }
}

/** One swing there and back, in milliseconds. */
private const val SWAY_PERIOD_MS = 7000L

/** [a] in degrees, brought into -180..180. */
private fun normalizedAngle(a: Float): Float {
    val r = ((a + 180f) % 360f + 360f) % 360f - 180f
    return if (r == -180f) 180f else r
}

/**
 * Turning around an edge would swing the case sideways, so it is moved back by as much as its middle
 * moved: it seems to turn around its own centre. [a] in degrees, [w] the front's width in pixels.
 */
private fun recentre(a: Float, w: Float): Float {
    val swing = w / 2f * (1f - cos(a * PI.toFloat() / 180f))
    return if (a >= 0f) swing else -swing
}
