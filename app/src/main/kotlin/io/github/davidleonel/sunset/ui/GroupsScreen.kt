package io.github.davidleonel.sunset.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.key
import kotlinx.coroutines.Job
import io.github.davidleonel.sunset.data.CollectionInfo
import io.github.davidleonel.sunset.data.DetailsResult
import io.github.davidleonel.sunset.data.Emulators
import java.io.File
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameKind
import io.github.davidleonel.sunset.data.Platforms
import io.github.davidleonel.sunset.data.RomRoot
import io.github.davidleonel.sunset.data.SortOrder
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the Groups menu style shows under its top bar. Chosen from the menu at the top left. */
enum class LibraryView(val label: String) {
    /** ROMs, plus apps moved into the games view: one row per console. */
    EMULATION("Emulation"),
    /** Games that run natively instead of in an emulator (for now, those built by Peanuts Native). */
    RECOMPS("Recomps"),
    /** The Android apps and shortcuts, as on the Apps page. */
    ANDROID("Android"),
}

/** Group id for the apps and shortcuts moved into the games view. Platform ids never start with underscores. */
private const val APPS_GROUP = "__apps"

/** A game that runs natively (a recomp) rather than in an emulator: a Peanuts / Banana Native game or a Recompa port. */
private fun Game.isRecomp(): Boolean = Platforms.byId(platformId)?.recomp == true

/** The part of the games view that [view] shows: recomps under Recomps, everything else under Emulation. */
private fun List<Game>.inView(view: LibraryView): List<Game> = when (view) {
    LibraryView.EMULATION -> filter { !it.isRecomp() }
    LibraryView.RECOMPS -> filter { it.isRecomp() }
    LibraryView.ANDROID -> emptyList()
}

/** One row of the Emulation view: a console, the order its games are in, and those games (filtered and sorted). */
private data class GameGroup(val id: String, val title: String, val sort: SortOrder, val games: List<Game>)

/**
 * One row per console, A-Z by console name, then one row for apps in the games view (if there are any).
 * Each console uses its own sort order from [groupSorts], or [defaultSort] when it has none.
 */
private fun groupGames(games: List<Game>, defaultSort: SortOrder, groupSorts: Map<String, SortOrder>): List<GameGroup> {
    fun group(id: String, title: String, list: List<Game>): GameGroup {
        val sort = groupSorts[id] ?: defaultSort
        return GameGroup(id, title, sort, list.sortedFor(sort))
    }
    // ROMs, and apps that belong to a system (Recompa's ports), each in their system's row.
    val (withSystem, apps) = games.partition { it.kind == GameKind.ROM || it.platformId != null }
    val consoles = withSystem
        .groupBy { it.platformId.orEmpty() }
        .map { (id, list) -> group(id, Platforms.byId(id)?.name ?: id.ifEmpty { "Other" }, list) }
        .sortedBy { it.title.lowercase() }
    return if (apps.isEmpty()) consoles else consoles + group(APPS_GROUP, "Apps", apps)
}

/**
 * A console's carousel loops (past the last game comes the first again) once it has this many games.
 * With fewer, the same cover would show twice on screen at once, so those stop at both ends.
 */
private const val LOOP_MIN_GAMES = 7

/** Pages of a looping carousel. It starts in the middle, so it can go a very long way either way. */
private const val LOOP_PAGES = 1_000_000

private fun loops(gameCount: Int): Boolean = gameCount >= LOOP_MIN_GAMES

/** How many pages a carousel of [gameCount] games has. */
private fun carouselPages(gameCount: Int): Int = if (loops(gameCount)) LOOP_PAGES else gameCount

/** The page a carousel starts on: the first game, near the middle when it loops. */
private fun carouselStart(gameCount: Int): Int =
    if (loops(gameCount)) LOOP_PAGES / 2 - (LOOP_PAGES / 2) % gameCount else 0

/** The game a carousel page shows; pages repeat the list when the carousel loops. */
private fun List<Game>.atPage(page: Int): Game? = if (isEmpty()) null else this[page.mod(size)]

/**
 * The page of game [index] on the same lap of the list as [page], so the carousel moves the short
 * way there instead of spinning through the whole list.
 */
private fun pageOfIndex(page: Int, gameCount: Int, index: Int): Int =
    if (loops(gameCount)) page - page.mod(gameCount) + index else index

/** How long a game stays in focus before its description and video are fetched, so scrolling past costs nothing. */
private const val DETAILS_DELAY_MS = 700L

/** What starts [game]: its own emulator, the platform's from Settings, the first installed one, or an app. */
private fun playsWith(game: Game, choices: Map<String, String>, installed: Set<String>): String {
    if (game.kind != GameKind.ROM) return "Android app"
    val platform = Platforms.byId(game.platformId) ?: return "Unknown system"
    val own = game.emulatorId?.let { Emulators.byId(it) }
        ?.takeIf { it.id in installed && it in Emulators.candidates(platform) }
    val emulator = own ?: Emulators.resolve(platform, choices, installed)
    return emulator?.name ?: if (platform.recomp) "${platform.name} (not installed)" else "None installed"
}

/** The top bar's buttons, in D-pad order. */
private const val BAR_VIEW = 0
private const val BAR_SEARCH = 1
private const val BAR_SETTINGS = 2

/** Holding the confirm button this long opens the game info instead of playing. */
private const val HOLD_MS = 450L

/** The confirm button while it is down: the game it went down on, and whether holding it has already acted. */
private class HeldButton {
    var game: Game? = null
    var fired = false
    var job: Job? = null

    fun reset() {
        job?.cancel()
        job = null
        game = null
        fired = false
    }
}

/** One row of a pop-up menu. */
private data class MenuEntry(val label: String, val checked: Boolean, val onPick: () -> Unit)

/** The control a pop-up menu belongs to: its left edge, top and bottom, in pixels. */
private data class MenuAnchor(val x: Int, val top: Int, val bottom: Int) {
    fun relativeTo(origin: IntOffset) = MenuAnchor(x - origin.x, top - origin.y, bottom - origin.y)
}

private fun LayoutCoordinates.toAnchor(): MenuAnchor {
    val bounds = boundsInRoot()
    return MenuAnchor(bounds.left.roundToInt(), bounds.top.roundToInt(), bounds.bottom.roundToInt())
}

/** An open pop-up menu, with its anchor in this screen's own coordinates. */
private class OpenMenu(val title: String, val entries: List<MenuEntry>, val anchor: MenuAnchor)

/**
 * The Groups menu style. The top bar never scrolls away: the view menu (Emulation, Recomps, Android),
 * then the Favorites and collection pills, then Settings (the apps are the Android view). Under it, the Emulation and Recomps
 * views stack one carousel per console (or per recomp app, such as Peanuts Native). Each row can be
 * collapsed to its name and has its own sort order.
 *
 * Gamepad: D-pad up / down moves between consoles and left / right through a console's games. Up from
 * the first console reaches the view menu button, and A opens the menu. Y opens the console's menu
 * (collapse, sort order), and A on a collapsed console opens it again. L1 / R1 step through the
 * pills, L2 / R2 jump inside the current console.
 */
@Composable
fun GroupsScreen(
    games: List<Game>?,
    /** The view chosen in the top bar menu. Kept by the caller so it survives a visit to Settings. */
    view: LibraryView,
    onViewChange: (LibraryView) -> Unit,
    hasAccess: Boolean,
    romRoots: List<RomRoot>,
    scanning: Boolean,
    swapAB: Boolean,
    showTitles: Boolean,
    /** Square (1:1) covers instead of portrait (2:3). */
    squareArt: Boolean,
    /** Highlight colour of the selected palette (focus outlines). */
    accent: Color,
    /** The sort order from Settings, for consoles that don't have their own. */
    sortOrder: SortOrder,
    /** Sort orders picked for single consoles, by group id. */
    groupSorts: Map<String, SortOrder>,
    onGroupSort: (String, SortOrder) -> Unit,
    /** Ids of the consoles that are folded down to their name. */
    collapsedGroups: Set<String>,
    onGroupCollapsed: (String, Boolean) -> Unit,
    showHints: Boolean,
    installedEmulators: Set<String>,
    onToggleFavorite: (Game) -> Unit,
    collections: List<CollectionInfo>,
    onSetInCollection: (Game, Long, Boolean) -> Unit,
    onCreateCollection: (String, Game) -> Unit,
    onRemoveFromCollection: (Game, CollectionInfo) -> Unit,
    onSetGameEmulator: (Game, String?) -> Unit,
    onFocusedArtwork: (String?) -> Unit,
    canUninstall: (Game) -> Boolean,
    onUninstall: (Game) -> Unit,
    onLaunch: (Game) -> Unit,
    onRename: (Game, String) -> Unit,
    onMoveToApps: (Game) -> Unit,
    artwork: ArtworkActions,
    onOpenApps: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestAccess: () -> Unit,
    onPickFolder: () -> Unit,
    /** Looks through the ROM folders again (offered while Recomps is empty). */
    onRescan: () -> Unit,
    /** The Android view: the same apps and shortcuts as the Apps page, with the same menu. */
    apps: List<Game>,
    onLaunchApp: (Game) -> Unit,
    onAddToGames: (Game) -> Unit,
    onHideApp: (Game) -> Unit,
    onRemoveShortcut: (Game) -> Unit,
    /** Descriptions and videos from ScreenScraper (with an account), or null. */
    details: DetailsActions? = null,
    /** The emulator picked per platform in Settings, for "plays with" in the game info. */
    emulatorChoices: Map<String, String> = emptyMap(),
) {
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val retro = LocalRetro.current
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Game?>(null) }
    val chipListState = rememberLazyListState()

    // True while the D-pad is on the view menu button instead of the games.
    var barFocus by remember { mutableStateOf(false) }
    // Which of the top bar's buttons the D-pad is on while [barFocus]: the view menu, search or settings.
    var barItem by remember { mutableIntStateOf(BAR_VIEW) }
    // Coming up to the bar always starts at the view menu.
    LaunchedEffect(barFocus) { if (!barFocus) barItem = BAR_VIEW }

    // The search overlay: what is typed, and the highlighted result (-1 while the field has the focus).
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchSelected by remember { mutableIntStateOf(-1) }
    val searchFocus = remember { FocusRequester() }
    // A game picked with "Go to": the carousel moves to it once its view and console are showing.
    var goToGameId by remember { mutableStateOf<Long?>(null) }
    // The pop-up menu that is open (views, a console's sort order, a console's options), if any,
    // and the row the D-pad is on.
    var menu by remember { mutableStateOf<OpenMenu?>(null) }
    var menuIndex by remember { mutableIntStateOf(0) }
    // Where the controls that open menus are, so a menu opens next to its control.
    var rootOffset by remember { mutableStateOf(IntOffset.Zero) }
    var viewButtonAnchor by remember { mutableStateOf(MenuAnchor(0, 0, 0)) }
    val headerAnchors = remember { mutableMapOf<String, MenuAnchor>() }

    val all = games.orEmpty()
    // Only the games of the view that is showing: Emulation and Recomps each have their own rows and pills.
    val viewGames = remember(all, view) { all.inView(view) }
    // Favorites first (while something here is a favorite), then each collection that has games here.
    val pillIds = remember(viewGames, collections) {
        val inView = viewGames.map { it.id }.toSet()
        val favorites = if (viewGames.any { it.favorite }) listOf(FAVORITES_FILTER) else emptyList()
        favorites + collections.filter { c -> c.gameIds.any { it in inView } }.map { collectionFilter(it.id) }
    }
    val showPills = pillIds.isNotEmpty()
    val activeFilter = filter?.takeIf { it in pillIds }
    val openCollection = collections.firstOrNull { collectionFilter(it.id) == activeFilter }

    val groups = remember(viewGames, activeFilter, sortOrder, groupSorts, collections) {
        val filtered = when {
            activeFilter == null -> viewGames
            activeFilter == FAVORITES_FILTER -> viewGames.filter { it.favorite }
            else -> {
                val ids = collections.firstOrNull { collectionFilter(it.id) == activeFilter }?.gameIds.orEmpty()
                viewGames.filter { it.id in ids }
            }
        }
        groupGames(filtered, sortOrder, groupSorts)
    }
    val hasGames = groups.isNotEmpty()
    val groupsState = rememberUpdatedState(groups)

    // One console per screen, one below the other. This pager decides which console has the focus,
    // so the D-pad and a swipe always agree. A different view or pill starts on its first console.
    val rowPager = remember(view, activeFilter) { PagerState(pageCount = { groupsState.value.size }) }
    val rowPagerState = rememberUpdatedState(rowPager)
    // The console the pager shows, or is on its way to.
    val groupIndex = rowPager.targetPage.coerceIn(0, (groups.size - 1).coerceAtLeast(0))
    val currentGroup = groups.getOrNull(groupIndex)

    // One carousel per console. They live here rather than in the rows so the D-pad can move the
    // console in focus, and a console keeps its place while it is scrolled off-screen or collapsed.
    // A different pill starts every console on its first game again.
    // Remembered once and reading everything through State, so the rows and the key handler always get
    // the same, current carousel. (A reference to a local function would compare equal across
    // recompositions and could keep handing out an old one.)
    val filterState = rememberUpdatedState(activeFilter)
    val pagerFor: (String) -> PagerState = remember {
        val pagers = mutableMapOf<String, PagerState>()
        val lookup: (String) -> PagerState = { groupId ->
            pagers.getOrPut("${filterState.value}|$groupId") {
                fun gameCount() = groupsState.value.firstOrNull { it.id == groupId }?.games?.size ?: 0
                PagerState(currentPage = carouselStart(gameCount()), pageCount = { carouselPages(gameCount()) })
            }
        }
        lookup
    }
    // The selected game: the one in the middle of the console in focus. None while that console is collapsed.
    val current = currentGroup
        ?.takeIf { it.id !in collapsedGroups }
        ?.let { it.games.atPage(pagerFor(it.id).currentPage) }

    // L1 / R1 can change the pill while it is off-screen, so bring it into view.
    LaunchedEffect(activeFilter, pillIds) {
        val index = pillIds.indexOf(activeFilter)
        if (index >= 0) runCatching { chipListState.animateScrollToItem(index) }
    }

    // The Android view's grid. Its tiles take the focus themselves, like on the Apps page, so the
    // D-pad moves through them as usual; this screen only steps in at the grid's top row.
    val appsGridState = rememberLazyGridState()
    // Follows the last tile that had the focus, so the D-pad comes back to it from the menu button.
    val appFocus = remember { FocusRequester() }
    var appsFocused by remember { mutableStateOf(false) }
    var focusedAppIndex by remember { mutableIntStateOf(0) }
    val showingApps = view == LibraryView.ANDROID && apps.isNotEmpty()
    val appFocusIndex = focusedAppIndex.coerceIn(0, (apps.size - 1).coerceAtLeast(0))

    // Puts the focus back on the last focused app (the first one to begin with), once it is on screen.
    suspend fun focusFirstApp() {
        if (appsGridState.layoutInfo.visibleItemsInfo.none { it.index == appFocusIndex }) {
            runCatching { appsGridState.scrollToItem(appFocusIndex) }
        }
        repeat(5) {
            if (runCatching { appFocus.requestFocus() }.isSuccess) return
            withFrameNanos { }
        }
    }

    // The focused app is in the grid's first row, so up leaves the grid for the menu button.
    fun onFirstAppRow(): Boolean =
        appsGridState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == focusedAppIndex }?.row == 0

    // Keep keyboard / gamepad focus on the screen so the D-pad works without touching anything. The
    // Android view puts it on its first app instead.
    LaunchedEffect(editing, view, searchOpen) {
        if (editing != null) return@LaunchedEffect
        if (searchOpen) {
            // The field is there once the search has started sliding in.
            repeat(5) {
                if (runCatching { searchFocus.requestFocus() }.isSuccess) return@LaunchedEffect
                withFrameNanos { }
            }
            return@LaunchedEffect
        }
        if (showingApps && !barFocus) focusFirstApp() else runCatching { focus.requestFocus() }
    }

    // Everything the search looks through: every game in the games view and every app.
    val searchIndex = remember(all, apps) { (all + apps).distinctBy { it.id }.map(::SearchEntry) }
    val recentGames = remember(all, apps) {
        (all + apps).distinctBy { it.id }.filter { it.lastPlayed > 0 }.sortedByDescending { it.lastPlayed }.take(8)
    }
    val searchResults = remember(searchQuery, searchIndex, recentGames) {
        if (searchForm(searchQuery).isEmpty()) recentGames else searchGames(searchIndex, searchQuery)
    }

    // "Go to" a search result: once its view's consoles are showing, move to its console and to it.
    LaunchedEffect(goToGameId, groups, rowPager) {
        val id = goToGameId ?: return@LaunchedEffect
        val index = groups.indexOfFirst { group -> group.games.any { it.id == id } }
        // The view it is in may still be switching over; this runs again when its consoles arrive.
        if (index < 0) return@LaunchedEffect
        val group = groups[index]
        if (group.id in collapsedGroups) onGroupCollapsed(group.id, false)
        // A new view's pager is laid out first.
        withFrameNanos { }
        withFrameNanos { }
        rowPager.scrollToPage(index)
        val pager = pagerFor(group.id)
        val gameIndex = group.games.indexOfFirst { it.id == id }.coerceAtLeast(0)
        pager.scrollToPage(pageOfIndex(pager.currentPage, group.games.size, gameIndex))
        goToGameId = null
    }

    // ScreenScraper: once the selected game has stayed in focus for a moment, its description types
    // out in the bottom box and its video starts in a TV over the carousel. Moving on drops both at
    // once; a lookup that was running still finishes (and is saved) in the background.
    var detailsResult by remember { mutableStateOf<DetailsResult?>(null) }
    var detailsWaiting by remember { mutableStateOf(false) }
    var video by remember { mutableStateOf<File?>(null) }
    LaunchedEffect(current?.id, details, retro) {
        detailsResult = null
        detailsWaiting = false
        video = null
        val game = current ?: return@LaunchedEffect
        // The bottom box and the TV are the Retro theme's; Modern only shows details in the game info.
        val actions = details?.takeIf { retro } ?: return@LaunchedEffect
        delay(DETAILS_DELAY_MS)
        detailsWaiting = true
        val result = actions.details(game)
        detailsResult = result
        detailsWaiting = false
        val found = result.details?.takeIf { it.found } ?: return@LaunchedEffect
        video = actions.video(game, found)
    }
    // The game info overlay, opened by holding a game: which game, and how far its description is scrolled.
    var infoGameId by remember { mutableStateOf<Long?>(null) }
    val infoGame = infoGameId?.let { id -> all.firstOrNull { it.id == id } }
    val infoScroll = remember(infoGameId) { ScrollState(0) }
    // Holding the confirm button: a short press plays, a long one opens the game info instead.
    val hold = remember { HeldButton() }

    // The TV only shows while the carousel stands still and a console has the focus (and not under
    // the game info, which plays the video itself).
    val carouselMoving = rowPager.isScrollInProgress ||
        (currentGroup?.let { pagerFor(it.id).isScrollInProgress } == true)
    val tvVideo = video.takeIf { !carouselMoving && !barFocus && infoGame == null && !searchOpen }

    // The blurred artwork background follows the selected game.
    val focusedArt = current?.let { it.heroUri ?: it.artworkUri }
    LaunchedEffect(focusedArt, view) {
        if (focusedArt != null) onFocusedArtwork(focusedArt)
    }

    // B / back: close a menu first, then step from the menu button back down to the games (or apps).
    BackHandler(enabled = barFocus && (hasGames || showingApps)) {
        barFocus = false
        if (showingApps && !appsFocused) scope.launch { focusFirstApp() }
    }
    BackHandler(enabled = menu != null) { menu = null }
    BackHandler(enabled = infoGame != null) { infoGameId = null }
    BackHandler(enabled = searchOpen) { searchOpen = false }

    // L2 / R2 badge, as in the other menu styles.
    var jumpLabel by remember { mutableStateOf<String?>(null) }
    var jumpPings by remember { mutableIntStateOf(0) }
    LaunchedEffect(jumpPings) {
        if (jumpPings > 0) {
            delay(900)
            jumpLabel = null
        }
    }

    // Read through State, so the reference handed to the rows never holds an old pager or list.
    fun focusGroup(group: GameGroup) {
        barFocus = false
        val pager = rowPagerState.value
        val index = groupsState.value.indexOfFirst { it.id == group.id }
        if (index >= 0 && index != pager.targetPage) scope.launch { pager.animateScrollToPage(index) }
    }

    // Up / down: the console above or below, counting from where the pager is heading so quick
    // presses add up.
    fun moveRow(delta: Int) {
        val pager = rowPagerState.value
        val target = (pager.targetPage + delta).coerceIn(0, (groupsState.value.size - 1).coerceAtLeast(0))
        scope.launch { pager.animateScrollToPage(target) }
    }

    // Left / right: slide the console's carousel one game, counting from where it is heading so
    // quick presses add up.
    fun move(group: GameGroup, delta: Int) {
        val pager = pagerFor(group.id)
        val target = (pager.targetPage + delta).coerceIn(0, (carouselPages(group.games.size) - 1).coerceAtLeast(0))
        scope.launch { pager.animateScrollToPage(target) }
    }

    fun showMenu(title: String, entries: List<MenuEntry>, anchor: MenuAnchor, highlighted: Int) {
        menuIndex = highlighted.coerceIn(0, entries.lastIndex)
        menu = OpenMenu(title, entries, anchor.relativeTo(rootOffset))
    }

    fun choose(entry: MenuEntry) {
        menu = null
        entry.onPick()
    }

    fun pick(choice: LibraryView) {
        onViewChange(choice)
        // With no apps there is nothing to move through, so the D-pad stays on the menu button.
        barFocus = choice == LibraryView.ANDROID && apps.isEmpty()
    }

    fun openSearch() {
        menu = null
        searchQuery = ""
        searchSelected = -1
        searchOpen = true
    }

    // Plays a result: games with the launch animation, apps from the Android view straight away.
    fun playFromSearch(game: Game) {
        searchOpen = false
        if (game.inGames) onLaunch(game) else onLaunchApp(game)
    }

    // Shows a result where it lives: its view, its console, and the carousel on it.
    fun goToFromSearch(game: Game) {
        searchOpen = false
        barFocus = false
        if (!game.inGames) {
            focusedAppIndex = apps.sortedBy { it.title.lowercase() }.indexOfFirst { it.id == game.id }.coerceAtLeast(0)
            onViewChange(LibraryView.ANDROID)
            return
        }
        filter = null
        val target = if (game.isRecomp()) LibraryView.RECOMPS else LibraryView.EMULATION
        if (view != target) onViewChange(target)
        goToGameId = game.id
    }

    fun openViewMenu() = showMenu(
        "View",
        LibraryView.entries.map { option -> MenuEntry(option.label, option == view) { pick(option) } },
        viewButtonAnchor,
        view.ordinal,
    )

    fun setSort(group: GameGroup, order: SortOrder) {
        if (order == group.sort) return
        onGroupSort(group.id, order)
        // In a new order the console starts on its first game again.
        val pager = pagerFor(group.id)
        scope.launch { pager.scrollToPage(pageOfIndex(pager.targetPage, group.games.size, 0)) }
    }

    fun openSortMenu(group: GameGroup, anchor: MenuAnchor) = showMenu(
        "Sort",
        SortOrder.entries.map { order -> MenuEntry(order.label, order == group.sort) { setSort(group, order) } },
        anchor,
        SortOrder.entries.indexOf(group.sort),
    )

    // Y: everything the console's header offers, for the gamepad. [collapsed] is passed in by the
    // caller, who has just read it, so the menu never acts on an old value.
    fun openConsoleMenu(group: GameGroup, collapsed: Boolean) {
        val entries = listOf(MenuEntry(if (collapsed) "Expand" else "Collapse", false) { onGroupCollapsed(group.id, !collapsed) }) +
            SortOrder.entries.map { order -> MenuEntry("Sort: ${order.label}", order == group.sort) { setSort(group, order) } }
        showMenu(group.title, entries, headerAnchors[group.id] ?: viewButtonAnchor, 0)
    }

    fun cycleFilter(step: Int) {
        if (!showPills) return
        val options = listOf<String?>(null) + pillIds
        val index = options.indexOf(activeFilter)
        filter = options[(index + step + options.size) % options.size]
    }

    fun jump(direction: Int) {
        val group = currentGroup ?: return
        val list = group.games
        if (list.isEmpty()) return
        val pager = pagerFor(group.id)
        val index = pager.targetPage.mod(list.size)
        val alphabetical = group.sort == SortOrder.ALPHABETICAL
        val target = if (alphabetical) letterJumpTarget(list, index, direction)
        else (index + direction * 10).coerceIn(0, list.lastIndex)
        scope.launch { pager.scrollToPage(pageOfIndex(pager.targetPage, list.size, target)) }
        jumpLabel = if (alphabetical) letterOf(list[target]).toString() else "${target + 1} / ${list.size}"
        jumpPings++
    }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { coordinates ->
                val position = coordinates.positionInRoot()
                rootOffset = IntOffset(position.x.roundToInt(), position.y.roundToInt())
            }
            .focusRequester(focus)
            .onPreviewKeyEvent { event ->
                if (editing != null) return@onPreviewKeyEvent false
                val confirm = if (swapAB) Key.ButtonB else Key.ButtonA
                val back = if (swapAB) Key.ButtonA else Key.ButtonB
                val confirmKeys = setOf(confirm, Key.DirectionCenter, Key.Enter, Key.NumPadEnter)

                // Letting go of a held confirm button: a short press plays the game it went down on.
                if (event.type == KeyEventType.KeyUp && event.key in confirmKeys && hold.game != null) {
                    val game = hold.game
                    val fired = hold.fired
                    hold.reset()
                    if (!fired && game != null) onLaunch(game)
                    return@onPreviewKeyEvent true
                }
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                // Held down, the button repeats; only the first press counts.
                if (event.key in confirmKeys && event.nativeKeyEvent.repeatCount > 0) return@onPreviewKeyEvent true
                // Another button while it is held: neither play nor open the info.
                if (event.key !in confirmKeys && hold.game != null) hold.reset()

                // The search: typing goes to the field; down / up move through the results (the keyboard
                // goes away while they have the focus), A plays, X goes to the game, B closes (BackHandler).
                if (searchOpen) {
                    val results = searchResults
                    val inField = searchSelected < 0
                    fun toResults() {
                        if (results.isEmpty()) return
                        searchSelected = 0
                        runCatching { focus.requestFocus() }
                    }
                    return@onPreviewKeyEvent when (event.key) {
                        Key.DirectionDown -> {
                            if (inField) toResults() else searchSelected = (searchSelected + 1).coerceAtMost(results.lastIndex)
                            true
                        }
                        Key.DirectionUp -> {
                            if (searchSelected > 0) {
                                searchSelected--
                            } else if (searchSelected == 0) {
                                searchSelected = -1
                                runCatching { searchFocus.requestFocus() }
                            }
                            true
                        }
                        in confirmKeys -> {
                            if (inField) toResults() else results.getOrNull(searchSelected)?.let(::playFromSearch)
                            true
                        }
                        Key.ButtonX -> { if (!inField) results.getOrNull(searchSelected)?.let(::goToFromSearch); true }
                        back, Key.Back, Key.Escape -> false
                        // In the field the cursor moves; in the list there is nowhere to go sideways.
                        Key.DirectionLeft, Key.DirectionRight -> !inField
                        Key.ButtonY, Key.ButtonL1, Key.ButtonR1, Key.ButtonL2, Key.ButtonR2, Key.ButtonStart, Key.ButtonSelect -> true
                        else -> false
                    }
                }

                // The game info: A plays, X edits, Y favorites, up / down scroll, B closes (BackHandler).
                val info = infoGame
                if (info != null) {
                    return@onPreviewKeyEvent when (event.key) {
                        in confirmKeys -> { infoGameId = null; onLaunch(info); true }
                        Key.ButtonX -> { infoGameId = null; editing = info; true }
                        Key.ButtonY -> { onToggleFavorite(info); true }
                        Key.DirectionUp -> { scope.launch { infoScroll.animateScrollBy(-160f) }; true }
                        Key.DirectionDown -> { scope.launch { infoScroll.animateScrollBy(160f) }; true }
                        back, Key.Back, Key.Escape -> false
                        else -> true
                    }
                }

                val open = menu
                if (open != null) {
                    return@onPreviewKeyEvent when (event.key) {
                        Key.DirectionUp -> { menuIndex = (menuIndex - 1).coerceAtLeast(0); true }
                        Key.DirectionDown -> { menuIndex = (menuIndex + 1).coerceAtMost(open.entries.lastIndex); true }
                        confirm, Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { choose(open.entries[menuIndex]); true }
                        // Back closes the menu (BackHandler above). Every other button is ignored meanwhile.
                        back, Key.Back, Key.Escape -> false
                        else -> true
                    }
                }

                when (event.key) {
                    Key.ButtonStart, Key.Menu -> { onOpenSettings(); return@onPreviewKeyEvent true }
                    Key.ButtonSelect -> { onOpenApps(); return@onPreviewKeyEvent true }
                    Key.ButtonL1 -> { cycleFilter(-1); return@onPreviewKeyEvent true }
                    Key.ButtonR1 -> { cycleFilter(1); return@onPreviewKeyEvent true }
                }

                if (barFocus) {
                    return@onPreviewKeyEvent when (event.key) {
                        confirm, Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            when (barItem) {
                                BAR_SEARCH -> openSearch()
                                BAR_SETTINGS -> onOpenSettings()
                                else -> openViewMenu()
                            }
                            true
                        }
                        // Along the top bar: the view menu, search, settings.
                        Key.DirectionRight -> { barItem = (barItem + 1).coerceAtMost(BAR_SETTINGS); true }
                        Key.DirectionLeft -> { barItem = (barItem - 1).coerceAtLeast(BAR_VIEW); true }
                        Key.DirectionDown -> {
                            barFocus = false
                            when {
                                // Back onto the app that had the focus, or the first one.
                                showingApps -> { if (!appsFocused) scope.launch { focusFirstApp() }; true }
                                // Without games, let Compose move focus on to whatever button the page shows.
                                else -> hasGames
                            }
                        }
                        // X / Y would open the menu of the app that still holds the focus underneath.
                        Key.DirectionUp, Key.ButtonX, Key.ButtonY -> true
                        else -> false
                    }
                }

                // The Android view: the tiles handle A and X / Y themselves and Compose moves the focus
                // between them. Up from the first row goes to the menu button.
                if (showingApps) {
                    return@onPreviewKeyEvent when (event.key) {
                        Key.DirectionUp -> when {
                            !appsFocused -> { scope.launch { focusFirstApp() }; true }
                            onFirstAppRow() -> {
                                barFocus = true
                                // Off the tile, so only the menu button looks selected.
                                runCatching { focus.requestFocus() }
                                true
                            }
                            else -> false
                        }
                        Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight ->
                            if (!appsFocused) { scope.launch { focusFirstApp() }; true } else false
                        else -> false
                    }
                }

                if (!hasGames) {
                    if (event.key == Key.DirectionUp) {
                        barFocus = true
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }

                val group = currentGroup ?: return@onPreviewKeyEvent false
                val collapsed = group.id in collapsedGroups
                when (event.key) {
                    Key.DirectionLeft -> { if (!collapsed) move(group, -1); true }
                    Key.DirectionRight -> { if (!collapsed) move(group, 1); true }
                    Key.DirectionUp -> {
                        if (groupIndex == 0) barFocus = true else moveRow(-1)
                        true
                    }
                    Key.DirectionDown -> { moveRow(1); true }
                    Key.ButtonL2 -> { if (!collapsed) jump(-1); true }
                    Key.ButtonR2 -> { if (!collapsed) jump(1); true }
                    Key.ButtonX -> { current?.let { editing = it }; true }
                    Key.ButtonY -> { openConsoleMenu(group, collapsed); true }
                    confirm, Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        // A on a collapsed console opens it. On a game it waits: let go quickly and the
                        // game starts (see the KeyUp above), hold it and the game info opens.
                        val game = current
                        if (collapsed || game == null) {
                            if (collapsed) onGroupCollapsed(group.id, false)
                        } else {
                            hold.reset()
                            hold.game = game
                            hold.job = scope.launch {
                                delay(HOLD_MS)
                                hold.fired = true
                                infoGameId = game.id
                            }
                        }
                        true
                    }
                    else -> false
                }
            }
            .focusable(),
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // The top bar sits outside the scrolling list, so it always stays in place.
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ViewMenuButton(
                    view = view,
                    focused = barFocus && barItem == BAR_VIEW && menu == null && !searchOpen,
                    accent = accent,
                    onClick = { if (menu != null) menu = null else openViewMenu() },
                    modifier = Modifier.onGloballyPositioned { viewButtonAnchor = it.toAnchor() },
                )
                Box(Modifier.weight(1f).padding(start = 12.dp)) {
                    if (showPills) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (showHints) {
                                Hint(listOf("L1", "R1"), null)
                                Spacer(Modifier.width(12.dp))
                            }
                            LazyRow(
                                state = chipListState,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                items(pillIds, key = { it }) { id ->
                                    if (retro) RetroButton(
                                        onClick = { filter = if (activeFilter == id) null else id },
                                        selected = activeFilter == id,
                                    ) { color ->
                                        PixelIcon(
                                            if (id == FAVORITES_FILTER) PixelIcons.Heart else PixelIcons.List,
                                            if (id == FAVORITES_FILTER && activeFilter != id) RetroTheme.Tomato else color,
                                            Modifier.size(width = 14.dp, height = 12.dp),
                                        )
                                        Text(
                                            filterLabel(id, collections),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = color,
                                            maxLines = 1,
                                            modifier = Modifier.padding(start = 8.dp),
                                        )
                                    } else FilterChip(
                                        selected = activeFilter == id,
                                        // Tapping the selected pill again shows everything.
                                        onClick = { filter = if (activeFilter == id) null else id },
                                        label = { Text(filterLabel(id, collections), maxLines = 1) },
                                        leadingIcon = {
                                            Icon(
                                                if (id == FAVORITES_FILTER) Icons.Default.Star else Icons.AutoMirrored.Filled.List,
                                                contentDescription = null,
                                                modifier = Modifier.size(FilterChipDefaults.IconSize),
                                            )
                                        },
                                        shape = CircleShape,
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.75f),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
                if (scanning) {
                    if (retro) RetroLoader() else CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                // No Apps button here: the Android view in the menu shows the apps. The D-pad reaches
                // these two from the view menu button, with right.
                val searchFocused = barFocus && barItem == BAR_SEARCH && menu == null && !searchOpen
                val settingsFocused = barFocus && barItem == BAR_SETTINGS && menu == null && !searchOpen
                if (retro) {
                    RetroButton(onClick = ::openSearch, modifier = Modifier.padding(end = 12.dp), focused = searchFocused) { color ->
                        PixelIcon(PixelIcons.Magnifier, color, Modifier.size(22.dp))
                    }
                    RetroButton(onClick = onOpenSettings, modifier = Modifier.padding(end = 12.dp), focused = settingsFocused) { color ->
                        PixelIcon(PixelIcons.Gear, color, Modifier.size(22.dp))
                    }
                } else {
                    IconButton(
                        onClick = ::openSearch,
                        modifier = Modifier.border(3.dp, if (searchFocused) accent else Color.Transparent, CircleShape),
                    ) {
                        Icon(Icons.Default.Search, contentDescription = "Search")
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.border(3.dp, if (settingsFocused) accent else Color.Transparent, CircleShape),
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    // The same apps, grid and menu as the Apps page, under a title like the consoles' names.
                    view == LibraryView.ANDROID -> Column(Modifier.fillMaxSize()) {
                        Box(
                            Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 16.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                if (retro) "APPS" else "Apps",
                                style = groupTitleStyle(),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        AppsGrid(
                            apps = apps,
                            swapAB = swapAB,
                            onLaunch = onLaunchApp,
                            onAddToGames = onAddToGames,
                            onHide = onHideApp,
                            canUninstall = canUninstall,
                            onUninstall = onUninstall,
                            onRemoveShortcut = onRemoveShortcut,
                            focusTarget = appFocus,
                            focusTargetIndex = appFocusIndex,
                            state = appsGridState,
                            onTileFocused = { focusedAppIndex = it },
                            modifier = Modifier
                                .fillMaxSize()
                                .onFocusChanged { appsFocused = it.hasFocus }
                                .focusGroup(),
                        )
                    }
                    games == null -> Unit
                    // Recomps are found in the ROM folders too, so without those there is nothing to look in.
                    groups.isEmpty() && (view == LibraryView.EMULATION || !hasAccess || romRoots.isEmpty()) -> EmptyState(
                        hasAccess = hasAccess,
                        romRoots = romRoots,
                        onRequestAccess = onRequestAccess,
                        onPickFolder = onPickFolder,
                        onOpenSettings = onOpenSettings,
                    )
                    groups.isEmpty() -> ComingLater(
                        title = "No recomps yet",
                        body = "Ports you install with Recompa show up here by themselves. For Peanuts Native, open its " +
                            "Settings › Library › Add folder › Frontend and pick ${romRoots.first().path}/peanutsnative. " +
                            "For Banana Native, put your .nup files in ${romRoots.first().path}/banananative.",
                        button = "Look for games again",
                        onClick = onRescan,
                    )
                    else -> GroupList(
                            groups = groups,
                            rowPager = rowPager,
                            focusedIndex = groupIndex,
                            pagerFor = pagerFor,
                            collapsedGroups = collapsedGroups,
                            active = !barFocus,
                            showTitles = showTitles,
                            square = squareArt,
                            accent = accent,
                            onFocus = ::focusGroup,
                            onSetCollapsed = { group, collapsed -> onGroupCollapsed(group.id, collapsed) },
                            onSortClick = ::openSortMenu,
                            onHeaderPlaced = { id, anchor -> headerAnchors[id] = anchor },
                            onLaunch = onLaunch,
                            onHold = { infoGameId = it.id },
                            tvVideo = tvVideo,
                            modifier = Modifier.fillMaxSize(),
                        )
                }
            }

            // The bottom bar, fixed like the top one: the console in focus and its selected game.
            val shownGroup = currentGroup
            if (view != LibraryView.ANDROID && shownGroup != null) {
                GameInfoBar(
                    console = shownGroup.title,
                    title = current?.title ?: "${shownGroup.games.size} games hidden",
                    withDetails = details != null,
                    detailsResult = detailsResult,
                    detailsWaiting = detailsWaiting,
                )
            }

            if (showHints) HintBar(swapAB = swapAB, consoleMenu = hasGames)
        }

        if (retro) jumpLabel?.let { label ->
            Box(
                Modifier
                    .align(Alignment.Center)
                    .pixelPanel(fill = RetroTheme.Marigold, outline = Color(0xFFD98B14), unit = 4.dp, light = Color(0xFFF8C463), dark = Color(0xFFE0931C))
                    .padding(horizontal = 32.dp, vertical = 16.dp),
            ) {
                Text(label, style = MaterialTheme.typography.displayMedium, color = RetroTheme.Ink)
            }
        } else jumpLabel?.let { label ->
            Surface(
                modifier = Modifier.align(Alignment.Center),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shadowElevation = 6.dp,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.displayMedium,
                    modifier = Modifier.padding(horizontal = 36.dp, vertical = 16.dp),
                )
            }
        }

        infoGame?.let { game ->
            GameInfoOverlay(
                game = game,
                playsWith = playsWith(game, emulatorChoices, installedEmulators),
                collectionNames = collections.filter { game.id in it.gameIds }.map { it.name },
                details = details,
                scroll = infoScroll,
                swapAB = swapAB,
                onClose = { infoGameId = null },
                onPlay = { infoGameId = null; onLaunch(game) },
                onEdit = { infoGameId = null; editing = game },
                onToggleFavorite = { onToggleFavorite(game) },
            )
        }

        SearchOverlay(
            visible = searchOpen,
            query = searchQuery,
            onQueryChange = {
                searchQuery = it
                searchSelected = -1
            },
            results = searchResults,
            showingRecent = searchForm(searchQuery).isEmpty(),
            selected = searchSelected,
            fieldFocus = searchFocus,
            swapAB = swapAB,
            onSubmit = {
                if (searchResults.isNotEmpty()) {
                    searchSelected = 0
                    runCatching { focus.requestFocus() }
                }
            },
            onPlay = ::playFromSearch,
            onGoTo = ::goToFromSearch,
            onClose = { searchOpen = false },
        )

        menu?.let { open ->
            // A tap anywhere outside the menu closes it, and doesn't reach the games underneath.
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { menu = null } })
            PopupMenu(
                title = open.title,
                onClose = { menu = null },
                entries = open.entries,
                highlighted = menuIndex,
                onPick = ::choose,
                modifier = Modifier.anchoredTo(open.anchor),
            )
        }
    }

    editing?.let { game ->
        EditGameDialog(
            game = game,
            artwork = artwork,
            onSave = { onRename(game, it) },
            onMoveToApps = if (game.kind != GameKind.ROM) ({ onMoveToApps(game) }) else null,
            onUninstall = if (canUninstall(game)) ({ onUninstall(game) }) else null,
            favorite = game.favorite,
            onToggleFavorite = { onToggleFavorite(game) },
            collections = collections,
            openCollection = openCollection,
            onRemoveFromOpenCollection = { openCollection?.let { onRemoveFromCollection(game, it) } },
            onSetInCollection = { id, inCollection -> onSetInCollection(game, id, inCollection) },
            onCreateCollection = { onCreateCollection(it, game) },
            emulatorOptions = if (game.kind == GameKind.ROM) Platforms.byId(game.platformId)?.let { Emulators.candidates(it) } else null,
            emulatorId = game.emulatorId,
            installedEmulators = installedEmulators,
            onSetEmulator = { onSetGameEmulator(game, it) },
            onDismiss = { editing = null },
        )
    }
}

/**
 * Places a pop-up menu under its control, or above it when there isn't room below, and keeps it
 * inside the screen sideways.
 */
private fun Modifier.anchoredTo(anchor: MenuAnchor): Modifier = layout { measurable, constraints ->
    val menu = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    val gap = 6.dp.roundToPx()
    layout(constraints.maxWidth, constraints.maxHeight) {
        val x = anchor.x.coerceIn(0, (constraints.maxWidth - menu.width).coerceAtLeast(0))
        val below = anchor.bottom + gap
        val y = if (below + menu.height <= constraints.maxHeight) below
        else (anchor.top - gap - menu.height).coerceAtLeast(0)
        menu.place(x, y)
    }
}

/**
 * The bar along the bottom: the console's name in a pill like the view menu button, then the title
 * of the game in focus.
 */
@Composable
private fun GameInfoBar(
    console: String,
    title: String,
    modifier: Modifier = Modifier,
    /** Retro with ScreenScraper: the box is taller and has room for the game's facts and description. */
    withDetails: Boolean = false,
    detailsResult: DetailsResult? = null,
    /** The lookup is running: a blinking cursor waits where the description will be. */
    detailsWaiting: Boolean = false,
) {
    if (LocalRetro.current) {
        // Retro: a text box from an old RPG, the console in a marigold tag and the title after it.
        Column(
            modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 20.dp, top = 8.dp, bottom = 10.dp)
                .height(if (withDetails) 124.dp else 52.dp)
                .pixelPanel(
                    fill = RetroTheme.Paper.copy(alpha = 0.95f),
                    outline = RetroTheme.Khaki,
                    unit = 3.dp,
                    light = Color.White,
                    dark = Color(0xFFEFE2AE),
                )
                .padding(horizontal = 6.dp),
        ) {
            val found = detailsResult?.details?.takeIf { it.found }
            Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                RetroTag(Modifier.height(32.dp)) {
                    Text(console.uppercase(), style = RetroTheme.label(12), color = RetroTheme.Ink, maxLines = 1)
                }
                PixelIcon(PixelIcons.ArrowRight, RetroTheme.Tomato, Modifier.padding(start = 14.dp).size(width = 8.dp, height = 14.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 21.sp),
                    color = RetroTheme.Deep,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 10.dp).weight(1f),
                )
                val facts = found?.facts().orEmpty()
                if (facts.isNotEmpty()) {
                    Text(
                        facts,
                        style = MaterialTheme.typography.labelLarge,
                        color = RetroTheme.DeepSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 16.dp, end = 4.dp).widthIn(max = 420.dp),
                    )
                }
            }
            if (withDetails) {
                val style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 24.sp)
                val textModifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 6.dp)
                val description = found?.description
                when {
                    description != null -> key(description) {
                        RetroTypedText(description, style = style, color = RetroTheme.Deep, modifier = textModifier)
                    }
                    detailsWaiting -> RetroTypedText("", style = style, color = RetroTheme.Deep, modifier = textModifier)
                    detailsResult == null -> Unit
                    found != null -> Text("No description on ScreenScraper yet.", style = style, color = RetroTheme.DeepSoft, modifier = textModifier)
                    detailsResult.error != null -> Text(detailsResult.error, style = style, color = RetroTheme.DeepSoft, maxLines = 2, modifier = textModifier)
                    detailsResult.details?.found == false -> Text("ScreenScraper doesn't know this game.", style = style, color = RetroTheme.DeepSoft, modifier = textModifier)
                }
            }
        }
        return
    }
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
            Box(Modifier.height(40.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                Text(console, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            }
        }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp),
        )
    }
}

/** The button at the top left: a menu icon and the name of the view that is showing. */
@Composable
private fun ViewMenuButton(
    view: LibraryView,
    /** The D-pad is on it: drawn with an outline in the accent colour. */
    focused: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (LocalRetro.current) {
        // Marigold with the moving brackets while the D-pad is on it.
        RetroButton(onClick = onClick, modifier = modifier, selected = focused, focused = focused) { color ->
            PixelIcon(PixelIcons.Menu, color, Modifier.size(width = 21.dp, height = 15.dp))
            Text(
                view.label.uppercase(),
                style = RetroTheme.label(12),
                color = color,
                maxLines = 1,
                modifier = Modifier.padding(start = 12.dp, end = 10.dp),
            )
            PixelIcon(PixelIcons.ArrowDown, color, Modifier.size(width = 14.dp, height = 8.dp))
        }
        return
    }
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        border = if (focused) BorderStroke(3.dp, accent) else null,
    ) {
        Row(
            Modifier.height(40.dp).padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Menu, contentDescription = "Choose a view")
            Text(
                view.label,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                modifier = Modifier.padding(start = 8.dp),
            )
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
    }
}

/** A small menu drawn inside the screen. [highlighted] is the row the D-pad is on; checked rows get a tick. */
@Composable
private fun PopupMenu(
    /** Shown in the window's title bar in the Retro theme. */
    title: String,
    onClose: () -> Unit,
    entries: List<MenuEntry>,
    highlighted: Int,
    onPick: (MenuEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (LocalRetro.current) {
        RetroMenuWindow(title, onClose, entries, highlighted, onPick, modifier)
        return
    }
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
    ) {
        // As wide as the longest row, so every row's highlight has the same width.
        Column(Modifier.widthIn(min = 220.dp).width(IntrinsicSize.Max).padding(vertical = 8.dp)) {
            entries.forEachIndexed { index, entry ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (index == highlighted) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                        .clickable { onPick(entry) }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(entry.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, modifier = Modifier.weight(1f))
                    // Room for the tick is kept on every row, so the menu doesn't change width.
                    Box(Modifier.padding(start = 16.dp).size(24.dp)) {
                        if (entry.checked) {
                            Icon(Icons.Default.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

/**
 * The Retro theme's pop-up menu: a window from an old OS, with a teal title bar and its "- + x"
 * buttons (x closes it), a marigold row with a blinking arrow where the D-pad is, and pixel ticks.
 */
@Composable
private fun RetroMenuWindow(
    title: String,
    onClose: () -> Unit,
    entries: List<MenuEntry>,
    highlighted: Int,
    onPick: (MenuEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val blink = rememberBlink()
    Column(
        modifier
            .widthIn(min = 300.dp)
            .width(IntrinsicSize.Max)
            .pixelPanel(fill = RetroTheme.Paper, outline = RetroTheme.Khaki, unit = 3.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().height(40.dp).background(RetroTheme.Teal).padding(start = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title.uppercase(), style = RetroTheme.label(12), color = RetroTheme.Ink, maxLines = 1, modifier = Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(start = 16.dp)) {
                listOf(PixelIcons.Minus, PixelIcons.Plus, PixelIcons.Cross).forEach { glyph ->
                    Box(
                        Modifier
                            .size(28.dp)
                            .pixelPanel(
                                fill = RetroTheme.Paper,
                                outline = Color(0xFF1E8C77),
                                shadow = null,
                                unit = 2.dp,
                                light = Color.White,
                                dark = Color(0xFFEFE2AE),
                            )
                            .then(if (glyph === PixelIcons.Cross) Modifier.clickable(onClick = onClose) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        PixelIcon(glyph, RetroTheme.Deep, Modifier.size(10.dp))
                    }
                }
            }
        }
        // The line under the title bar.
        Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0xFF1E8C77)))
        Column(Modifier.padding(6.dp)) {
            entries.forEachIndexed { index, entry ->
                val on = index == highlighted
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(if (on) RetroTheme.Marigold else Color.Transparent)
                        .clickable { onPick(entry) }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Room for the arrow on every row, so the labels line up.
                    Box(Modifier.size(width = 14.dp, height = 20.dp), contentAlignment = Alignment.Center) {
                        if (on && blink) PixelIcon(PixelIcons.ArrowRight, RetroTheme.Ink, Modifier.size(width = 8.dp, height = 14.dp))
                    }
                    Text(
                        entry.label,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 19.sp),
                        color = if (on) RetroTheme.Ink else RetroTheme.Deep,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 8.dp).weight(1f),
                    )
                    Box(Modifier.padding(start = 16.dp).size(width = 21.dp, height = 18.dp), contentAlignment = Alignment.Center) {
                        if (entry.checked) {
                            PixelIcon(PixelIcons.Check, if (on) RetroTheme.Ink else RetroTheme.Teal, Modifier.size(width = 21.dp, height = 18.dp))
                        }
                    }
                }
            }
        }
    }
}

/** Console names: Press Start 2P in capitals in the Retro theme, the usual title style otherwise. */
@Composable
private fun groupTitleStyle(): TextStyle =
    if (LocalRetro.current) RetroTheme.label(16) else MaterialTheme.typography.titleMedium

/** Placeholder for the views that aren't built yet. */
@Composable
private fun ComingLater(title: String, body: String, button: String? = null, onClick: () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(
            body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp),
        )
        if (button != null) {
            Button(onClick = onClick, modifier = Modifier.padding(top = 24.dp)) { Text(button) }
        }
    }
}

/**
 * The consoles one per screen, one below the other: each page has the console's header (name, sort
 * order) and its games in a carousel as large as the page allows. Up / down or a swipe moves a whole
 * page, so only one console shows at a time.
 */
@Composable
private fun GroupList(
    groups: List<GameGroup>,
    /** One page per console; it decides which console is showing. */
    rowPager: PagerState,
    /** The console that has the focus (the one the pager shows or is heading to). */
    focusedIndex: Int,
    pagerFor: (String) -> PagerState,
    collapsedGroups: Set<String>,
    /** False while the D-pad is on the menu button: then no console looks focused. */
    active: Boolean,
    showTitles: Boolean,
    square: Boolean,
    accent: Color,
    onFocus: (GameGroup) -> Unit,
    /** Collapses (true) or expands (false) a console. The header says which, from what it shows. */
    onSetCollapsed: (GameGroup, Boolean) -> Unit,
    onSortClick: (GameGroup, MenuAnchor) -> Unit,
    /** Reports where each console's header is, so its menu can open there. */
    onHeaderPlaced: (String, MenuAnchor) -> Unit,
    onLaunch: (Game) -> Unit,
    /** Holding a game (a long press) opens its info. */
    onHold: (Game) -> Unit,
    /** The video of the selected game, played in a TV over the console in focus. Null for none. */
    tvVideo: File? = null,
    modifier: Modifier = Modifier,
) {
    // Read through a State so the pager always sees the current list.
    val groupsNow = rememberUpdatedState(groups)

    // Everything is measured here: maxWidth / maxHeight can't be read inside the nested lambdas below.
    BoxWithConstraints(modifier) {
        val margin = 16.dp
        val headerHeight = 44.dp
        val titleSpace = if (showTitles) 30.dp else 0.dp
        // Room above and below the carousel, so the covers' shadows and the pager's edge breathe.
        val gaps = 32.dp
        // The whole page is the console's: the covers take what the header and title leave.
        val coverHeight = (maxHeight - headerHeight - titleSpace - gaps).coerceAtLeast(96.dp)
        val coverWidth = if (square) coverHeight else coverHeight * (2f / 3f)
        // The selected game is in the middle of the screen, as in the carousel menu style.
        val sidePadding = ((maxWidth - coverWidth) / 2).coerceAtLeast(0.dp)

        VerticalPager(
            state = rowPager,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
            key = { groupsNow.value.getOrNull(it)?.id ?: it.toString() },
        ) { index ->
            val group = groupsNow.value.getOrNull(index) ?: return@VerticalPager
            val focused = active && index == focusedIndex
            val collapsed = group.id in collapsedGroups
            Column(Modifier.fillMaxSize()) {
                GroupHeader(
                    group = group,
                    collapsed = collapsed,
                    focused = focused,
                    accent = accent,
                    onToggle = { onSetCollapsed(group, !collapsed) },
                    onSortClick = { anchor -> onSortClick(group, anchor) },
                    onPlaced = { anchor -> onHeaderPlaced(group.id, anchor) },
                    // The chevron lines up with the first cover.
                    modifier = Modifier.fillMaxWidth().height(headerHeight).padding(start = margin - 4.dp, end = margin),
                )
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    if (collapsed) {
                        // Its page stays, so up / down still steps through every console.
                        Text(
                            "${group.games.size} games hidden. Tap the name, or press A, to show them.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = margin),
                        )
                    } else {
                        GroupRow(
                            games = group.games,
                            pager = pagerFor(group.id),
                            focused = focused,
                            coverWidth = coverWidth,
                            coverHeight = coverHeight,
                            sidePadding = sidePadding,
                            showTitles = showTitles,
                            onFocus = { onFocus(group) },
                            onLaunch = onLaunch,
                            onHold = onHold,
                            hideSelected = focused && tvVideo != null,
                        )
                        // The selected game's video, in a TV standing in front of its case (the
                        // carousel's middle, above the title). Another game's video is a new TV, so
                        // it switches on again.
                        val shownVideo = tvVideo
                        if (focused && shownVideo != null) {
                            key(shownVideo) {
                                RetroTv(
                                    shownVideo,
                                    Modifier.align(Alignment.Center).offset(y = -titleSpace / 2).height(coverHeight),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * A console's name with a chevron (tap to collapse or expand), the number of games while it is
 * collapsed, and its sort order while it is open.
 */
@Composable
private fun GroupHeader(
    group: GameGroup,
    collapsed: Boolean,
    focused: Boolean,
    accent: Color,
    onToggle: () -> Unit,
    onSortClick: (MenuAnchor) -> Unit,
    onPlaced: (MenuAnchor) -> Unit,
    modifier: Modifier = Modifier,
) {
    // A collapsed console has no carousel to show the focus, so its header shows it instead.
    val highlighted = focused && collapsed
    val textColor = if (focused) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    if (LocalRetro.current) {
        Row(
            modifier.clickable(interactionSource = null, indication = null, onClick = onToggle),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The name in arcade capitals; a collapsed console in focus gets a marigold tag and the
            // moving brackets instead, since it has no cover to show the focus.
            val nameColor = when {
                highlighted -> RetroTheme.Ink
                focused -> RetroTheme.Deep
                else -> RetroTheme.DeepSoft
            }
            Row(
                Modifier
                    .onGloballyPositioned { onPlaced(it.toAnchor()) }
                    .focusBrackets({ highlighted })
                    .then(
                        if (highlighted) Modifier.pixelPanel(fill = RetroTheme.Marigold, outline = Color(0xFFD98B14), unit = 2.dp)
                        else Modifier.padding(2.dp),
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelIcon(
                    if (collapsed) PixelIcons.ArrowRight else PixelIcons.ArrowDown,
                    if (highlighted) RetroTheme.Ink else RetroTheme.Tomato,
                    Modifier.size(width = 14.dp, height = 14.dp),
                )
                Text(
                    group.title.uppercase(),
                    style = groupTitleStyle(),
                    color = nameColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 12.dp),
                )
                if (collapsed) {
                    Text(
                        "x${group.games.size}",
                        style = RetroTheme.label(12),
                        color = if (highlighted) RetroTheme.Ink else RetroTheme.DeepSoft,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
            if (!collapsed) {
                var anchor by remember { mutableStateOf(MenuAnchor(0, 0, 0)) }
                SortChip(
                    order = group.sort,
                    onClick = { onSortClick(anchor) },
                    modifier = Modifier.padding(start = 12.dp).onGloballyPositioned { anchor = it.toAnchor() },
                )
            }
        }
        return
    }
    // The whole line collapses or expands, not only the name, so it is easy to hit. The sort chip
    // takes its own taps.
    Row(
        modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .onGloballyPositioned { onPlaced(it.toAnchor()) }
                .clip(CircleShape)
                .background(if (highlighted) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                .border(2.dp, if (highlighted) accent else Color.Transparent, CircleShape)
                .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (collapsed) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.Default.KeyboardArrowDown,
                contentDescription = if (collapsed) "Expand" else "Collapse",
                tint = textColor,
            )
            Text(
                group.title,
                style = MaterialTheme.typography.titleMedium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 4.dp),
            )
            if (collapsed) {
                Text(
                    "${group.games.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        if (!collapsed) {
            var anchor by remember { mutableStateOf(MenuAnchor(0, 0, 0)) }
            SortChip(
                order = group.sort,
                onClick = { onSortClick(anchor) },
                modifier = Modifier.padding(start = 8.dp).onGloballyPositioned { anchor = it.toAnchor() },
            )
        }
    }
}

/** The console's sort order next to its name. Tapping it opens the list of orders. */
@Composable
private fun SortChip(order: SortOrder, onClick: () -> Unit, modifier: Modifier = Modifier) {
    if (LocalRetro.current) {
        RetroButton(onClick = onClick, modifier = modifier, height = 34.dp) { color ->
            Text(order.label, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1)
            PixelIcon(PixelIcons.ArrowDown, color, Modifier.padding(start = 8.dp).size(width = 14.dp, height = 8.dp))
        }
        return
    }
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.75f),
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            Modifier.height(30.dp).padding(start = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(order.label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            Icon(Icons.Default.ArrowDropDown, contentDescription = "Change sort order", modifier = Modifier.size(20.dp))
        }
    }
}

/**
 * One console's games as a carousel: the selected game sits in the middle at full size, and the others
 * shrink and fade with their distance from it. With enough games it loops, so there are games on both
 * sides of the first one too. A console without the focus steps back a little as a whole.
 */
@Composable
private fun GroupRow(
    games: List<Game>,
    pager: PagerState,
    focused: Boolean,
    coverWidth: Dp,
    coverHeight: Dp,
    /** Space on either side of the middle cover, so it sits in the centre of the screen. */
    sidePadding: Dp,
    showTitles: Boolean,
    onFocus: () -> Unit,
    onLaunch: (Game) -> Unit,
    /** Holding a game (a long press) opens its info. */
    onHold: (Game) -> Unit,
    /** The selected game's TV stands in its place, so its case steps aside. */
    hideSelected: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    // Read through a State so the pager always sees the current list.
    val gamesState = rememberUpdatedState(games)
    val hideState = rememberUpdatedState(hideSelected)
    val launchStage = LocalLaunchStage.current
    val rowScale by animateFloatAsState(if (focused) 1f else 0.9f, label = "rowScale")
    val rowDim by animateFloatAsState(if (focused) 0f else 0.3f, label = "rowDim")
    val retro = LocalRetro.current
    // Only the console in focus sways, so the other rows never redraw for it.
    val sway = if (retro && focused) rememberCaseSway() else null

    Column(Modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxWidth().height(coverHeight),
            contentPadding = PaddingValues(horizontal = sidePadding),
            pageSize = PageSize.Fixed(coverWidth),
            pageSpacing = 12.dp,
            beyondViewportPageCount = 3,
            // No game ids as keys: a looping carousel shows the same game on many pages.
        ) { page ->
            val game = gamesState.value.atPage(page) ?: return@HorizontalPager
            // Pages from the selected cover: negative to the left, positive to the right.
            val offset = { page - pager.currentPage - pager.currentPageOffsetFraction }
            // 0 for the selected cover, 1 for covers one page or more away.
            val distance = { offset().absoluteValue.coerceIn(0f, 1f) }
            val onClick = {
                // The selected cover of the console in focus launches. Anything else is selected first.
                if (focused && page == pager.currentPage) {
                    onLaunch(game)
                } else {
                    onFocus()
                    if (page != pager.currentPage) scope.launch { pager.animateScrollToPage(page) }
                }
            }
            // Scale only. Changing alpha here would flatten the card into an offscreen layer and clip
            // its shadow at the edges.
            val scaled = Modifier.height(coverHeight).graphicsLayer {
                val scale = lerp(1f, 0.84f, distance()) * rowScale
                scaleX = scale
                scaleY = scale
                // Fully hidden (not faded), so the shadow never ends up in an offscreen layer. Hidden
                // while the TV stands in its place, and while its copy flies out for a launch.
                val middle = distance() < 0.5f
                alpha = if (middle && (hideState.value || launchStage.flying == game.id)) 0f else 1f
            }
                // The launch animation lifts the case off from exactly here.
                .onGloballyPositioned { if (focused && page == pager.currentPage) launchStage.report(game.id, it) }
            if (retro) {
                // Retro: every game is a 3D case. The ones on either side turn to face the middle,
                // the one in focus sways gently.
                GameBox3D(
                    game = game,
                    angle = { caseAngle(offset()) + (sway?.value ?: 0f) * (1f - distance()) },
                    modifier = scaled.fillMaxWidth().focusBrackets({ focused && distance() < 0.5f }),
                ) {
                    GameCard(
                        game = game,
                        dim = { maxOf(lerp(0f, 0.45f, distance()), rowDim) },
                        highlight = { focused && distance() < 0.5f },
                        onClick = onClick,
                        onLongClick = { onHold(game) },
                        inCase = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else {
                GameCard(
                    game = game,
                    dim = { maxOf(lerp(0f, 0.45f, distance()), rowDim) },
                    highlight = { focused && distance() < 0.5f },
                    onClick = onClick,
                    onLongClick = { onHold(game) },
                    shape = RoundedCornerShape(20.dp),
                    modifier = scaled,
                )
            }
        }

        if (showTitles) {
            Text(
                games.atPage(pager.currentPage)?.title.orEmpty(),
                style = MaterialTheme.typography.titleSmall,
                color = if (focused) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 8.dp),
            )
        }
    }
}
