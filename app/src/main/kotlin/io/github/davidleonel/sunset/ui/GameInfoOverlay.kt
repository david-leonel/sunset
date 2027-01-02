package io.github.davidleonel.sunset.ui

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.davidleonel.sunset.data.DetailsResult
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameKind
import io.github.davidleonel.sunset.data.GameMedia
import io.github.davidleonel.sunset.data.Platforms
import io.github.davidleonel.sunset.data.RaResult
import io.github.davidleonel.sunset.data.formatPlayTime
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Everything Sunset knows about one game, over the games view: its case (or its video, on request),
 * title, platform, description and facts from ES-DE or ScreenScraper, and where it is in the library
 * (file, size, emulator, collections, when it was added and last played). Opened by holding a game
 * (the touch screen or the confirm button).
 *
 * The D-pad is handled by the caller: A plays, X edits, Y favorites, up / down scroll [scroll],
 * left / right turn the case, R1 shows the video, L1 changes tabs, B closes.
 */
@Composable
fun GameInfoOverlay(
    game: Game,
    /** The emulator (or app) that will start it, already worked out by the caller. */
    playsWith: String,
    collectionNames: List<String>,
    /** Descriptions and videos from ScreenScraper, or null where they are off. */
    details: DetailsActions?,
    /** RetroAchievements, or null where there is no Achievements tab (not signed in, or no such console). */
    achievements: AchievementsActions?,
    /** The tab showing: 0 About, 1 Achievements (L1, or a tap on its name). */
    tab: Int,
    onTab: (Int) -> Unit,
    /** Manuals and the box's pictures. */
    case: CaseActions,
    /** The case is turned around to show its back (left / right, or a tap on it). */
    turned: Boolean,
    onTurn: () -> Unit,
    /**
     * The video plays in place of the case (R1, the Video button, or a swipe to the right; R1, a tap
     * on it or a swipe to the left brings the case back). Only once there is a video, see [onHasVideo].
     */
    videoShown: Boolean,
    onShowVideo: (Boolean) -> Unit,
    /** Tells whether the game has a video to play, once that is known. */
    onHasVideo: (Boolean) -> Unit,
    /** Opens the manual (Select, or a tap on its button); [manualLoading] while it downloads. */
    onManual: () -> Unit,
    manualLoading: Boolean,
    scroll: ScrollState,
    swapAB: Boolean,
    onClose: () -> Unit,
    onPlay: () -> Unit,
    onEdit: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val retro = LocalRetro.current
    val context = LocalContext.current

    // The details and the video (ES-DE's or ScreenScraper's): saved ones come straight away, others
    // are looked up now. The video is fetched now too, but only plays when asked for.
    var result by remember(game.id) { mutableStateOf<DetailsResult?>(null) }
    var video by remember(game.id) { mutableStateOf<File?>(null) }
    LaunchedEffect(game.id, details) {
        val actions = details ?: return@LaunchedEffect
        val found = actions.details(game).also { result = it }.details?.takeIf { it.found }
        video = actions.video(game, found)
    }
    LaunchedEffect(video) { onHasVideo(video != null) }
    // The back of the box (ES-DE's, or ScreenScraper's once the details are in), and its disc for the launch.
    var backPhoto by remember(game.id) { mutableStateOf<File?>(null) }
    LaunchedEffect(game.id, result) {
        val current = result ?: return@LaunchedEffect
        val found = current.details?.takeIf { it.found }
        val actions = details ?: return@LaunchedEffect
        backPhoto = actions.media(game, found, GameMedia.BACK)
        // Only downloaded here; the launch animation finds it later.
        val _ = actions.media(game, found, GameMedia.DISC)
    }
    // Whether there is a manual: the user's own, or ScreenScraper's (known once the details are in).
    var hasManual by remember(game.id) { mutableStateOf(false) }
    LaunchedEffect(game.id, result) { hasManual = case.hasManual(game) }
    val turn by animateFloatAsState(if (turned) 180f else 0f, tween(durationMillis = 650, easing = FastOutSlowInEasing), label = "turn")
    // The user's achievements in it: the last read at once, read again if that is old.
    var achievementsResult by remember(game.id) { mutableStateOf<RaResult?>(null) }
    LaunchedEffect(game.id, achievements) {
        achievementsResult = achievements?.load?.invoke(game, false)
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
        add(
            "Play time" to if (game.playCount == 0) "Not timed yet" else
                formatPlayTime(game.playTimeMs) + ", " + if (game.playCount == 1) "1 session" else "${game.playCount} sessions",
        )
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
                // The game itself: its case, which left / right turn around, or its video in the TV.
                Column(Modifier.weight(0.42f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val swipe = with(LocalDensity.current) { SWIPE_DISTANCE.toPx() }
                    val hasVideo = video != null
                    BoxWithConstraints(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            // A swipe to the right puts the video in the case's place, to the left takes it away.
                            .pointerInput(hasVideo) {
                                var dragged = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { dragged = 0f },
                                    onDragEnd = {
                                        when {
                                            dragged > swipe && hasVideo -> onShowVideo(true)
                                            dragged < -swipe -> onShowVideo(false)
                                        }
                                    },
                                ) { _, amount -> dragged += amount }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        val shown = video.takeIf { videoShown }
                        val backToCase = Modifier.clickable { onShowVideo(false) }
                        when {
                            shown != null && retro -> RetroTv(shown, Modifier.fillMaxWidth().then(backToCase))
                            shown != null -> GameVideo(
                                shown,
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(4f / 3f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.Black)
                                    .then(backToCase),
                            )
                            else -> {
                                val coverHeight = minOf(maxHeight, maxWidth * 1.3f)
                                val sway = if (retro) rememberCaseSway() else null
                                val card: @Composable () -> Unit = {
                                    GameCard(
                                        game = game,
                                        onClick = onTurn,
                                        onLongClick = {},
                                        dim = { 0f },
                                        inCase = retro,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                val back: @Composable () -> Unit = {
                                    BackCover(
                                        game,
                                        found,
                                        backPhoto,
                                        Modifier.clip(if (retro) RectangleShape else MaterialTheme.shapes.extraLarge).clickable(onClick = onTurn),
                                    )
                                }
                                val size = Modifier.height(coverHeight).aspectRatio(2f / 3f)
                                if (retro) {
                                    GameBox3D(game, angle = { (sway?.value ?: 0f) + turn }, modifier = size, back = back) { card() }
                                } else {
                                    // Modern: a flat card, flipped over.
                                    Box(
                                        size.graphicsLayer {
                                            rotationY = if (turn <= 90f) turn else turn - 180f
                                            cameraDistance = 16f * density
                                        },
                                    ) { if (turn <= 90f) card() else back() }
                                }
                            }
                        }
                    }
                    // Below the case: turn it, and swap it for the video (once there is one).
                    Row(
                        Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onTurn).padding(4.dp)) {
                            Hint(listOf("Left", "Right"), if (turned && !videoShown) "Front of the box" else "Back of the box")
                        }
                        if (hasVideo) {
                            Box(Modifier.clip(RoundedCornerShape(8.dp)).clickable { onShowVideo(!videoShown) }.padding(4.dp)) {
                                Hint(listOf("R1"), if (videoShown) "Box" else "Video")
                            }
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
                    if (achievements != null) {
                        val count = achievementsResult?.progress?.let { "${it.earned}/${it.achievements.size}" }
                        InfoTabs(
                            names = listOf("About", if (count != null) "Achievements $count" else "Achievements"),
                            selected = tab,
                            onSelect = onTab,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                    if (tab == 1 && achievements != null) {
                        AchievementsTab(
                            achievementsResult,
                            Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp).verticalScroll(scroll),
                        )
                    } else {
                        // The facts, the description and the library details scroll as one (up / down on
                        // the D-pad), so a long description or a deep folder never squeezes the others.
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                                .verticalScroll(scroll),
                        ) {
                            if (facts.isNotEmpty()) InfoGrid(facts, Modifier.padding(bottom = 12.dp))
                            val description = found?.description
                            val note = when {
                                description != null -> null
                                details == null -> "Sign in to ScreenScraper in Settings, or scrape the game in ES-DE, for the description and a video."
                                result == null -> "Looking this game up..."
                                result?.error != null -> result?.error
                                found != null -> result?.source?.let { noDescription(it) }
                                result?.details == null -> "No description yet."
                                else -> "ScreenScraper doesn't know this game."
                            }
                            Text(
                                description ?: note.orEmpty(),
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (description != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            InfoGrid(library, Modifier.padding(top = 12.dp))
                        }
                    }
                    // The buttons, which are also what to tap on the touch screen.
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ActionHint(if (swapAB) "B" else "A", "Play", onPlay)
                        ActionHint("X", "Edit", onEdit)
                        ActionHint("Y", if (game.favorite) "Unfavorite" else "Favorite", onToggleFavorite)
                        if (hasManual) ActionHint("Select", if (manualLoading) "Loading manual..." else "Manual", onManual)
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

/** How far a swipe over the case has to go to show or hide the video. */
private val SWIPE_DISTANCE = 48.dp

/**
 * The tab names after L1, which switches between them (R1 is the video's): the selected one in a
 * marigold tag (Retro) or a filled pill (Modern). Each can be tapped.
 */
@Composable
private fun InfoTabs(names: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val retro = LocalRetro.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Hint(listOf("L1"), null)
        names.forEachIndexed { index, name ->
            val on = index == selected
            val shape = if (retro) RetroCardShape else RoundedCornerShape(50)
            Box(
                Modifier
                    .clip(shape)
                    .background(
                        when {
                            !on -> Color.Transparent
                            retro -> RetroTheme.Marigold
                            else -> MaterialTheme.colorScheme.secondaryContainer
                        },
                    )
                    .clickable { onSelect(index) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    name,
                    style = if (retro) RetroTheme.label(9) else MaterialTheme.typography.labelLarge,
                    color = when {
                        on && retro -> RetroTheme.Ink
                        on -> MaterialTheme.colorScheme.onSecondaryContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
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
