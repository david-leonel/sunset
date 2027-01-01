package io.github.davidleonel.sunset.ui

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.davidleonel.sunset.data.DetailsResult
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameKind
import io.github.davidleonel.sunset.data.Platforms
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Everything Sunset knows about one game, over the games view: its case (or its video), title,
 * platform, description and facts from ScreenScraper, and where it is in the library (file, size,
 * emulator, collections, when it was added and last played). Opened by holding a game (the touch
 * screen or the confirm button).
 *
 * The D-pad is handled by the caller: A plays, X edits, Y favorites, up / down scroll [scroll], B closes.
 */
@Composable
fun GameInfoOverlay(
    game: Game,
    /** The emulator (or app) that will start it, already worked out by the caller. */
    playsWith: String,
    collectionNames: List<String>,
    /** Descriptions and videos from ScreenScraper, or null where they are off. */
    details: DetailsActions?,
    scroll: ScrollState,
    swapAB: Boolean,
    onClose: () -> Unit,
    onPlay: () -> Unit,
    onEdit: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val retro = LocalRetro.current
    val context = LocalContext.current

    // ScreenScraper's details and video: saved ones come straight away, others are looked up now.
    var result by remember(game.id) { mutableStateOf<DetailsResult?>(null) }
    var video by remember(game.id) { mutableStateOf<File?>(null) }
    LaunchedEffect(game.id, details) {
        val actions = details ?: return@LaunchedEffect
        val found = actions.details(game).also { result = it }.details?.takeIf { it.found } ?: return@LaunchedEffect
        video = actions.video(game, found)
    }
    // The file's size is read from storage, so off the main thread.
    var fileSize by remember(game.id) { mutableStateOf<Long?>(null) }
    LaunchedEffect(game.path) {
        fileSize = game.path?.let { path -> withContext(Dispatchers.IO) { File(path).takeIf { it.isFile }?.length() } }
    }
    // Pops open like the TV.
    val pop = remember { Animatable(0.92f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, tween(durationMillis = 200, easing = FastOutSlowInEasing)) }

    val found = result?.details?.takeIf { it.found }
    val platform = Platforms.byId(game.platformId)
    val facts = buildList {
        found?.year?.let { add("Released" to it) }
        found?.genre?.let { add("Genre" to it) }
        found?.players?.let { add("Players" to it) }
        found?.developer?.let { add("Developer" to it) }
        found?.publisher?.let { add("Publisher" to it) }
    }
    val library = buildList {
        add("Plays with" to playsWith)
        add("Last played" to if (game.lastPlayed <= 0L) "Never" else
            DateUtils.getRelativeTimeSpanString(game.lastPlayed, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString())
        add("Added" to DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(game.addedAt)))
        when (game.kind) {
            GameKind.ROM -> {
                game.path?.let { add("File" to File(it).name) }
                fileSize?.let { add("Size" to Formatter.formatShortFileSize(context, it)) }
                game.path?.let { path -> File(path).parent?.let { add("Folder" to it) } }
            }
            GameKind.APP -> game.packageName?.let { add("App" to it) }
            GameKind.SHORTCUT -> game.packageName?.let { add("Shortcut of" to it) }
        }
        if (collectionNames.isNotEmpty()) add("Collections" to collectionNames.joinToString())
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (retro) 0.35f else 0.5f))
            // A tap next to the window closes it (and doesn't reach the games underneath).
            .pointerInput(Unit) { detectTapGestures { onClose() } }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        val window = Modifier
            .widthIn(max = 920.dp)
            .fillMaxWidth()
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
            }
            // Taps inside the window stay there.
            .pointerInput(Unit) { detectTapGestures { } }
        val body: @Composable () -> Unit = {
            Row(Modifier.fillMaxSize().padding(16.dp)) {
                // The game itself: its video in the TV, or its case.
                BoxWithConstraints(Modifier.weight(0.42f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    val shown = video
                    when {
                        shown != null && retro -> RetroTv(shown, Modifier.fillMaxWidth())
                        shown != null -> GameVideo(
                            shown,
                            Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(16.dp)).background(Color.Black),
                        )
                        else -> {
                            val coverHeight = minOf(maxHeight, maxWidth * 1.3f)
                            val sway = if (retro) rememberCaseSway() else null
                            val card: @Composable () -> Unit = {
                                GameCard(
                                    game = game,
                                    onClick = {},
                                    onLongClick = {},
                                    dim = { 0f },
                                    inCase = retro,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            val size = Modifier.height(coverHeight).aspectRatio(2f / 3f)
                            if (retro) GameBox3D(game, angle = { sway?.value ?: 0f }, modifier = size) { card() }
                            else Box(size) { card() }
                        }
                    }
                }
                Spacer(Modifier.width(24.dp))
                Column(Modifier.weight(0.58f).fillMaxHeight()) {
                    Text(
                        game.title,
                        style = if (retro) RetroTheme.label(16) else MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        Modifier.padding(top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val systemName = platform?.name ?: if (game.kind == GameKind.ROM) "Unknown system" else "Android"
                        if (retro) {
                            RetroTag(Modifier.height(30.dp)) {
                                Text(systemName.uppercase(), style = RetroTheme.label(8), color = RetroTheme.Ink, maxLines = 1)
                            }
                        } else {
                            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                                Text(
                                    systemName,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                        if (game.favorite) {
                            if (retro) PixelIcon(PixelIcons.Heart, RetroTheme.Tomato, Modifier.size(width = 21.dp, height = 18.dp))
                            else Icon(Icons.Default.Favorite, contentDescription = "Favorite", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    if (facts.isNotEmpty()) InfoGrid(facts, Modifier.padding(top = 12.dp))
                    // The description takes the room that is left and scrolls (up / down on the D-pad).
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .verticalScroll(scroll),
                    ) {
                        val description = found?.description
                        val note = when {
                            description != null -> null
                            details == null -> "Sign in to ScreenScraper in Settings for the description and a video."
                            result == null -> "Looking this game up..."
                            result?.error != null -> result?.error
                            found != null -> "No description on ScreenScraper yet."
                            else -> "ScreenScraper doesn't know this game."
                        }
                        Text(
                            description ?: note.orEmpty(),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (description != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    InfoGrid(library, Modifier.padding(top = 12.dp))
                    // The buttons, which are also what to tap on the touch screen.
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ActionHint(if (swapAB) "B" else "A", "Play", onPlay)
                        ActionHint("X", "Edit", onEdit)
                        ActionHint("Y", if (game.favorite) "Unfavorite" else "Favorite", onToggleFavorite)
                        ActionHint(if (swapAB) "A" else "B", "Close", onClose)
                    }
                }
            }
        }

        if (retro) {
            RetroWindow(title = "Game info", onClose = onClose, modifier = window) { body() }
        } else {
            Surface(modifier = window, shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Box {
                    body()
                    IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd)) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
            }
        }
    }
}

/** A button hint that can also be tapped. */
@Composable
private fun ActionHint(key: String, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
    ) {
        Hint(listOf(key), label)
    }
}

/** Label and value pairs, three to a row. */
@Composable
private fun InfoGrid(items: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { (label, value) ->
                    Column(Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        Text(
                            value,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
