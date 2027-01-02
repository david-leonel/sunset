package io.github.davidleonel.sunset.ui

import android.content.Context
import android.graphics.Bitmap
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImage
import io.github.davidleonel.sunset.data.DetailsResult
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameKind
import io.github.davidleonel.sunset.data.HomeLists
import io.github.davidleonel.sunset.data.Milestone
import io.github.davidleonel.sunset.data.MilestoneTier
import io.github.davidleonel.sunset.data.RaGame
import io.github.davidleonel.sunset.data.RaSummary
import io.github.davidleonel.sunset.data.greeting
import io.github.davidleonel.sunset.data.nextMilestone
import io.github.davidleonel.sunset.data.playTimeText
import java.util.Calendar
import java.util.Date
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

/*
 * The Home view of the Groups menu style, where Sunset starts: the game played last with its case,
 * picture and details, the games played before it, a row of cards (RetroAchievements, Sunset's own
 * milestones, play time, a game to try), then the favorites and the newest games.
 *
 * The D-pad moves through one section at a time (up / down) and along it (left / right); the
 * Groups screen hands the keys over (see HomeState) and keeps its top bar, search, game info and
 * status panel for this view too.
 */

/** The parts of the Home view, top to bottom. Only those with something in them are there. */
internal enum class HomeSection { RECENT, CARDS, FAVORITES, ADDED }

/** The cards of the second section, left to right. */
internal enum class HomeCard { TROPHIES, MILESTONES, STATS, PICK }

/** The Home view's lists and the sections they make. */
@Immutable
internal class HomeContent(val lists: HomeLists) {
    val sections: List<HomeSection> = buildList {
        if (lists.recent.isNotEmpty()) add(HomeSection.RECENT)
        add(HomeSection.CARDS)
        if (lists.favorites.isNotEmpty()) add(HomeSection.FAVORITES)
        if (lists.added.isNotEmpty()) add(HomeSection.ADDED)
    }

    fun games(section: HomeSection): List<Game> = when (section) {
        HomeSection.RECENT -> lists.recent
        HomeSection.FAVORITES -> lists.favorites
        HomeSection.ADDED -> lists.added
        HomeSection.CARDS -> emptyList()
    }

    fun count(section: HomeSection): Int = if (section == HomeSection.CARDS) HomeCard.entries.size else games(section).size
}

/**
 * Where the D-pad is on the Home view: a section, and a place in each section (kept while another
 * one has the focus). The game shown at the top (the hero) is the last game that had the focus.
 */
@Stable
internal class HomeState {
    private var section by mutableStateOf<HomeSection?>(null)
    private val indexes = mutableStateMapOf<HomeSection, Int>()
    private var heroId by mutableStateOf<Long?>(null)

    /** The game "Pick for you" shows. */
    var pickId by mutableStateOf<Long?>(null)

    /** Counts the shuffles (Y on the pick card); each one starts its roll. */
    var shuffles by mutableIntStateOf(0)
        private set

    fun section(content: HomeContent): HomeSection = section?.takeIf { it in content.sections } ?: content.sections.first()

    fun index(section: HomeSection, content: HomeContent): Int =
        (indexes[section] ?: 0).coerceIn(0, (content.count(section) - 1).coerceAtLeast(0))

    fun pick(content: HomeContent): Game? = pickId?.let { id -> content.lists.pickPool.firstOrNull { it.id == id } }

    private fun gameAt(section: HomeSection, index: Int, content: HomeContent): Game? =
        if (section == HomeSection.CARDS) pick(content)?.takeIf { HomeCard.entries.getOrNull(index) == HomeCard.PICK }
        else content.games(section).getOrNull(index)

    /** The game the D-pad is on, if it is on one (the pick card counts). */
    fun focusedGame(content: HomeContent): Game? = section(content).let { gameAt(it, index(it, content), content) }

    fun focusedCard(content: HomeContent): HomeCard? =
        section(content).takeIf { it == HomeSection.CARDS }?.let { HomeCard.entries[index(it, content)] }

    fun hero(content: HomeContent): Game? =
        heroId?.let(content.lists::find) ?: content.lists.recent.firstOrNull() ?: content.lists.favorites.firstOrNull() ?: pick(content)

    fun focus(section: HomeSection, index: Int, content: HomeContent) {
        this.section = section
        indexes[section] = index
        gameAt(section, index, content)?.let { heroId = it.id }
    }

    /** Up / down; false at the top or bottom, where the D-pad leaves for the top bar or the status button. */
    fun moveSection(delta: Int, content: HomeContent): Boolean {
        val order = content.sections
        val to = order.indexOf(section(content)) + delta
        if (to !in order.indices) return false
        focus(order[to], index(order[to], content), content)
        return true
    }

    /** Left / right along the section; false at either end. */
    fun move(delta: Int, content: HomeContent): Boolean {
        val section = section(content)
        val to = index(section, content) + delta
        if (to !in 0 until content.count(section)) return false
        focus(section, to, content)
        return true
    }

    /** Y on the pick card: another game (the card rolls to it). */
    fun shuffle(content: HomeContent): Boolean {
        val pool = content.lists.pickPool
        if (pool.isEmpty()) return false
        pickId = pool.filter { it.id != pickId }.ifEmpty { pool }.random().id
        heroId = pickId
        shuffles++
        return true
    }

    /** A game was just played: the first row starts on it again, and the top shows it. */
    fun backToStart() {
        indexes.remove(HomeSection.RECENT)
        if (section == null || section == HomeSection.RECENT) heroId = null
    }
}

/** The Home view under the Groups screen's top bar. [active]: the D-pad is in it (not on a bar). */
@Composable
internal fun HomeView(
    content: HomeContent,
    state: HomeState,
    active: Boolean,
    hero: Game?,
    /** The hero's details (ES-DE's or ScreenScraper's), once they were read. */
    detailsResult: DetailsResult?,
    raGames: Map<Long, RaGame>,
    /** Null while the user isn't signed in to RetroAchievements. */
    achievements: AchievementsActions?,
    milestonesSeen: Set<String>,
    onMilestonesSeen: (Set<String>) -> Unit,
    square: Boolean,
    accent: Color,
    onPlay: (Game) -> Unit,
    onHold: (Game) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val section = state.section(content)
    val listState = rememberLazyListState()

    // Everything slides and drops into place when the view opens (once the start-up curtain is gone).
    val curtainUp = LocalCurtainUp.current
    val appear = remember { Animatable(0f) }
    LaunchedEffect(curtainUp) { if (!curtainUp) appear.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }

    // Back from a game: the first row starts on it again.
    LaunchedEffect(content.lists.recent.firstOrNull()?.id) { state.backToStart() }
    LaunchedEffect(content.lists.pickPool) {
        if (state.pick(content) == null) state.pickId = content.lists.pickPool.randomOrNull()?.id
    }
    // The section in focus scrolls to the top (the first one fills the view).
    LaunchedEffect(section) {
        val index = content.sections.indexOf(section)
        if (index >= 0) listState.animateScrollToItem(index)
    }

    // RetroAchievements' points and latest unlocks, read when the view opens (kept for a while).
    var summary by remember { mutableStateOf<RaSummary?>(null) }
    var summaryRead by remember { mutableStateOf(false) }
    LaunchedEffect(achievements) {
        summary = null
        summaryRead = false
        val actions = achievements ?: return@LaunchedEffect
        summary = actions.summary()
        summaryRead = true
    }

    // The cards count up and fill their bars the first time they come into view.
    val cardsIndex = content.sections.indexOf(HomeSection.CARDS)
    val cardsVisible by remember(cardsIndex) {
        derivedStateOf { listState.layoutInfo.visibleItemsInfo.any { it.index == cardsIndex } }
    }
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(cardsVisible) { if (cardsVisible) revealed = true }

    // A milestone reached since the last visit gets its banner, one after the other.
    val fresh = content.lists.milestones.filter { it.unlocked && it.id !in milestonesSeen }
    var banner by remember { mutableStateOf<Milestone?>(null) }
    LaunchedEffect(fresh.map { it.id }, curtainUp) {
        if (fresh.isEmpty() || curtainUp) return@LaunchedEffect
        delay(900)
        for (milestone in fresh) {
            banner = milestone
            Feedback.play(Cue.TOGGLE_ON)
            delay(2800)
            banner = null
            delay(400)
        }
        onMilestonesSeen(fresh.map { it.id }.toSet())
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val viewHeight = maxHeight
        // The hero's picture, behind the first section. It drifts up and fades as that section scrolls away.
        HomeBackdrop(
            game = hero,
            modifier = Modifier
                .fillMaxWidth()
                .height(viewHeight)
                .graphicsLayer {
                    val first = listState.firstVisibleItemIndex
                    val offset = listState.firstVisibleItemScrollOffset.toFloat()
                    val height = size.height.coerceAtLeast(1f)
                    alpha = if (first > 0) 0f else (1f - offset / height * 1.4f).coerceIn(0f, 1f)
                    translationY = if (first > 0) 0f else -offset * 0.5f
                },
        )
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            items(content.sections.size, key = { content.sections[it].name }) { index ->
                val shown = content.sections[index]
                val focusedHere = active && section == shown
                val dimmed = section != shown
                when (shown) {
                    HomeSection.RECENT -> HeroSection(
                        content = content,
                        hero = hero,
                        detailsResult = detailsResult,
                        achievement = hero?.let { raGames[it.id] }?.takeIf { achievements != null },
                        rowFocused = focusedHere,
                        rowDimmed = dimmed,
                        focusedIndex = state.index(shown, content),
                        square = square,
                        accent = accent,
                        appear = { appear.value },
                        onTap = { i, game -> if (focusedHere && state.index(shown, content) == i) onPlay(game) else state.focus(shown, i, content) },
                        onHold = onHold,
                        onPlayHero = onPlay,
                        modifier = Modifier.fillParentMaxHeight(),
                    )
                    HomeSection.CARDS -> HomeCards(
                        content = content,
                        state = state,
                        focused = focusedHere,
                        dimmed = dimmed,
                        focusedIndex = state.index(shown, content),
                        revealed = revealed,
                        summary = summary,
                        summaryRead = summaryRead,
                        signedIn = achievements != null,
                        raGames = raGames,
                        accent = accent,
                        onTap = { i ->
                            val card = HomeCard.entries[i]
                            when {
                                !(focusedHere && state.index(shown, content) == i) -> state.focus(shown, i, content)
                                card == HomeCard.PICK -> state.pick(content)?.let(onPlay)
                                card == HomeCard.TROPHIES && achievements == null -> onOpenSettings()
                            }
                        },
                        onHold = onHold,
                    )
                    HomeSection.FAVORITES, HomeSection.ADDED -> HomeRow(
                        title = if (shown == HomeSection.FAVORITES) "Favorites" else "New in your library",
                        games = content.games(shown),
                        focusedIndex = state.index(shown, content),
                        focused = focusedHere,
                        dimmed = dimmed,
                        square = square,
                        accent = accent,
                        onTap = { i, game -> if (focusedHere && state.index(shown, content) == i) onPlay(game) else state.focus(shown, i, content) },
                        onHold = onHold,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
            }
        }
        MilestoneBanner(banner, Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
    }
}

// ------------------------------------------------------------------ the first section

/** The hero (its case, what it is, how long it was played, its achievements and description) over the "Jump back in" row. */
@Composable
private fun HeroSection(
    content: HomeContent,
    hero: Game?,
    detailsResult: DetailsResult?,
    achievement: RaGame?,
    rowFocused: Boolean,
    rowDimmed: Boolean,
    focusedIndex: Int,
    square: Boolean,
    accent: Color,
    appear: () -> Float,
    onTap: (Int, Game) -> Unit,
    onHold: (Game) -> Unit,
    onPlayHero: (Game) -> Unit,
    modifier: Modifier = Modifier,
) {
    val retro = LocalRetro.current
    val scrim = MaterialTheme.colorScheme.surface
    Column(
        modifier
            .fillMaxWidth()
            // Modern: the left side fades to the page colour, so the text reads over the picture.
            .then(
                if (retro) Modifier
                else Modifier.background(Brush.horizontalGradient(0f to scrim.copy(alpha = 0.92f), 0.55f to scrim.copy(alpha = 0.55f), 1f to Color.Transparent)),
            ),
    ) {
        // As wide as its text (up to a limit), so the picture behind shows beside it.
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(start = 28.dp, end = 24.dp, top = 6.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (hero != null) {
                HeroDetails(
                    game = hero,
                    lists = content.lists,
                    detailsResult = detailsResult,
                    achievement = achievement,
                    appear = appear,
                    square = square,
                    onClick = { onPlayHero(hero) },
                    onLongClick = { onHold(hero) },
                )
            }
        }
        HomeRow(
            title = if (content.lists.recentIsNew) "New in your library" else "Jump back in",
            games = content.lists.recent,
            focusedIndex = focusedIndex,
            focused = rowFocused,
            dimmed = rowDimmed,
            square = square,
            accent = accent,
            onTap = onTap,
            onHold = onHold,
            modifier = Modifier.padding(bottom = 4.dp),
        )
    }
}

/**
 * What the hero is, with a tag saying why it is here: a text box (Retro) or text over the picture
 * (Modern). It slides in when the view opens; for each new hero it pops and the title types out
 * again (Retro) or slides in (Modern). A tap plays the game, a long press opens its game info.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeroDetails(
    game: Game,
    lists: HomeLists,
    detailsResult: DetailsResult?,
    achievement: RaGame?,
    appear: () -> Float,
    square: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val retro = LocalRetro.current
    val scheme = MaterialTheme.colorScheme
    val soft = if (retro) RetroTheme.DeepSoft else scheme.onSurfaceVariant
    val enter = remember(game.id) { Animatable(0f) }
    LaunchedEffect(game.id) { enter.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 380f)) }
    val now = System.currentTimeMillis()
    val tag = when {
        lists.recentIsNew && lists.recent.any { it.id == game.id } -> "New in your library"
        game.lastPlayed <= 0L -> "Not played yet"
        game.id == lists.recent.firstOrNull()?.id -> "Continue"
        else -> "Played " + DateUtils.getRelativeTimeSpanString(game.lastPlayed, now, DateUtils.MINUTE_IN_MILLIS).toString().lowercase()
    }
    val found = detailsResult?.details?.takeIf { it.found }
    val facts = listOfNotNull(
        game.subtitle(),
        game.playTimeMs.takeIf { it >= 60_000L }?.let { "${playTimeText(it)} played" },
        game.playCount.takeIf { it > 1 }?.let { "$it sessions" },
        found?.year,
        found?.genre,
    ).joinToString(" · ")

    Row(
        modifier
            .graphicsLayer {
                // Slides in from the left when the view opens, and a little again for each new hero.
                val a = appear()
                val e = enter.value
                val x = (1f - a) * -60.dp.toPx() + (1f - e) * -24.dp.toPx()
                translationX = if (retro) (x / 4.dp.toPx()).roundToInt() * 4.dp.toPx() else x
                // A new hero: the box bounces in from a little smaller (past full size and back).
                val pop = lerp(0.94f, 1f, e)
                scaleX = pop
                scaleY = pop
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                alpha = (a * 1.4f).coerceAtMost(1f) * (0.3f + 0.7f * e.coerceAtMost(1f))
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .then(
                // Retro: a text box, like the bottom info bar, so the text reads over the picture.
                if (retro) Modifier
                    .widthIn(min = 420.dp, max = 760.dp)
                    .pixelPanel(fill = RetroTheme.Paper.copy(alpha = 0.92f), outline = RetroTheme.Khaki, unit = 3.dp, light = Color.White, dark = Color(0xFFEFE2AE))
                else Modifier.widthIn(max = 760.dp),
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = if (retro) 18.dp else 4.dp, vertical = if (retro) 14.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeroArt(game, square, enter = { enter.value }, onClick = onClick, onLongClick = onLongClick)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (retro) {
            RetroTag(Modifier.height(28.dp)) { Text(tag.uppercase(), style = RetroTheme.label(8), color = RetroTheme.Ink, maxLines = 1) }
        } else {
            Surface(shape = CircleShape, color = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer) {
                Text(tag, style = MaterialTheme.typography.labelLarge, maxLines = 1, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
            }
        }
        if (retro) {
            TypedText(game.title, RetroTheme.label(20), RetroTheme.Deep, maxLines = 2)
        } else {
            Text(
                game.title,
                style = MaterialTheme.typography.headlineMedium,
                color = scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (retro) ConsoleIcon(game.platformId, RetroTheme.Deep, Modifier.padding(end = 10.dp))
            Text(facts, style = MaterialTheme.typography.labelLarge, color = soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (achievement != null && achievement.achievements > 0 && achievement.progressAt > 0L) {
            val done = achievement.earned.toFloat() / achievement.achievements
            val fill = remember(game.id) { Animatable(0f) }
            LaunchedEffect(game.id, done) { fill.animateTo(done, tween(700, easing = FastOutSlowInEasing)) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val gold = achievement.earned >= achievement.achievements
                PixelIcon(TROPHY, if (gold) tierColor(MilestoneTier.GOLD, retro) else soft, Modifier.size(width = 18.dp, height = 16.dp))
                Text("${achievement.earned} of ${achievement.achievements} achievements", style = MaterialTheme.typography.labelLarge, color = soft, maxLines = 1)
                HomeBar(progress = { fill.value }, color = if (retro) RetroTheme.Teal else scheme.primary, modifier = Modifier.width(140.dp))
            }
        }
        found?.description?.let { description ->
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = soft,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        }
    }
}

/**
 * The hero's cover (or, for an app without one, its icon) in the text box. It turns in from
 * edge-on with each new hero, as a case being put on display.
 */
@Composable
private fun HeroArt(game: Game, square: Boolean, enter: () -> Float, onClick: () -> Unit, onLongClick: () -> Unit) {
    val retro = LocalRetro.current
    val turnIn = Modifier
        .padding(end = 20.dp)
        .graphicsLayer {
            val e = enter()
            // Retro turns in 15 degree steps, like a few frames of a spin.
            val angle = (1f - e) * -75f
            rotationY = if (retro) (angle / 15f).roundToInt() * 15f else angle
            cameraDistance = 12f * density
        }
    if (game.kind != GameKind.ROM && game.artworkUri == null) {
        val shape = RoundedCornerShape(24.dp)
        Box(
            turnIn
                .size(124.dp)
                .then(
                    if (retro) Modifier.pixelPanel(fill = RetroTheme.Sand, outline = RetroTheme.Khaki, unit = 3.dp)
                    else Modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ),
            contentAlignment = Alignment.Center,
        ) {
            EntryIcon(game, size = 84.dp)
        }
    } else {
        GameCard(
            game = game,
            onClick = onClick,
            onLongClick = onLongClick,
            dim = { 0f },
            shape = RoundedCornerShape(14.dp),
            modifier = turnIn.width(if (square) 148.dp else 100.dp).height(148.dp),
        )
    }
}

// ------------------------------------------------------------------ rows of games

/** A section's title: Press Start 2P in Retro (with an arrow while it has the focus), the usual title style otherwise. */
@Composable
private fun SectionTitle(title: String, focused: Boolean) {
    val retro = LocalRetro.current
    Row(Modifier.padding(start = 28.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (retro) {
            val blink = rememberBlink()
            Box(Modifier.size(width = 14.dp, height = 14.dp), contentAlignment = Alignment.Center) {
                if (focused && blink) PixelIcon(PixelIcons.ArrowRight, RetroTheme.Tomato, Modifier.size(width = 8.dp, height = 14.dp))
            }
            Text(title.uppercase(), style = RetroTheme.label(12), color = if (focused) RetroTheme.Deep else RetroTheme.DeepSoft, modifier = Modifier.padding(start = 6.dp))
        } else {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = if (focused) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * A titled row of covers. The one in focus pops up; the row scrolls so it stays in view. Covers
 * rise into place one after the other when the row first shows.
 */
@Composable
private fun HomeRow(
    title: String,
    games: List<Game>,
    focusedIndex: Int,
    focused: Boolean,
    dimmed: Boolean,
    square: Boolean,
    accent: Color,
    onTap: (Int, Game) -> Unit,
    onHold: (Game) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rowState = rememberLazyListState()
    LaunchedEffect(focusedIndex) { rowState.animateScrollToItem((focusedIndex - 2).coerceAtLeast(0)) }
    Column(modifier.fillMaxWidth()) {
        SectionTitle(title, focused)
        LazyRow(
            state = rowState,
            // Room above and beside the covers for the one in focus to pop up with its brackets.
            contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 22.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            itemsIndexed(games, key = { _, game -> game.id }) { index, game ->
                HomeTile(
                    game = game,
                    index = index,
                    isFocused = focused && index == focusedIndex,
                    dimmed = dimmed,
                    square = square,
                    accent = accent,
                    onClick = { onTap(index, game) },
                    onLongClick = { onHold(game) },
                )
            }
        }
    }
}

@Composable
private fun HomeTile(
    game: Game,
    index: Int,
    isFocused: Boolean,
    dimmed: Boolean,
    square: Boolean,
    accent: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val retro = LocalRetro.current
    val rise = remember { Animatable(0f) }
    val curtainUp = LocalCurtainUp.current
    LaunchedEffect(curtainUp) {
        if (curtainUp) return@LaunchedEffect
        delay(120L + 45L * index.coerceAtMost(8))
        rise.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 320f))
    }
    val pop by animateFloatAsState(if (isFocused) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 420f), label = "pop")
    val shape = RoundedCornerShape(16.dp)
    val launchStage = LocalLaunchStage.current
    GameCard(
        game = game,
        onClick = onClick,
        onLongClick = onLongClick,
        dim = { if (dimmed) 0.35f else 0f },
        highlight = { isFocused },
        shape = shape,
        modifier = Modifier
            .width(if (square) 164.dp else 112.dp)
            .height(164.dp)
            .graphicsLayer {
                val r = rise.value
                val p = pop
                val scale = lerp(0.55f, 1f, r) * (1f + 0.07f * p)
                scaleX = scale
                scaleY = scale
                translationY = (1f - r) * 36.dp.toPx() - p * 4.dp.toPx()
                // Hidden while its case flies out for a launch (see RetroLaunchOverlay).
                alpha = if (isFocused && launchStage.flying == game.id) 0f else 1f
            }
            // The Retro launch lifts the case off from here.
            .onGloballyPositioned { if (isFocused) launchStage.report(game.id, it) }
            .then(if (!retro && isFocused) Modifier.border(3.dp, accent, shape) else Modifier),
    )
}

// ------------------------------------------------------------------ cards

@Composable
private fun HomeCards(
    content: HomeContent,
    state: HomeState,
    focused: Boolean,
    dimmed: Boolean,
    focusedIndex: Int,
    revealed: Boolean,
    summary: RaSummary?,
    summaryRead: Boolean,
    signedIn: Boolean,
    raGames: Map<Long, RaGame>,
    accent: Color,
    onTap: (Int) -> Unit,
    onHold: (Game) -> Unit,
) {
    val rowState = rememberLazyListState()
    LaunchedEffect(focusedIndex) { rowState.animateScrollToItem((focusedIndex - 1).coerceAtLeast(0)) }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
        SectionTitle("Your corner", focused)
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            itemsIndexed(HomeCard.entries, key = { _, card -> card.name }) { index, card ->
                val cardFocused = focused && index == focusedIndex
                val frame: @Composable (String, @Composable () -> Unit) -> Unit = { title, body ->
                    HomeCardFrame(
                        title = title,
                        focused = cardFocused,
                        dimmed = dimmed,
                        accent = accent,
                        index = index,
                        onClick = { onTap(index) },
                        onLongClick = { if (card == HomeCard.PICK) state.pick(content)?.let(onHold) },
                        content = body,
                    )
                }
                when (card) {
                    HomeCard.TROPHIES -> frame("RetroAchievements") { TrophiesCard(signedIn, summary, summaryRead, raGames, revealed) }
                    HomeCard.MILESTONES -> frame("Milestones") { MilestonesCard(content.lists.milestones, revealed) }
                    HomeCard.STATS -> frame("Your play") { StatsCard(content.lists, revealed) }
                    HomeCard.PICK -> frame("Pick for you") { PickCard(content, state, cardFocused) }
                }
            }
        }
    }
}

/** A card: a paper panel (Retro) or a rounded surface, outlined while it has the focus. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeCardFrame(
    title: String,
    focused: Boolean,
    dimmed: Boolean,
    accent: Color,
    index: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val retro = LocalRetro.current
    val scheme = MaterialTheme.colorScheme
    val rise = remember { Animatable(0f) }
    val curtainUp = LocalCurtainUp.current
    LaunchedEffect(curtainUp) {
        if (curtainUp) return@LaunchedEffect
        delay(80L * index)
        rise.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 300f))
    }
    val pop by animateFloatAsState(if (focused) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 420f), label = "cardPop")
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier
            .width(300.dp)
            .height(200.dp)
            .graphicsLayer {
                val scale = lerp(0.85f, 1f, rise.value) * (1f + 0.04f * pop)
                scaleX = scale
                scaleY = scale
                translationY = (1f - rise.value) * 40.dp.toPx()
                alpha = rise.value * (if (dimmed) 0.7f else 1f)
                // Faded without an offscreen layer, which would cut off the shadow and the focus brackets.
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .then(
                if (retro) Modifier
                    .focusBrackets({ focused })
                    .pixelPanel(
                        fill = RetroTheme.Paper,
                        outline = if (focused) RetroTheme.Tomato else RetroTheme.Khaki,
                        unit = 3.dp,
                        light = Color.White,
                        dark = Color(0xFFEFE2AE),
                    )
                else Modifier
                    .clip(shape)
                    .background(scheme.surfaceContainerHigh.copy(alpha = 0.94f))
                    .border(if (focused) 3.dp else 1.dp, if (focused) accent else scheme.outlineVariant, shape),
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(
            if (retro) title.uppercase() else title,
            style = if (retro) RetroTheme.label(8) else MaterialTheme.typography.labelLarge,
            color = if (retro) RetroTheme.DeepSoft else scheme.onSurfaceVariant,
            maxLines = 1,
        )
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
    }
}

/** A big number for a card: Press Start 2P in Retro, a large headline otherwise. */
@Composable
private fun bigNumberStyle(): TextStyle = if (LocalRetro.current) RetroTheme.label(20) else MaterialTheme.typography.headlineMedium

@Composable
private fun cardTextColor(): Color = if (LocalRetro.current) RetroTheme.Deep else MaterialTheme.colorScheme.onSurface

@Composable
private fun cardSoftColor(): Color = if (LocalRetro.current) RetroTheme.DeepSoft else MaterialTheme.colorScheme.onSurfaceVariant

/**
 * RetroAchievements: the user's points (counting up), what they unlocked in the games Sunset matched,
 * and the badges of their latest unlocks, with a glint running over them. Signed out, how to sign in.
 */
@Composable
private fun TrophiesCard(signedIn: Boolean, summary: RaSummary?, summaryRead: Boolean, raGames: Map<Long, RaGame>, revealed: Boolean) {
    val retro = LocalRetro.current
    val soft = cardSoftColor()
    if (!signedIn) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PixelIcon(TROPHY, if (retro) RetroTheme.Khaki else soft.copy(alpha = 0.4f), Modifier.size(width = 36.dp, height = 32.dp))
            Text(
                "Sign in under Settings › RetroAchievements to see your points and latest unlocks here.",
                style = MaterialTheme.typography.bodyMedium,
                color = soft,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Hint(listOf("A"), "Settings")
        }
        return
    }
    val known = raGames.values.filter { it.progressAt > 0L && it.achievements > 0 }
    val earned = known.sumOf { it.earned }
    val total = known.sumOf { it.achievements }
    val mastered = known.count { it.earned >= it.achievements }
    val points = rememberCountUp(summary?.points?.toLong() ?: 0L, revealed && summary != null)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelIcon(TROPHY, tierColor(MilestoneTier.GOLD, retro), Modifier.size(width = 27.dp, height = 24.dp).shine(revealed, periodMs = 4200))
            Text(
                when {
                    summary != null -> "%,d".format(points)
                    summaryRead -> "-"
                    else -> "..."
                },
                style = bigNumberStyle(),
                color = cardTextColor(),
                maxLines = 1,
                modifier = Modifier.padding(start = 10.dp),
            )
            Text(" points", style = MaterialTheme.typography.labelLarge, color = soft, maxLines = 1)
        }
        Text(
            buildList {
                if (total > 0) add("$earned of $total unlocked")
                if (mastered > 0) add("$mastered mastered")
                if (isEmpty()) add(summary?.user ?: "Stay on a game to read its achievements")
            }.joinToString(" · "),
            style = MaterialTheme.typography.labelLarge,
            color = soft,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val unlocks = summary?.unlocks.orEmpty()
        if (unlocks.isEmpty()) {
            Text(
                if (summary == null && !summaryRead) "Reading your latest unlocks..." else if (summary == null) "Couldn't reach RetroAchievements" else "No unlocks in the last 30 days",
                style = MaterialTheme.typography.bodySmall,
                color = soft,
                maxLines = 2,
            )
        } else {
            Text("Latest: ${unlocks.first().title}", style = MaterialTheme.typography.bodySmall, color = soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                unlocks.take(6).forEachIndexed { i, unlock ->
                    AsyncImage(
                        model = unlock.badgeUrl,
                        contentDescription = unlock.title,
                        filterQuality = if (retro) FilterQuality.None else FilterQuality.Low,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(if (retro) RectangleShape else RoundedCornerShape(8.dp))
                            .shine(revealed, periodMs = 5200, delayMs = 260L * i),
                    )
                }
            }
        }
    }
}

/** Sunset's milestones: a shelf of trophies (in their tier's colour once reached) and the next one to go for. */
@Composable
private fun MilestonesCard(milestones: List<Milestone>, revealed: Boolean) {
    val retro = LocalRetro.current
    val soft = cardSoftColor()
    val reached = milestones.count { it.unlocked }
    val next = nextMilestone(milestones)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$reached", style = bigNumberStyle(), color = cardTextColor())
            Text(" of ${milestones.size} reached", style = MaterialTheme.typography.labelLarge, color = soft, modifier = Modifier.padding(start = 4.dp))
        }
        milestones.chunked(5).forEach { shelf ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                shelf.forEach { milestone ->
                    val i = milestones.indexOf(milestone)
                    PixelIcon(
                        TROPHY,
                        if (milestone.unlocked) tierColor(milestone.tier, retro) else lockedColor(retro),
                        Modifier.size(width = 27.dp, height = 24.dp).shine(revealed && milestone.unlocked, periodMs = 4600, delayMs = 150L * i),
                    )
                }
            }
        }
        if (next == null) {
            Text("Every milestone reached!", style = MaterialTheme.typography.labelLarge, color = cardTextColor(), maxLines = 1)
        } else {
            val fill = remember { Animatable(0f) }
            LaunchedEffect(revealed, next.progress) { if (revealed) fill.animateTo(next.progress, tween(900, easing = FastOutSlowInEasing)) }
            Text("Next: ${next.title} · ${next.goal}", style = MaterialTheme.typography.labelMedium, color = cardTextColor(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HomeBar(progress = { fill.value }, color = tierColor(next.tier, retro), modifier = Modifier.weight(1f))
                Text(next.progressText, style = MaterialTheme.typography.labelSmall, color = soft, maxLines = 1)
            }
        }
    }
}

/** Play time in all (counting up), sessions and systems, and bars for the systems played longest. */
@Composable
private fun StatsCard(lists: HomeLists, revealed: Boolean) {
    val retro = LocalRetro.current
    val soft = cardSoftColor()
    val stats = lists.stats
    val total = rememberCountUp(stats.totalMs, revealed)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(playTimeText(total), style = bigNumberStyle(), color = cardTextColor(), maxLines = 1)
        Text(
            "${stats.sessions} sessions · ${stats.played} played · ${stats.library} games · ${stats.systems} systems",
            style = MaterialTheme.typography.labelMedium,
            color = soft,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (stats.bySystem.isEmpty()) {
            Text(
                "Play a game for half a minute or more and its time counts here.",
                style = MaterialTheme.typography.bodySmall,
                color = soft,
                maxLines = 3,
            )
        } else {
            val longest = stats.bySystem.first().second.toFloat()
            stats.bySystem.take(3).forEachIndexed { i, (platformId, ms) ->
                val fill = remember { Animatable(0f) }
                LaunchedEffect(revealed, ms) {
                    if (!revealed) return@LaunchedEffect
                    delay(150L * i)
                    fill.animateTo(ms / longest, tween(800, easing = FastOutSlowInEasing))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.width(34.dp), contentAlignment = Alignment.Center) {
                        if (retro) ConsoleIcon(platformId, RetroTheme.Deep)
                        else Text(platformId.uppercase().take(4), style = MaterialTheme.typography.labelSmall, color = soft, maxLines = 1)
                    }
                    HomeBar(progress = { fill.value }, color = if (retro) RetroTheme.Teal else MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    Text(playTimeText(ms), style = MaterialTheme.typography.labelSmall, color = soft, maxLines = 1, modifier = Modifier.width(76.dp))
                }
            }
        }
    }
}

/**
 * A game to try: one never started (or not for a month). Y rolls through the games like a slot
 * machine, slowing down until it lands on another one.
 */
@Composable
private fun PickCard(content: HomeContent, state: HomeState, focused: Boolean) {
    val soft = cardSoftColor()
    val pool = content.lists.pickPool
    val pick = state.pick(content)
    var rolling by remember { mutableStateOf<Game?>(null) }
    val drop = remember { Animatable(0f) }
    val land = remember { Animatable(0f) }
    LaunchedEffect(state.shuffles) {
        if (state.shuffles == 0 || pool.size < 2) return@LaunchedEffect
        var wait = 40L
        repeat(12) {
            rolling = pool.random()
            Feedback.play(Cue.MOVE)
            drop.snapTo(-1f)
            drop.animateTo(0f, tween(wait.toInt(), easing = LinearEasing))
            wait = (wait * 1.22f).toLong()
        }
        rolling = null
        Feedback.play(Cue.SELECT)
        land.snapTo(1f)
        land.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 500f))
    }
    val shown = rolling ?: pick
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .width(84.dp)
                .height(126.dp)
                .clip(RoundedCornerShape(12.dp))
                .graphicsLayer {
                    translationY = drop.value * 40.dp.toPx()
                    val s = 1f + 0.12f * land.value
                    scaleX = s
                    scaleY = s
                },
        ) {
            if (shown != null) GameCard(game = shown, onClick = {}, onLongClick = {}, dim = { 0f }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (shown == null) {
                Text("Nothing to pick yet", style = MaterialTheme.typography.bodyMedium, color = soft)
            } else {
                Text(shown.title, style = MaterialTheme.typography.titleSmall, color = cardTextColor(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(shown.subtitle(), style = MaterialTheme.typography.labelMedium, color = soft, maxLines = 1)
                Text(
                    if (shown.lastPlayed <= 0L) "Never played"
                    else "Played " + DateUtils.getRelativeTimeSpanString(shown.lastPlayed, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString().lowercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = soft,
                    maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                if (focused) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Hint(listOf("A"), "Play")
                        if (pool.size > 1) Hint(listOf("Y"), "Shuffle")
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ small parts

/** A progress bar: pixel segments in Retro, a rounded bar otherwise. [progress] is read while drawing. */
@Composable
private fun HomeBar(progress: () -> Float, color: Color, modifier: Modifier = Modifier) {
    val retro = LocalRetro.current
    val track = if (retro) RetroTheme.Sand else MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(modifier.height(if (retro) 10.dp else 8.dp)) {
        val p = progress().coerceIn(0f, 1f)
        if (retro) {
            val u = 2.dp.toPx().roundToInt().toFloat()
            drawRect(RetroTheme.Khaki)
            drawRect(track, Offset(u, u), Size(size.width - 2 * u, size.height - 2 * u))
            // Whole segments only, like an old health bar.
            val segment = 6.dp.toPx().roundToInt().toFloat()
            val inner = size.width - 2 * u
            val filled = (inner * p / segment).toInt() * segment
            var x = u
            while (x < u + filled) {
                drawRect(color, Offset(x, u), Size((segment - u).coerceAtMost(u + filled - x), size.height - 2 * u))
                x += segment
            }
        } else {
            val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2, size.height / 2)
            drawRoundRect(track, cornerRadius = r)
            if (p > 0f) drawRoundRect(color, size = Size((size.width * p).coerceAtLeast(size.height), size.height), cornerRadius = r)
        }
    }
}

/** Counts from 0 up to [target] once [run] is true; later changes show at once. */
@Composable
private fun rememberCountUp(target: Long, run: Boolean): Long {
    val fraction = remember { Animatable(0f) }
    LaunchedEffect(run) { if (run) fraction.animateTo(1f, tween(1400, easing = FastOutSlowInEasing)) }
    return (target * fraction.value).toLong()
}

/** A trophy's colour for its tier. */
private fun tierColor(tier: MilestoneTier, retro: Boolean): Color = when (tier) {
    MilestoneTier.BRONZE -> if (retro) Color(0xFFC8733A) else Color(0xFFB87333)
    MilestoneTier.SILVER -> if (retro) Color(0xFF9DB2BA) else Color(0xFF9AA7AD)
    MilestoneTier.GOLD -> if (retro) RetroTheme.Marigold else Color(0xFFE0A526)
}

@Composable
private fun lockedColor(retro: Boolean): Color =
    // A faint grey-teal shadow, so a trophy not reached yet never looks like a gold one.
    if (retro) RetroTheme.DeepSoft.copy(alpha = 0.2f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)

/** "Trophy unlocked": drops in from the top with the milestone, the trophy bouncing among sparkles, then goes. */
@Composable
private fun MilestoneBanner(milestone: Milestone?, modifier: Modifier = Modifier) {
    var last by remember { mutableStateOf<Milestone?>(null) }
    if (milestone != null) last = milestone
    val retro = LocalRetro.current
    AnimatedVisibility(
        visible = milestone != null,
        modifier = modifier,
        enter = slideInVertically(spring(dampingRatio = 0.6f, stiffness = 300f)) { -it * 2 } + fadeIn(),
        exit = slideOutVertically { -it * 2 } + fadeOut(),
    ) {
        val shown = last ?: return@AnimatedVisibility
        val bounce = remember { Animatable(0f) }
        LaunchedEffect(shown.id) {
            repeat(3) {
                bounce.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
                bounce.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 600f))
            }
        }
        val body: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                    Sparkles(Modifier.fillMaxSize(), if (retro) Color.White else MaterialTheme.colorScheme.onTertiaryContainer)
                    PixelIcon(
                        TROPHY,
                        tierColor(shown.tier, retro).let { if (retro && shown.tier == MilestoneTier.GOLD) RetroTheme.Paper else it },
                        Modifier.size(width = 36.dp, height = 32.dp).graphicsLayer { translationY = -bounce.value * 10.dp.toPx() },
                    )
                }
                Column(Modifier.padding(start = 12.dp, end = 8.dp)) {
                    Text(
                        if (retro) "TROPHY UNLOCKED" else "Milestone reached",
                        style = if (retro) RetroTheme.label(8) else MaterialTheme.typography.labelMedium,
                        color = if (retro) RetroTheme.Ink else MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    Text(
                        shown.title,
                        style = if (retro) RetroTheme.label(16) else MaterialTheme.typography.titleLarge,
                        color = if (retro) RetroTheme.Ink else MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Text(
                        shown.goal,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (retro) RetroTheme.Ink else MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
        if (retro) {
            Box(
                Modifier
                    .pixelPanel(fill = RetroTheme.Marigold, outline = Color(0xFFD98B14), unit = 4.dp, light = Color(0xFFF8C463), dark = Color(0xFFE0931C))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) { body() }
        } else {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shadowElevation = 8.dp,
            ) { Box(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) { body() } }
        }
    }
}

/** Four-pointed sparkles popping up and fading around the middle, for the trophy banner. */
@Composable
private fun Sparkles(modifier: Modifier, color: Color) {
    val transition = rememberInfiniteTransition(label = "sparkles")
    val time by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "sparkleTime")
    val retro = LocalRetro.current
    Canvas(modifier) {
        val spots = listOf(0.12f to 0.2f, 0.85f to 0.15f, 0.92f to 0.7f, 0.08f to 0.78f, 0.5f to 0.02f, 0.55f to 0.96f)
        val unit = if (retro) 2.dp.toPx().roundToInt().toFloat() else 1.5.dp.toPx()
        spots.forEachIndexed { i, (fx, fy) ->
            val phase = (time + i / spots.size.toFloat()) % 1f
            // Grows, then shrinks away: 0, 1, 2, 1, 0 arms long.
            val reach = (sin(phase * PI.toFloat()) * 3f).let { if (retro) it.roundToInt().toFloat() else it }
            if (reach <= 0.2f) return@forEachIndexed
            val cx = (size.width * fx / unit).roundToInt() * unit
            val cy = (size.height * fy / unit).roundToInt() * unit
            drawRect(color, Offset(cx - unit * reach, cy), Size(unit * (2 * reach + 1), unit))
            drawRect(color, Offset(cx, cy - unit * reach), Size(unit, unit * (2 * reach + 1)))
        }
    }
}

// ------------------------------------------------------------------ the picture behind

/** How many pixels across the Retro theme's picture is: big, sharp pixels when stretched. */
private const val RETRO_ART_COLUMNS = 240

/** One slow drift of the picture, in milliseconds. */
private const val DRIFT_MS = 40_000L

/** How often the Retro picture's drift steps. */
private const val RETRO_DRIFT_STEP_MS = 500L

/** 0 to 1 over [DRIFT_MS], for slow idle motion: the Retro clock's steps, a frame animation in Modern, still with animations off. */
@Composable
private fun rememberDrift(): () -> Float {
    if (!LocalAnimations.current) return { 0.25f }
    if (LocalRetro.current) {
        // Twice a second, not on every tick of the Retro clock: the big pixels move a step at a
        // time, and the picture (a full-screen layer) only redraws when they do.
        val tick = LocalRetroTick.current
        val step = remember(tick) { derivedStateOf { (retroMillis(tick.value) % DRIFT_MS) / RETRO_DRIFT_STEP_MS } }
        return { step.value * RETRO_DRIFT_STEP_MS.toFloat() / DRIFT_MS }
    }
    val transition = rememberInfiniteTransition(label = "drift")
    val t = transition.animateFloat(0f, 1f, infiniteRepeatable(tween(DRIFT_MS.toInt(), easing = LinearEasing)), label = "driftTime")
    return { t.value }
}

/**
 * The hero's picture (its wide background if it has one, else its cover) slowly drifting and
 * zooming, fading out towards the text and the row below. Retro: in big pixels, faded and swapped
 * with a dithered dissolve like an old console's. Modern: smooth, cross-faded.
 */
@Composable
private fun HomeBackdrop(game: Game?, modifier: Modifier = Modifier) {
    val retro = LocalRetro.current
    val uri = game?.heroUri ?: game?.artworkUri
    val wide = game?.heroUri != null
    var current by remember { mutableStateOf<ImageBitmap?>(null) }
    var previous by remember { mutableStateOf<ImageBitmap?>(null) }
    val mix = remember { Animatable(1f) }
    LaunchedEffect(uri, retro) {
        val next: Bitmap? = if (uri == null) null else {
            // A short pause, so running along the row doesn't read every picture on the way.
            delay(140)
            if (retro) BackdropCache.pixels(uri, RETRO_ART_COLUMNS) else BackdropCache.render(uri, if (wide) 0f else 0.55f)
        }
        val image = next?.asImageBitmap()
        if (image == null && current == null) return@LaunchedEffect
        previous = current
        current = image
        mix.snapTo(0f)
        if (retro) {
            // Eight steps of the dither, like an old console's fade: eight redraws, not one a frame.
            for (step in 1..8) {
                delay(60)
                mix.snapTo(step / 8f)
            }
        } else {
            mix.animateTo(1f, tween(450, easing = LinearEasing))
        }
        previous = null
    }
    val drift = rememberDrift()
    Spacer(
        modifier
            // The fade cuts into what is drawn here, so it needs a layer of its own, but only while
            // there is a picture: without one, nothing is drawn at all.
            .graphicsLayer {
                compositingStrategy = if (current != null || previous != null) CompositingStrategy.Offscreen else CompositingStrategy.Auto
            }
            .drawWithCache {
                val cell = 4.dp.toPx().roundToInt().coerceAtLeast(1)
                val mask = if (retro) ditherFade(size, cell) else null
                val across = Brush.horizontalGradient(0.18f to Color.Transparent, 0.62f to Color.Black, startX = 0f, endX = size.width)
                val down = Brush.verticalGradient(
                    0f to Color.Transparent, 0.10f to Color.Black, 0.32f to Color.Black, 0.72f to Color.Transparent,
                    startY = 0f, endY = size.height,
                )
                fun DrawScope.layer(image: ImageBitmap, visible: Float) {
                    if (visible <= 0f) return
                    if (visible >= 1f || !retro) {
                        drawArt(image, drift(), retro, alpha = visible.coerceIn(0f, 1f))
                        return
                    }
                    val level = (visible * 16).roundToInt().coerceIn(0, 16)
                    if (level == 0) return
                    val brush = DitherBrushes.level(level, cell)
                    drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), Paint()) }
                    drawArt(image, drift(), retro)
                    drawRect(brush, blendMode = BlendMode.DstIn)
                    drawIntoCanvas { it.restore() }
                }
                onDrawBehind {
                    val cur = current
                    val old = previous
                    if (cur == null && old == null) return@onDrawBehind
                    val m = mix.value
                    old?.let { layer(it, if (cur == null) 1f - m else 1f) }
                    cur?.let { layer(it, m) }
                    if (mask != null) {
                        drawImage(mask, dstSize = IntSize(mask.width * cell, mask.height * cell), filterQuality = FilterQuality.None, blendMode = BlendMode.DstIn)
                    } else {
                        drawRect(across, blendMode = BlendMode.DstIn)
                        drawRect(down, blendMode = BlendMode.DstIn)
                    }
                    // The linen weave of the other Retro backgrounds, on the picture only (the page has its own).
                    if (retro) drawRect(PaperTexture.brush, blendMode = BlendMode.SrcAtop)
                }
            },
    )
}

/**
 * The Retro picture's fade as a dithered mask, one pixel per [cell]: solid at the top right, thinning
 * out in a Bayer pattern towards the left (where the text is) and the bottom (the row of covers).
 */
private fun ditherFade(size: Size, cell: Int): ImageBitmap {
    val columns = ceil(size.width / cell).toInt().coerceAtLeast(1)
    val rows = ceil(size.height / cell).toInt().coerceAtLeast(1)
    val pixels = IntArray(columns * rows)
    fun ramp(v: Float) = v.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    for (y in 0 until rows) {
        // In from the top bar, out before the row of covers.
        val fy = y / rows.toFloat()
        val down = ramp(fy / 0.10f) * (1f - ramp((fy - 0.32f) / 0.38f))
        for (x in 0 until columns) {
            val across = ramp((x / columns.toFloat() - 0.18f) / 0.44f)
            val cover = across * down
            val threshold = (BAYER[(y % 4) * 4 + x % 4] + 0.5f) / 16f
            if (cover > threshold) pixels[y * columns + x] = -1
        }
    }
    return Bitmap.createBitmap(pixels, columns, rows, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** Draws [image] over the whole area, cropped to fill it, zoomed and panned a little by [t] (0-1). */
private fun DrawScope.drawArt(image: ImageBitmap, t: Float, retro: Boolean, alpha: Float = 1f) {
    val iw = image.width.toFloat()
    val ih = image.height.toFloat()
    if (iw <= 0f || ih <= 0f || size.width <= 0f || size.height <= 0f) return
    val angle = 2f * PI.toFloat() * t
    val zoom = 1.08f + 0.05f * sin(angle)
    val target = size.width / size.height
    var sw = if (iw / ih > target) ih * target else iw
    var sh = if (iw / ih > target) ih else iw / target
    sw /= zoom
    sh /= zoom
    val x = (iw - sw) * (0.5f + 0.45f * cos(angle))
    val y = (ih - sh) * (0.35f + 0.3f * sin(angle))
    drawImage(
        image,
        srcOffset = IntOffset(x.roundToInt(), y.roundToInt()),
        srcSize = IntSize(sw.roundToInt().coerceAtLeast(1), sh.roundToInt().coerceAtLeast(1)),
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        alpha = alpha,
        filterQuality = if (retro) FilterQuality.None else FilterQuality.Medium,
    )
}

// ------------------------------------------------------------------ the clock

/** The time, brought up to date at every full minute (and never while a game covers Sunset). */
@Composable
internal fun rememberMinuteClock(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedWhileStarted(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000L - now % 60_000L + 50L)
        }
    }
    return now
}

/** "Good evening · Thursday, 2 January · 21:42", in the device's date and time format. */
internal fun homeClockLine(context: Context, now: Long): String {
    val hour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
    val day = DateUtils.formatDateTime(context, now, DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR)
    val time = DateFormat.getTimeFormat(context).format(Date(now))
    return "${greeting(hour)} · $day · $time"
}
