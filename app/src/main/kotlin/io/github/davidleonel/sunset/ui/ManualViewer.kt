package io.github.davidleonel.sunset.ui

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Where the manual is: the page showing, whether it is zoomed to the screen's width, and how far a
 * zoomed page is scrolled. The screen holds it and hands it the D-pad ([onKey]).
 */
@Stable
class ManualState {
    var page by mutableIntStateOf(0)
        private set
    var pageCount by mutableIntStateOf(0)
        internal set
    var zoomed by mutableStateOf(false)
        private set
    val scroll = ScrollState(0)

    /**
     * Left / right (or L1 / R1) turn the page, A zooms in to the page's width and out again, up /
     * down scroll a zoomed page (or turn it when it isn't zoomed).
     */
    fun onKey(key: Key, confirm: Boolean, scope: CoroutineScope): Boolean {
        when {
            key == Key.DirectionLeft || key == Key.ButtonL1 -> turn(-1)
            key == Key.DirectionRight || key == Key.ButtonR1 -> turn(1)
            key == Key.DirectionUp -> if (zoomed) scope.launch { scroll.animateScrollBy(-320f) } else turn(-1)
            key == Key.DirectionDown -> if (zoomed) scope.launch { scroll.animateScrollBy(320f) } else turn(1)
            confirm -> toggleZoom()
            else -> Feedback.silent()
        }
        return true
    }

    fun toggleZoom() {
        zoomed = !zoomed
        Feedback.play(if (zoomed) Cue.OPEN else Cue.CLOSE)
    }

    fun turn(delta: Int) {
        val target = (page + delta).coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        if (target == page) {
            Feedback.play(Cue.BUMP)
            return
        }
        Feedback.play(Cue.PAGE)
        page = target
    }
}

/**
 * A game's manual, a page at a time over the whole screen, rendered from the PDF by Android's own
 * PdfRenderer at the size it is shown (so text stays sharp). Taps on the left or right third turn
 * the page, a tap in the middle zooms.
 */
@Composable
fun ManualViewer(file: File, title: String, state: ManualState, swapAB: Boolean, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val retro = LocalRetro.current
    // PdfRenderer allows one page open at a time and isn't thread-safe: every use goes through the lock.
    val lock = remember { Mutex() }
    var renderer by remember(file) { mutableStateOf<PdfRenderer?>(null) }
    var failed by remember(file) { mutableStateOf(false) }
    DisposableEffect(file) {
        onDispose {
            val r = renderer
            renderer = null
            if (r != null) CoroutineScope(Dispatchers.IO).launch { lock.withLock { runCatching { r.close() } } }
        }
    }
    LaunchedEffect(file) {
        val opened = withContext(Dispatchers.IO) {
            runCatching { PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)) }.getOrNull()
        }
        if (opened == null) failed = true else {
            state.pageCount = opened.pageCount
            renderer = opened
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .background(if (retro) RetroTheme.Deep else Color.Black.copy(alpha = 0.92f))
            .pointerInput(Unit) { detectTapGestures { } }
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            // The title and where we are.
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "$title · Manual",
                    style = if (retro) RetroTheme.label(11) else MaterialTheme.typography.titleMedium,
                    color = if (retro) RetroTheme.Butter else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (state.pageCount > 0) {
                    Text(
                        "Page ${state.page + 1} / ${state.pageCount}",
                        style = if (retro) RetroTheme.label(10) else MaterialTheme.typography.titleSmall,
                        color = if (retro) RetroTheme.Butter else Color.White,
                        maxLines = 1,
                    )
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                val density = LocalDensity.current
                val viewW = with(density) { maxWidth.toPx() }.roundToInt()
                val viewH = with(density) { maxHeight.toPx() }.roundToInt()
                var shown by remember(file) { mutableStateOf<ImageBitmap?>(null) }
                val r = renderer
                LaunchedEffect(r, state.page, state.zoomed, viewW, viewH) {
                    if (r == null) return@LaunchedEffect
                    shown = withContext(Dispatchers.IO) { lock.withLock { renderPage(r, state.page, viewW, viewH, state.zoomed) } }?.asImageBitmap()
                    state.scroll.scrollTo(0)
                }
                val page = shown
                when {
                    failed -> Text("This manual can't be opened.", color = Color.White, modifier = Modifier.align(Alignment.Center))
                    page == null -> if (retro) RetroHourglass(Modifier.align(Alignment.Center)) else CircularProgressIndicator(Modifier.align(Alignment.Center))
                    else -> Box(
                        Modifier
                            .fillMaxSize()
                            .then(if (state.zoomed) Modifier.verticalScroll(state.scroll) else Modifier)
                            .pointerInput(state.pageCount) {
                                detectTapGestures { at ->
                                    when {
                                        at.x < size.width / 3f -> state.turn(-1)
                                        at.x > size.width * 2f / 3f -> state.turn(1)
                                        else -> state.toggleZoom()
                                    }
                                }
                            },
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Image(page, contentDescription = "Page ${state.page + 1}")
                    }
                }
            }
            // The buttons, on a strip of paper so they read on the dark backdrop; Close can be tapped.
            Row(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(vertical = 8.dp)
                    .clip(if (retro) RetroCardShape else RoundedCornerShape(50))
                    .background(if (retro) RetroTheme.Paper else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Hint(listOf("Left", "Right"), "Page")
                Hint(listOf(if (swapAB) "B" else "A"), if (state.zoomed) "Whole page" else "Zoom")
                if (state.zoomed) Hint(listOf("Up", "Down"), "Scroll")
                Box(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClose).padding(4.dp)) {
                    Hint(listOf(if (swapAB) "A" else "B"), "Close")
                }
            }
        }
    }
}

/**
 * Page [index] drawn to fit a [viewW] x [viewH] view, or as wide as the view when [zoomed] (up to
 * three screens tall), on white. PDF sizes are in points, a 72nd of an inch.
 */
private fun renderPage(renderer: PdfRenderer, index: Int, viewW: Int, viewH: Int, zoomed: Boolean): Bitmap? = runCatching {
    renderer.openPage(index.coerceIn(0, renderer.pageCount - 1)).use { page ->
        val fit = min(viewW.toFloat() / page.width, viewH.toFloat() / page.height)
        val scale = if (zoomed) min(viewW.toFloat() / page.width, viewH * 3f / page.height) else fit
        val bitmap = Bitmap.createBitmap((page.width * scale).roundToInt().coerceAtLeast(1), (page.height * scale).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        bitmap
    }
}.getOrNull()
