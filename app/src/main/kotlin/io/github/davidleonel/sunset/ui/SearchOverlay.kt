package io.github.davidleonel.sunset.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameKind
import io.github.davidleonel.sunset.data.Platforms
import java.text.Normalizer

/** At most this many results are listed; type more to narrow them down. */
private const val MAX_RESULTS = 60

private val MARKS = Regex("""\p{Mn}+""")
private val NOT_ALPHANUMERIC = Regex("""[^\p{L}\p{N}]+""")

/** [text] in lower case, without accents or punctuation, words separated by single spaces. */
fun searchForm(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(MARKS, "")
        .lowercase()
        .replace(NOT_ALPHANUMERIC, " ")
        .trim()

/** What a search looks through for one game: its title, then its console's name and folder id. */
class SearchEntry(val game: Game) {
    val title = searchForm(game.title)
    private val rest = searchForm(listOfNotNull(Platforms.byId(game.platformId)?.name, game.platformId).joinToString(" "))
    private val all = "$title $rest"

    /** Every word of [words] must appear somewhere; null if one doesn't. Lower is a better match. */
    fun score(words: List<String>, whole: String): Int? {
        if (words.any { it !in all }) return null
        return when {
            title.startsWith(whole) -> 0
            title.split(' ').any { it.startsWith(words.first()) } -> 1
            else -> 2
        }
    }
}

/** The games matching [query], best matches first, then A-Z. */
fun searchGames(index: List<SearchEntry>, query: String): List<Game> {
    val whole = searchForm(query)
    if (whole.isEmpty()) return emptyList()
    val words = whole.split(' ')
    return index.asSequence()
        .mapNotNull { entry -> entry.score(words, whole)?.let { entry to it } }
        .sortedWith(compareBy({ it.second }, { it.first.title }))
        .take(MAX_RESULTS)
        .map { it.first.game }
        .toList()
}

/**
 * The search, dropping down from the top bar: a search field and the games that match, or the
 * recently played ones while nothing is typed. The D-pad is handled by the caller ([selected] is the
 * highlighted row, -1 while the field has the focus): A plays, X goes to the game in the carousel,
 * B closes. On the touch screen a tap plays and a long press goes to the game.
 */
@Composable
fun SearchOverlay(
    visible: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    results: List<Game>,
    /** Whether [results] are the recently played games (nothing typed yet). */
    showingRecent: Boolean,
    selected: Int,
    fieldFocus: FocusRequester,
    swapAB: Boolean,
    /** The keyboard's search key: on to the results. */
    onSubmit: () -> Unit,
    onPlay: (Game) -> Unit,
    onGoTo: (Game) -> Unit,
    onClose: () -> Unit,
) {
    val retro = LocalRetro.current
    // The rest of the screen dims; a tap there closes the search.
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (retro) 0.3f else 0.45f))
                .pointerInput(Unit) { detectTapGestures { onClose() } },
        )
    }
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
    ) {
        // The whole screen height, so the list below can shrink to what fits.
        Box(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(top = 8.dp, bottom = 16.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            val panel = Modifier
                .widthIn(max = 820.dp)
                .fillMaxWidth(0.9f)
                // Taps inside stay inside.
                .pointerInput(Unit) { detectTapGestures { } }
            val body: @Composable () -> Unit = {
                SearchBody(query, onQueryChange, results, showingRecent, selected, fieldFocus, swapAB, onSubmit, onPlay, onGoTo, onClose)
            }
            if (retro) {
                RetroWindow(title = "Search", onClose = onClose, modifier = panel) { body() }
            } else {
                Surface(modifier = panel, shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    body()
                }
            }
        }
    }
}

@Composable
private fun SearchBody(
    query: String,
    onQueryChange: (String) -> Unit,
    results: List<Game>,
    showingRecent: Boolean,
    selected: Int,
    fieldFocus: FocusRequester,
    swapAB: Boolean,
    onSubmit: () -> Unit,
    onPlay: (Game) -> Unit,
    onGoTo: (Game) -> Unit,
    onClose: () -> Unit,
) {
    val retro = LocalRetro.current
    val listState = rememberLazyListState()
    // The rows shown when the search opens (the recently played games) come in as a wave.
    val entrance = rememberEntrance()
    // Scroll only as far as it takes to keep the highlighted row in view.
    LaunchedEffect(selected) {
        if (selected < 0) return@LaunchedEffect
        val info = listState.layoutInfo
        val row = info.visibleItemsInfo.firstOrNull { it.index == selected }
        when {
            row == null -> listState.animateScrollToItem(selected)
            row.offset < info.viewportStartOffset -> listState.animateScrollBy((row.offset - info.viewportStartOffset).toFloat())
            row.offset + row.size > info.viewportEndOffset -> listState.animateScrollBy((row.offset + row.size - info.viewportEndOffset).toFloat())
        }
    }
    // A new query starts at the best match (otherwise the list keeps the row it was on).
    LaunchedEffect(query) { listState.scrollToItem(0) }

    Column(Modifier.padding(16.dp)) {
        // The search field.
        Row(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .then(
                    if (retro) Modifier.pixelPanel(fill = Color.White, outline = if (selected < 0) RetroTheme.Tomato else RetroTheme.Khaki, shadow = null, unit = 3.dp)
                    else Modifier
                        .clip(RoundedCornerShape(26.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .border(2.dp, if (selected < 0) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(26.dp)),
                )
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (retro) PixelIcon(PixelIcons.Magnifier, RetroTheme.Deep, Modifier.size(22.dp))
            else Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.weight(1f).padding(start = 12.dp), contentAlignment = Alignment.CenterStart) {
                val style = MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.onSurface)
                if (query.isEmpty()) {
                    Text("Search every game on every console", style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = style,
                    cursorBrush = SolidColor(if (retro) RetroTheme.Tomato else MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus),
                )
            }
        }

        // What the list is.
        Text(
            when {
                showingRecent && results.isEmpty() -> "Type to search. Games you play show up here first."
                showingRecent -> "Recently played"
                results.isEmpty() -> "Nothing found. Try fewer words or another spelling."
                results.size >= MAX_RESULTS -> "The first $MAX_RESULTS matches. Type more to narrow them down"
                results.size == 1 -> "1 match"
                else -> "${results.size} matches"
            },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp, bottom = 6.dp, start = 4.dp),
        )

        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().weight(1f, fill = false)) {
            rising(entrance) {
                itemsIndexed(results, key = { _, game -> game.id }) { index, game ->
                    ResultRow(game, highlighted = index == selected, onPlay = { onPlay(game) }, onGoTo = { onGoTo(game) })
                }
            }
        }

        // The buttons, which can be tapped too (they act on the highlighted game, or the first one).
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val target = results.getOrNull(selected.coerceAtLeast(0))
            TappableHint(if (swapAB) "B" else "A", "Play", enabled = target != null) { target?.let(onPlay) }
            TappableHint("X", "Go to", enabled = target != null) { target?.let(onGoTo) }
            TappableHint(if (swapAB) "A" else "B", "Close", enabled = true, onClick = onClose)
        }
    }
}

@Composable
private fun ResultRow(game: Game, highlighted: Boolean, onPlay: () -> Unit, onGoTo: () -> Unit) {
    val retro = LocalRetro.current
    val blink = rememberBlink()
    val shape = if (retro) PixelShape(2.dp, 1) else RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                when {
                    !highlighted -> Color.Transparent
                    retro -> RetroTheme.Marigold
                    else -> MaterialTheme.colorScheme.secondaryContainer
                },
            )
            .combinedClickable(onClick = onPlay, onLongClick = onGoTo)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (retro) {
            // The same blinking arrow as the menus, with room kept on every row.
            Box(Modifier.width(16.dp), contentAlignment = Alignment.Center) {
                if (highlighted && blink) PixelIcon(PixelIcons.ArrowRight, RetroTheme.Ink, Modifier.size(width = 8.dp, height = 14.dp))
            }
        }
        // A small cover, or the app's icon.
        Box(
            Modifier
                .padding(start = if (retro) 6.dp else 0.dp)
                .size(width = 32.dp, height = 44.dp)
                .clip(if (retro) PixelShape(2.dp, 1) else RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            val art = game.artworkUri
            if (art != null) CoverImage(uri = art, contentDescription = null, modifier = Modifier.fillMaxSize())
            else if (game.kind != GameKind.ROM) EntryIcon(game, size = 26.dp)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(
                game.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (highlighted && retro) RetroTheme.Ink else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                game.subtitle(),
                style = MaterialTheme.typography.labelMedium,
                color = if (highlighted && retro) RetroTheme.Ink else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        if (game.favorite) {
            if (retro) PixelIcon(PixelIcons.Heart, RetroTheme.Tomato, Modifier.size(width = 18.dp, height = 16.dp))
            else Icon(Icons.Default.Star, contentDescription = "Favorite", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
    }
}

/** A button hint that can also be tapped. */
@Composable
private fun TappableHint(key: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
    ) {
        Hint(listOf(key), label)
    }
}
