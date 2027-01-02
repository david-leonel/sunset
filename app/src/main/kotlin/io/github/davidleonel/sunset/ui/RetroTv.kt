package io.github.davidleonel.sunset.ui

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.davidleonel.sunset.data.DebugLog
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

/** Width to height of the whole TV: antennas, body (4:3 screen plus the knob panel) and feet. */
private const val TV_RATIO = 1.42f

/**
 * A 70s pixel-art TV playing [video]: a marigold set with antennas, knobs and a speaker grille. The
 * clip loops without sound. The screen switches on like an old tube: a bright line that opens up
 * into the picture once the first frame is there. The set pops up a little as it appears.
 */
@Composable
fun RetroTv(video: File, modifier: Modifier = Modifier) {
    var rendering by remember(video) { mutableStateOf(false) }
    val power by animateFloatAsState(
        targetValue = if (rendering) 1f else 0f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "tvPower",
    )
    val pop = remember(video) { Animatable(0.88f) }
    LaunchedEffect(video) { pop.animateTo(1f, tween(durationMillis = 220, easing = FastOutSlowInEasing)) }

    Column(
        modifier
            .aspectRatio(TV_RATIO)
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
            },
    ) {
        Antennas(Modifier.fillMaxWidth().weight(0.13f))
        Row(
            Modifier
                .fillMaxWidth()
                .weight(0.8f)
                .focusBrackets({ true })
                .pixelPanel(
                    fill = RetroTheme.Marigold,
                    outline = BODY_EDGE,
                    unit = 3.dp,
                    steps = 2,
                    light = Color(0xFFF8C463),
                    dark = Color(0xFFE0931C),
                )
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The screen: a dark tube in a paper bezel.
            Box(
                Modifier
                    .fillMaxHeight()
                    .aspectRatio(4f / 3f)
                    .pixelPanel(fill = RetroTheme.Ink, outline = RetroTheme.Paper, shadow = null, unit = 4.dp, steps = 2)
                    .clip(PixelShape(3.dp, 2)),
            ) {
                VideoSurface(video, onRendering = { rendering = true }, modifier = Modifier.fillMaxSize())
                ScreenGlass(power, Modifier.fillMaxSize())
            }
            KnobPanel(Modifier.fillMaxHeight().weight(1f).padding(start = 10.dp))
        }
        Feet(Modifier.fillMaxWidth().weight(0.07f))
    }
}

private val BODY_EDGE = Color(0xFFD98B14)

/** Two rabbit-ear antennas in pixel steps, from the middle of the set's top. */
@Composable
private fun Antennas(modifier: Modifier) {
    Canvas(modifier) {
        val u = 3.dp.toPx().roundToInt().toFloat()
        val base = Offset(size.width * 0.42f, size.height)
        val steps = (size.height / u).toInt()
        for (side in listOf(-1, 1)) {
            for (i in 0 until steps) {
                // Two pixels across for every pixel up: a leaning antenna drawn in steps.
                val x = base.x + side * i * 2 * u - if (side < 0) u else 0f
                val y = base.y - (i + 1) * u
                drawRect(RetroTheme.Deep, Offset(x, y), Size(2 * u, u))
            }
        }
        // The knob the antennas come out of.
        drawRect(RetroTheme.Deep, Offset(base.x - 3 * u, size.height - 2 * u), Size(6 * u, 2 * u))
    }
}

/** Two knobs and a speaker grille, at the right of the screen. */
@Composable
private fun KnobPanel(modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        repeat(2) { index ->
            Box(
                Modifier
                    .padding(top = if (index == 0) 4.dp else 10.dp)
                    .size(30.dp)
                    .pixelPanel(fill = RetroTheme.Paper, outline = BODY_EDGE, unit = 3.dp, steps = 2),
            ) {
                // The knob's marker, turned differently on each.
                Canvas(Modifier.fillMaxSize()) {
                    val u = 3.dp.toPx().roundToInt().toFloat()
                    val c = Offset(size.width / 2f, size.height / 2f)
                    if (index == 0) drawRect(RetroTheme.Deep, Offset(c.x - u / 2, c.y - 3 * u), Size(u, 3 * u))
                    else drawRect(RetroTheme.Deep, Offset(c.x, c.y - u / 2), Size(3 * u, u))
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Canvas(Modifier.fillMaxWidth(0.7f).height(44.dp)) {
            val u = 3.dp.toPx().roundToInt().toFloat()
            var y = 0f
            while (y + u <= size.height) {
                drawRect(BODY_EDGE, Offset(0f, y), Size(size.width, u))
                y += 2 * u
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

/** Two short feet under the set. */
@Composable
private fun Feet(modifier: Modifier) {
    Canvas(modifier) {
        val u = 3.dp.toPx().roundToInt().toFloat()
        val w = size.width * 0.08f
        for (x in listOf(size.width * 0.12f, size.width * 0.8f)) {
            drawRect(RetroTheme.Deep, Offset(x, 0f), Size(w, size.height - u))
            drawRect(RetroTheme.Shadow, Offset(x + u, size.height - u), Size(w, u))
        }
    }
}

/**
 * What lies over the picture: the tube switching on ([power] 0 to 1: dark, a bright line, then the
 * picture opening from the middle), scanlines and a soft reflection in the top corner.
 */
@Composable
private fun ScreenGlass(power: Float, modifier: Modifier) {
    val scanlines = remember { patternBrush(2, "#", ".") }
    Canvas(modifier) {
        if (power < 1f) {
            val open = size.height * power
            val top = (size.height - open) / 2f
            drawRect(RetroTheme.Ink, size = Size(size.width, top))
            drawRect(RetroTheme.Ink, Offset(0f, top + open), Size(size.width, size.height - top - open))
            // The line the picture opens from, brightest just as the tube comes on.
            val line = 3.dp.toPx()
            val glow = (1f - power * 1.6f).coerceIn(0f, 1f)
            if (glow > 0f) {
                val width = size.width * min(1f, 0.2f + power * 3f)
                drawRect(
                    RetroTheme.Paper.copy(alpha = glow),
                    Offset((size.width - width) / 2f, size.height / 2f - line / 2f),
                    Size(width, line),
                )
            }
        }
        drawRect(scanlines, alpha = 0.18f, colorFilter = ColorFilter.tint(Color.Black, BlendMode.SrcIn))
        // A pixel reflection: two short white bars in the top left.
        val u = 3.dp.toPx().roundToInt().toFloat()
        drawRect(Color.White.copy(alpha = 0.22f), Offset(4 * u, 3 * u), Size(6 * u, u))
        drawRect(Color.White.copy(alpha = 0.22f), Offset(3 * u, 4 * u), Size(u, 3 * u))
    }
}

/** Owns the player, so the view's callbacks and Compose's clean-up never touch a released one. */
private class LoopingPlayer(private val file: File, private val onRendering: () -> Unit) {
    private var player: MediaPlayer? = MediaPlayer()
    private var prepared = false
    private var wantsToPlay = true

    fun attach(surface: SurfaceTexture, view: TextureView) {
        val mp = player ?: return
        try {
            mp.setSurface(Surface(surface))
            mp.setDataSource(file.path)
            mp.isLooping = true
            mp.setVolume(0f, 0f)
            mp.setOnVideoSizeChangedListener { _, width, height -> fit(view, width, height) }
            mp.setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) onRendering()
                false
            }
            mp.setOnErrorListener { _, what, extra ->
                DebugLog.add("Video ${file.name} can't be played ($what, $extra)")
                true
            }
            mp.setOnPreparedListener {
                prepared = true
                if (wantsToPlay) it.start()
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            DebugLog.add("Video ${file.name} can't be played: ${e.message}")
        }
    }

    fun refit(view: TextureView) {
        val mp = player ?: return
        if (prepared) fit(view, mp.videoWidth, mp.videoHeight)
    }

    fun pause() {
        wantsToPlay = false
        if (prepared) runCatching { player?.pause() }
    }

    fun resume() {
        wantsToPlay = true
        if (prepared) runCatching { player?.start() }
    }

    fun release() {
        player?.release()
        player = null
    }

    /** Shows the whole picture inside the screen with bars where the shapes differ, like a real set. */
    private fun fit(view: TextureView, videoWidth: Int, videoHeight: Int) {
        val w = view.width.toFloat()
        val h = view.height.toFloat()
        if (w <= 0f || h <= 0f || videoWidth <= 0 || videoHeight <= 0) return
        val viewRatio = w / h
        val videoRatio = videoWidth.toFloat() / videoHeight
        val matrix = Matrix()
        if (videoRatio > viewRatio) matrix.setScale(1f, viewRatio / videoRatio, w / 2f, h / 2f)
        else matrix.setScale(videoRatio / viewRatio, 1f, w / 2f, h / 2f)
        view.setTransform(matrix)
    }
}

/** [video] on its own, looping without sound and letterboxed: for the Modern theme, which has no TV. */
@Composable
fun GameVideo(video: File, modifier: Modifier = Modifier) {
    key(video) { VideoSurface(video, onRendering = {}, modifier = modifier) }
}

/** The video on a TextureView, so it is drawn (and clipped, and covered) like any other view. */
@Composable
private fun VideoSurface(file: File, onRendering: () -> Unit, modifier: Modifier) {
    val player = remember(file) { LoopingPlayer(file, onRendering) }
    DisposableEffect(player) { onDispose { player.release() } }
    // Nothing plays while the launcher is in the background (or a game is running).
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { player.pause() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { player.resume() }
    AndroidView(
        factory = { context ->
            TextureView(context).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) =
                        player.attach(surface, this@apply)

                    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) =
                        player.refit(this@apply)

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        player.release()
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                }
            }
        },
        modifier = modifier,
    )
}
