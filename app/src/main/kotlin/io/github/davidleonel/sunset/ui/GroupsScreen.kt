package io.github.davidleonel.sunset.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.layout.positionInParent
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
import io.github.davidleonel.sunset.data.GameMedia
import io.github.davidleonel.sunset.data.Platforms
import io.github.davidleonel.sunset.data.RaGame
import io.github.davidleonel.sunset.data.RomRoot
import io.github.davidleonel.sunset.data.homeLists
import androidx.compose.ui.platform.LocalContext
import io.github.davidleonel.sunset.data.SortOrder
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the Groups menu style shows under its top bar. Chosen from the menu at the top left. */
enum class LibraryView(val label: String) {
    /** Where Sunset starts: the games played last, trophies, play time, favorites (see HomeView). */
    HOME("Home"),
    /** ROMs, plus apps moved into the games view: one console at a time. */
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
    LibraryView.HOME, LibraryView.ANDROID -> emptyList()
}

/** One console of the Emulation view: its id, the order its games are in, and those games (filtered and sorted). */
private data class GameGroup(val id: String, val title: String, val sort: SortOrder, val games: List<Game>)

/**
 * One group per console, A-Z by console name, then one for apps in the games view (if there are any): the
 * entries of the console menu, in its order.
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
 * A console with only a few shows some covers twice at once, at the edges.
 */
private const val LOOP_MIN_GAMES = 2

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

/** How long a game stays in focus before its details are fetched, so scrolling past costs nothing. */
private const val DETAILS_DELAY_MS = 700L

/** A game stays in focus this long before its RetroAchievements progress is read. */
private const val ACHIEVEMENTS_DELAY_MS = 1200L

/** The game info's tabs. */
private const val INFO_ABOUT = 0
private const val INFO_ACHIEVEMENTS = 1

/** Stands in when the screen wasn't given [CaseActions] (previews): no manuals, no pictures. */
private val NO_CASE_ACTIONS = CaseActions(hasManual = { false }, manual = { null }, cachedMedia = { _, _ -> null })

/** What starts [game]: its own emulator, the platform's from Settings, the first installed one, or an app. */
private fun playsWith(game: Game, choices: Map<String, String>, installed: Set<String>): String {
    if (game.kind != GameKind.ROM) return "Android app"
    val platform = Platforms.byId(game.platformId) ?: return "Unknown system"
    val emulator = Emulators.forGame(game, platform, choices, installed)
    return emulator?.name ?: if (platform.recomp) "${platform.name} (not installed)" else "None installed"
}

/** The top bar's buttons, in D-pad order. */
private const val BAR_VIEW = 0
private const val BAR_SEARCH = 1
private const val BAR_SETTINGS = 2

/** The console header's buttons, in D-pad order: the console's name (its menu) and its sort order. */
private const val HEADER_CONSOLE = 0
private const val HEADER_SORT = 1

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

/** The control a pop-up menu belongs to: its left edge, top and bottom (and right edge), in pixels. */
private data class MenuAnchor(val x: Int, val top: Int, val bottom: Int, val right: Int = x) {
    fun relativeTo(origin: IntOffset) = MenuAnchor(x - origin.x, top - origin.y, bottom - origin.y, right - origin.x)
}

private fun LayoutCoordinates.toAnchor(): MenuAnchor {
    val bounds = boundsInRoot()
    return MenuAnchor(bounds.left.roundToInt(), bounds.top.roundToInt(), bounds.bottom.roundToInt(), bounds.right.roundToInt())
}

/** An open pop-up menu, with its anchor in this screen's own coordinates. */
private class OpenMenu(val title: String, val entries: List<MenuEntry>, val anchor: MenuAnchor)

/**
 * The Groups menu style. The top bar never scrolls away: the view menu (Home, Emulation, Recomps,
 * Android), then the Favorites and collection pills, then Settings (the apps are the Android view).
 * Under it, the Home view (see HomeView) or, in the Emulation and Recomps views, one console (or
 * recomp app, such as Peanuts Native) at a time: its name, which is a button that drops down the list
 * of consoles, its sort order, and its games in a looping carousel. B with nothing open goes to the
 * Home view.
 *
 * Gamepad: left / right move through the console's games. Up reaches the console's name and its sort
 * order (left / right between them, A opens their menus), and up again the top bar. Y opens the sort
 * order. L1 / R1 step through the pills, L2 / R2 jump inside the console.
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
    /** Counts Home presses: each one closes whatever is open, as on other launchers. */
    homePresses: Int = 0,
    /** RetroAchievements, once the user signed in; null otherwise. */
    achievements: AchievementsActions? = null,
    /** Manuals and the pictures of box and disc. */
    case: CaseActions? = null,
    /** The progress last read for each matched game, by game id. */
    raGames: Map<Long, RaGame> = emptyMap(),
    /** Home view: the milestones whose banner was shown already, and where to say it was. */
    milestonesSeen: Set<String> = emptySet(),
    onMilestonesSeen: (Set<String>) -> Unit = {},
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
    // True while the D-pad is on the console's header (Emulation, Recomps); [headerItem]: its name
    // button or its sort order.
    var headerFocus by remember { mutableStateOf(false) }
    var headerItem by remember { mutableIntStateOf(HEADER_CONSOLE) }

    // Android's status bar is hidden in this menu style (see SunsetRoot): the status button at the
    // right of the bottom info bar shows the same things. [bottomFocus]: the D-pad is on that button
    // (down from the last console or the last row of apps); [statusOpen]: its panel is showing.
    var bottomFocus by remember { mutableStateOf(false) }
    var statusOpen by remember { mutableStateOf(false) }
    var statusAnchor by remember { mutableStateOf(MenuAnchor(0, 0, 0)) }
    val statusPanel = rememberStatusPanelState()
    val systemStatus = rememberSystemStatus(often = statusOpen, refresh = statusPanel.changes)
    LaunchedEffect(statusOpen) { if (statusOpen) statusPanel.reset() }
    LaunchedEffect(view) {
        bottomFocus = false
        statusOpen = false
        headerFocus = false
    }

    // The search overlay: what is typed, and the highlighted result (-1 while the field has the focus).
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchSelected by remember { mutableIntStateOf(-1) }
    val searchFocus = remember { FocusRequester() }
    // A game picked with "Go to": the carousel moves to it once its view and console are showing.
    var goToGameId by remember { mutableStateOf<Long?>(null) }
    // The pop-up menu that is open (views, consoles, a console's sort order), if any,
    // and the row the D-pad is on.
    var menu by remember { mutableStateOf<OpenMenu?>(null) }
    var menuIndex by remember { mutableIntStateOf(0) }
    // Where the controls that open menus are, so a menu opens next to its control.
    var rootOffset by remember { mutableStateOf(IntOffset.Zero) }
    var viewButtonAnchor by remember { mutableStateOf(MenuAnchor(0, 0, 0)) }
    var consoleButtonAnchor by remember { mutableStateOf(MenuAnchor(0, 0, 0)) }
    var sortChipAnchor by remember { mutableStateOf(MenuAnchor(0, 0, 0)) }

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

    // The one console showing, picked from the menu on its name, kept for each view and pill. The
    // first console to begin with (or when the one picked has no games here any more).
    val pickedGroups = remember { mutableStateMapOf<String, String>() }
    val groupKey = "$view|$activeFilter"
    val groupIndex = groups.indexOfFirst { it.id == pickedGroups[groupKey] }.coerceAtLeast(0)
    val currentGroup = groups.getOrNull(groupIndex)

    // One carousel per console. They live here rather than in the console's row so the D-pad can
    // drive the one showing, and a console keeps its place while another one shows.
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
    // The Home view: what it shows, and where the D-pad is on it. Apps started from Sunset count as played.
    val onHome = view == LibraryView.HOME
    val home = remember { HomeState() }
    val homeContent = remember(all, apps, collections) { HomeContent(homeLists(all, apps, collections, System.currentTimeMillis())) }

    // The selected game: the one in the middle of the console showing, or the one at the top of the Home view.
    val current = if (onHome) home.hero(homeContent) else currentGroup?.let { it.games.atPage(pagerFor(it.id).currentPage) }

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

    // The focused app is in the grid's last row, so down leaves the grid for the status button.
    fun onLastAppRow(): Boolean {
        val visible = appsGridState.layoutInfo.visibleItemsInfo
        val lastRow = visible.firstOrNull { it.index == apps.lastIndex }?.row ?: return false
        return visible.firstOrNull { it.index == focusedAppIndex }?.row == lastRow
    }
    // In the grid's order, for the bottom info bar's title.
    val sortedApps = remember(apps) { apps.sortedBy { it.title.lowercase() } }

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
    LaunchedEffect(goToGameId, groups) {
        val id = goToGameId ?: return@LaunchedEffect
        val index = groups.indexOfFirst { group -> group.games.any { it.id == id } }
        // The view it is in may still be switching over; this runs again when its consoles arrive.
        if (index < 0) return@LaunchedEffect
        val group = groups[index]
        pickedGroups[groupKey] = group.id
        // The console's carousel is laid out first.
        withFrameNanos { }
        withFrameNanos { }
        val pager = pagerFor(group.id)
        val gameIndex = group.games.indexOfFirst { it.id == id }.coerceAtLeast(0)
        pager.scrollToPage(pageOfIndex(pager.currentPage, group.games.size, gameIndex))
        goToGameId = null
    }

    // ES-DE and ScreenScraper: once the selected game has stayed in focus for a moment, its facts
    // show after its title in the bottom info bar. Moving on drops them at once; a lookup that was
    // running still finishes (and is saved) in the background. The description and the video are in
    // the game info, where the video starts by itself.
    var detailsResult by remember { mutableStateOf<DetailsResult?>(null) }
    LaunchedEffect(current?.id, details, retro) {
        detailsResult = null
        val game = current ?: return@LaunchedEffect
        // The facts are the Retro theme's; Modern only shows details in the game info, and at the
        // top of the Home view.
        val actions = details?.takeIf { retro || onHome } ?: return@LaunchedEffect
        delay(DETAILS_DELAY_MS)
        val result = actions.details(game)
        detailsResult = result
        // The disc, downloaded now so the launch animation finds it if this game is started.
        val _ = actions.media(game, result.details?.takeIf { it.found }, GameMedia.DISC)
    }
    // RetroAchievements: a game that stays in focus has its progress read (or matched, the first
    // time), so the bottom info bar can show it. Saved progress shows at once.
    LaunchedEffect(current?.id, achievements) {
        val game = current ?: return@LaunchedEffect
        val actions = achievements?.takeIf { it.supports(game) } ?: return@LaunchedEffect
        delay(ACHIEVEMENTS_DELAY_MS)
        // Read for the saved counts that the bottom info bar observes; the result itself isn't needed here.
        val _ = actions.load(game, false)
    }
    // The game info overlay, opened by holding a game: which game, which tab (About, Achievements)
    // and how far that tab is scrolled.
    var infoGameId by remember { mutableStateOf<Long?>(null) }
    // The Home view also lists apps started from the Apps page.
    val infoGame = infoGameId?.let { id -> all.firstOrNull { it.id == id } ?: apps.firstOrNull { it.id == id } }
    var infoTab by remember(infoGameId) { mutableIntStateOf(INFO_ABOUT) }
    val infoScroll = remember(infoGameId, infoTab) { ScrollState(0) }
    val infoTabs = infoGame != null && achievements?.supports(infoGame) == true
    // The case in the game info, turned around to show its back, or swapped for the game's video
    // (R1), once the game info found that it has one.
    var infoTurned by remember(infoGameId) { mutableStateOf(false) }
    var infoVideo by remember(infoGameId) { mutableStateOf(false) }
    var infoHasVideo by remember(infoGameId) { mutableStateOf(false) }
    fun showInfoVideo(show: Boolean) {
        if (show && !infoHasVideo) {
            Feedback.play(Cue.ERROR)
            return
        }
        if (show == infoVideo) return
        Feedback.play(if (show) Cue.OPEN else Cue.CLOSE)
        infoVideo = show
        // The case comes back with its front showing.
        if (show) infoTurned = false
    }
    fun turnInfoCase() {
        Feedback.play(Cue.PAGE)
        infoVideo = false
        infoTurned = !infoTurned
    }
    // The manual open over the game info (Select there), and whether it is still downloading.
    var manualFile by remember { mutableStateOf<File?>(null) }
    var manualLoading by remember { mutableStateOf(false) }
    val manualState = remember(manualFile) { ManualState() }
    fun openManual(game: Game) {
        if (manualLoading) return
        manualLoading = true
        scope.launch {
            val file = case?.manual?.invoke(game)
            manualLoading = false
            if (file == null) Feedback.play(Cue.ERROR) else {
                Feedback.play(Cue.OPEN)
                manualFile = file
            }
        }
    }
    LaunchedEffect(infoGameId) { if (infoGameId == null) manualFile = null }
    // Holding the confirm button: a short press plays, a long one opens the game info instead.
    val hold = remember { HeldButton() }

    // The blurred artwork background follows the selected game.
    val focusedArt = current?.let { it.heroUri ?: it.artworkUri }
    LaunchedEffect(focusedArt, view) {
        if (focusedArt != null) onFocusedArtwork(focusedArt)
    }

    // B with nothing open goes to the Home view, like a console's home menu. Declared first, so every
    // other use of B below comes before it.
    BackHandler(enabled = !onHome) {
        barFocus = false
        bottomFocus = false
        onViewChange(LibraryView.HOME)
    }
    // B / back: close a menu first, then step from the menu button back down to the games (or apps).
    BackHandler(enabled = barFocus && (hasGames || showingApps || onHome)) {
        barFocus = false
        if (showingApps && !appsFocused) scope.launch { focusFirstApp() }
    }
    // From the console's header back down to its games.
    BackHandler(enabled = headerFocus) { headerFocus = false }
    BackHandler(enabled = menu != null) { menu = null }
    BackHandler(enabled = infoGame != null) { infoGameId = null }
    // Declared after the game info's, so it comes first: B closes the manual before the game info.
    BackHandler(enabled = manualFile != null) { manualFile = null }
    BackHandler(enabled = searchOpen) { searchOpen = false }
    // From the status button back up to the games (or apps); with the panel open, close it first.
    BackHandler(enabled = bottomFocus && !statusOpen) {
        bottomFocus = false
        if (showingApps && !appsFocused) scope.launch { focusFirstApp() }
    }
    BackHandler(enabled = statusOpen) { statusOpen = false }

    // Home closes everything that is open and puts the D-pad back on the games.
    LaunchedEffect(homePresses) {
        if (homePresses == 0) return@LaunchedEffect
        menu = null
        manualFile = null
        infoGameId = null
        searchOpen = false
        statusOpen = false
        bottomFocus = false
        barFocus = false
        headerFocus = false
        editing = null
    }

    // L2 / R2 badge, as in the other menu styles.
    var jumpLabel by remember { mutableStateOf<String?>(null) }
    var jumpPings by remember { mutableIntStateOf(0) }
    LaunchedEffect(jumpPings) {
        if (jumpPings > 0) {
            delay(900)
            jumpLabel = null
        }
    }

    // A tap on the carousel puts the D-pad back on it.
    fun focusCarousel() {
        barFocus = false
        bottomFocus = false
        headerFocus = false
    }

    // Shows [group] in place of the console showing (from the menu on the console's name).
    fun pickGroup(group: GameGroup) {
        pickedGroups[groupKey] = group.id
        headerFocus = false
    }

    // Left / right: slide the console's carousel one game, counting from where it is heading so
    // quick presses add up.
    fun move(group: GameGroup, delta: Int) {
        val pager = pagerFor(group.id)
        val target = (pager.targetPage + delta).coerceIn(0, (carouselPages(group.games.size) - 1).coerceAtLeast(0))
        scope.launch { pager.animateScrollToPage(target) }
    }

    // Games with the launch animation; apps from the Apps page (the Home view lists those it started) straight away.
    fun play(game: Game) = if (game.inGames) onLaunch(game) else onLaunchApp(game)

    // The Home view's callbacks, made once: new ones on every recomposition of this screen would
    // recompose every cover of the Home view on every move.
    val latestLaunch = rememberUpdatedState(onLaunch)
    val latestLaunchApp = rememberUpdatedState(onLaunchApp)
    val latestOpenSettings = rememberUpdatedState(onOpenSettings)
    val homePlay = remember { { game: Game -> if (game.inGames) latestLaunch.value(game) else latestLaunchApp.value(game) } }
    val homeHold = remember { { game: Game -> infoGameId = game.id } }
    val homeOpenSettings = remember { { latestOpenSettings.value() } }

    // The confirm button went down on [game]: let go quickly and it plays (see the KeyUp in the key
    // handler), hold it and its game info opens. Both have sounds of their own.
    fun startHold(game: Game) {
        Feedback.silent()
        hold.reset()
        hold.game = game
        hold.job = scope.launch {
            delay(HOLD_MS)
            hold.fired = true
            Feedback.play(Cue.OPEN)
            infoGameId = game.id
        }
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

    // The menu on the console's name: every console of the view (every recomp app under Recomps).
    fun openConsolesMenu() = showMenu(
        if (view == LibraryView.RECOMPS) "Recomps" else "Consoles",
        groups.map { group -> MenuEntry(group.title, group.id == currentGroup?.id) { pickGroup(group) } },
        consoleButtonAnchor,
        groupIndex,
    )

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
                    if (!fired && game != null) play(game)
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
                        Key.DirectionLeft, Key.DirectionRight -> { if (!inField) Feedback.silent(); !inField }
                        Key.ButtonY, Key.ButtonL1, Key.ButtonR1, Key.ButtonL2, Key.ButtonR2, Key.ButtonStart, Key.ButtonSelect -> {
                            Feedback.silent()
                            true
                        }
                        else -> false
                    }
                }

                // The manual, over the game info: its own keys (see ManualState); B closes it (BackHandler).
                if (manualFile != null) {
                    return@onPreviewKeyEvent when (event.key) {
                        back, Key.Back, Key.Escape -> false
                        else -> manualState.onKey(event.key, confirm = event.key in confirmKeys, scope = scope)
                    }
                }

                // The game info: A plays, X edits, Y favorites, up / down scroll, left / right turn the
                // case, R1 swaps it for the video and back, L1 changes tabs, Select opens the manual,
                // B closes (BackHandler).
                val info = infoGame
                if (info != null) {
                    return@onPreviewKeyEvent when (event.key) {
                        Key.DirectionLeft, Key.DirectionRight -> { turnInfoCase(); true }
                        Key.ButtonR1 -> { showInfoVideo(!infoVideo); true }
                        Key.ButtonSelect -> { openManual(info); true }
                        in confirmKeys -> { Feedback.silent(); infoGameId = null; onLaunch(info); true }
                        Key.ButtonX -> { Feedback.play(Cue.OPEN); infoGameId = null; editing = info; true }
                        Key.ButtonY -> { Feedback.play(if (info.favorite) Cue.TOGGLE_OFF else Cue.TOGGLE_ON); onToggleFavorite(info); true }
                        Key.DirectionUp -> { scope.launch { infoScroll.animateScrollBy(-160f) }; true }
                        Key.DirectionDown -> { scope.launch { infoScroll.animateScrollBy(160f) }; true }
                        // L1: between the About and Achievements tabs.
                        Key.ButtonL1 -> {
                            if (infoTabs) infoTab = if (infoTab == INFO_ABOUT) INFO_ACHIEVEMENTS else INFO_ABOUT else Feedback.silent()
                            true
                        }
                        back, Key.Back, Key.Escape -> false
                        else -> { Feedback.silent(); true }
                    }
                }

                // The status panel has its own keys (see StatusPanelState); B closes it (BackHandler).
                if (statusOpen) {
                    return@onPreviewKeyEvent when (event.key) {
                        back, Key.Back, Key.Escape -> false
                        else -> statusPanel.onKey(event.key, confirm = event.key in confirmKeys)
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
                        else -> { Feedback.silent(); true }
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
                                onHome -> true
                                // Down onto the console's name, the next thing below.
                                hasGames -> {
                                    headerFocus = true
                                    headerItem = HEADER_CONSOLE
                                    true
                                }
                                // Without games, let Compose move focus on to whatever button the page shows.
                                else -> false
                            }
                        }
                        // X / Y would open the menu of the app that still holds the focus underneath.
                        Key.DirectionUp, Key.ButtonX, Key.ButtonY -> { Feedback.silent(); true }
                        else -> false
                    }
                }

                // The status button at the right of the bottom info bar: A opens the panel, up goes back.
                if (bottomFocus) {
                    return@onPreviewKeyEvent when (event.key) {
                        confirm, Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { Feedback.play(Cue.OPEN); statusOpen = true; true }
                        Key.DirectionUp -> {
                            bottomFocus = false
                            if (showingApps) scope.launch { focusFirstApp() }
                            true
                        }
                        // Nothing beside or below it; X / Y would act on what is underneath.
                        Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight, Key.ButtonX, Key.ButtonY,
                        Key.ButtonL2, Key.ButtonR2 -> { Feedback.silent(); true }
                        else -> false
                    }
                }

                // The Home view: up / down between its sections (past the first one to the top bar, past
                // the last one to the status button), left / right along one. A plays the game in
                // focus (hold it for the game info), X edits it, Y shuffles "Pick for you".
                if (onHome) {
                    return@onPreviewKeyEvent when (event.key) {
                        Key.DirectionUp -> {
                            if (home.moveSection(-1, homeContent)) Feedback.play(Cue.PAGE) else barFocus = true
                            true
                        }
                        Key.DirectionDown -> {
                            if (home.moveSection(1, homeContent)) Feedback.play(Cue.PAGE) else bottomFocus = true
                            true
                        }
                        Key.DirectionLeft -> { if (!home.move(-1, homeContent)) Feedback.play(Cue.BUMP); true }
                        Key.DirectionRight -> { if (!home.move(1, homeContent)) Feedback.play(Cue.BUMP); true }
                        Key.ButtonX -> {
                            home.focusedGame(homeContent)?.let { Feedback.play(Cue.OPEN); editing = it } ?: Feedback.silent()
                            true
                        }
                        Key.ButtonY -> {
                            val shuffled = home.focusedCard(homeContent) == HomeCard.PICK && home.shuffle(homeContent)
                            if (!shuffled) Feedback.silent()
                            true
                        }
                        Key.ButtonL2, Key.ButtonR2 -> { Feedback.silent(); true }
                        confirm, Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            val game = home.focusedGame(homeContent)
                            when {
                                game != null -> startHold(game)
                                home.focusedCard(homeContent) == HomeCard.TROPHIES && achievements == null -> onOpenSettings()
                                else -> Feedback.silent()
                            }
                            true
                        }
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
                        // Down from the last row goes to the status button.
                        Key.DirectionDown -> when {
                            !appsFocused -> { scope.launch { focusFirstApp() }; true }
                            onLastAppRow() -> {
                                bottomFocus = true
                                // Off the tile, so only the status button looks selected.
                                runCatching { focus.requestFocus() }
                                true
                            }
                            else -> false
                        }
                        Key.DirectionLeft, Key.DirectionRight ->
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

                // The console's header: its name (A drops down the list of consoles) and its sort
                // order; left / right between them, up to the top bar, down back to the games.
                if (headerFocus) {
                    return@onPreviewKeyEvent when (event.key) {
                        Key.DirectionLeft -> {
                            if (headerItem == HEADER_CONSOLE) Feedback.play(Cue.BUMP) else headerItem = HEADER_CONSOLE
                            true
                        }
                        Key.DirectionRight -> {
                            if (headerItem == HEADER_SORT) Feedback.play(Cue.BUMP) else headerItem = HEADER_SORT
                            true
                        }
                        Key.DirectionUp -> {
                            headerFocus = false
                            barFocus = true
                            true
                        }
                        Key.DirectionDown -> { headerFocus = false; true }
                        confirm, Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            Feedback.play(Cue.OPEN)
                            if (headerItem == HEADER_CONSOLE) openConsolesMenu() else openSortMenu(group, sortChipAnchor)
                            true
                        }
                        Key.ButtonX, Key.ButtonY, Key.ButtonL2, Key.ButtonR2 -> { Feedback.silent(); true }
                        else -> false
                    }
                }

                // The games: left / right along the carousel, up to the header, down to the status button.
                when (event.key) {
                    Key.DirectionLeft -> { move(group, -1); true }
                    Key.DirectionRight -> { move(group, 1); true }
                    Key.DirectionUp -> {
                        headerFocus = true
                        headerItem = HEADER_CONSOLE
                        true
                    }
                    Key.DirectionDown -> { bottomFocus = true; true }
                    Key.ButtonL2 -> { jump(-1); true }
                    Key.ButtonR2 -> { jump(1); true }
                    Key.ButtonX -> { current?.let { Feedback.play(Cue.OPEN); editing = it } ?: Feedback.silent(); true }
                    Key.ButtonY -> { Feedback.play(Cue.OPEN); openSortMenu(group, sortChipAnchor); true }
                    confirm, Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        // On a game A waits: let go quickly and the game starts (see the KeyUp above),
                        // hold it and the game info opens. The launch and the game info have sounds of
                        // their own.
                        current?.let(::startHold) ?: Feedback.silent()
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
                    onHome && games == null -> Unit
                    // Nothing in the library yet: the same first steps as the Emulation view.
                    onHome && all.isEmpty() -> EmptyState(
                        hasAccess = hasAccess,
                        romRoots = romRoots,
                        onRequestAccess = onRequestAccess,
                        onPickFolder = onPickFolder,
                        onOpenSettings = onOpenSettings,
                    )
                    onHome -> HomeView(
                        content = homeContent,
                        state = home,
                        active = !barFocus && !bottomFocus,
                        hero = current,
                        detailsResult = detailsResult,
                        raGames = raGames,
                        achievements = achievements,
                        milestonesSeen = milestonesSeen,
                        onMilestonesSeen = onMilestonesSeen,
                        square = squareArt,
                        accent = accent,
                        onPlay = homePlay,
                        onHold = homeHold,
                        onOpenSettings = homeOpenSettings,
                        modifier = Modifier.fillMaxSize(),
                    )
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
                    else -> currentGroup?.let { group ->
                        val menuOpen = menu != null || searchOpen
                        GroupList(
                            group = group,
                            // Each console gets its own carousel (and its games rise in when it shows).
                            pager = pagerFor(group.id),
                            view = view,
                            active = !barFocus && !bottomFocus && !headerFocus,
                            consoleFocused = headerFocus && headerItem == HEADER_CONSOLE && !menuOpen,
                            sortFocused = headerFocus && headerItem == HEADER_SORT && !menuOpen,
                            showTitles = showTitles,
                            square = squareArt,
                            accent = accent,
                            onTouched = ::focusCarousel,
                            onConsoleClick = {
                                Feedback.play(Cue.OPEN)
                                if (menu != null) menu = null else openConsolesMenu()
                            },
                            onSortClick = { Feedback.play(Cue.OPEN); openSortMenu(group, sortChipAnchor) },
                            onConsolePlaced = { consoleButtonAnchor = it },
                            onSortPlaced = { sortChipAnchor = it },
                            onLaunch = onLaunch,
                            onHold = { infoGameId = it.id },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            // The bottom info bar, fixed like the top one: the console in focus and its selected game
            // (in the Android view, the app in focus), and the status button at the right.
            // On the Home view it greets, with the day and the time (the status bar is hidden in this style).
            val shownGroup = currentGroup
            val android = view == LibraryView.ANDROID
            val clock = if (onHome) {
                val context = LocalContext.current
                val minute = rememberMinuteClock()
                remember(minute) { homeClockLine(context, minute) }
            } else {
                null
            }
            BottomInfoBar(
                console = when {
                    android -> "Android"
                    onHome -> "Home"
                    else -> shownGroup?.title
                },
                title = when {
                    android -> sortedApps.getOrNull(appFocusIndex)?.title
                    onHome -> clock
                    shownGroup == null -> null
                    else -> current?.title
                },
                detailsResult = detailsResult.takeIf { !android && !onHome && shownGroup != null },
                achievement = if (android || onHome || achievements == null) null else current?.let { raGames[it.id] },
                consoleId = when {
                    android -> "android"
                    onHome -> "home"
                    else -> shownGroup?.id
                },
                status = {
                    StatusButton(
                        status = systemStatus,
                        focused = bottomFocus && !statusOpen && menu == null && !searchOpen,
                        accent = accent,
                        onClick = { statusOpen = !statusOpen },
                        modifier = Modifier.onGloballyPositioned { statusAnchor = it.toAnchor() },
                    )
                },
            )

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
                achievements = achievements?.takeIf { infoTabs },
                tab = infoTab,
                onTab = { infoTab = it },
                case = case ?: NO_CASE_ACTIONS,
                turned = infoTurned,
                onTurn = ::turnInfoCase,
                videoShown = infoVideo && infoHasVideo,
                onShowVideo = ::showInfoVideo,
                onHasVideo = { infoHasVideo = it },
                onManual = { openManual(game) },
                manualLoading = manualLoading,
                scroll = infoScroll,
                swapAB = swapAB,
                onClose = { infoGameId = null },
                onPlay = { infoGameId = null; onLaunch(game) },
                onEdit = { infoGameId = null; editing = game },
                onToggleFavorite = { onToggleFavorite(game) },
            )
            manualFile?.let { file ->
                ManualViewer(file = file, title = game.title, state = manualState, swapAB = swapAB, onClose = { manualFile = null })
            }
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

        // The status panel, rising from the status button. A tap outside closes it.
        if (statusOpen) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { statusOpen = false } })
        Box(Modifier.risingFrom(statusAnchor.relativeTo(rootOffset))) {
            AnimatedVisibility(
                visible = statusOpen,
                enter = fadeIn() + slideInVertically { it / 4 },
                exit = fadeOut() + slideOutVertically { it / 4 },
            ) {
                StatusPanel(
                    state = statusPanel,
                    status = systemStatus,
                    swapAB = swapAB,
                    onClose = { statusOpen = false },
                    // Taps inside stay inside.
                    modifier = Modifier.pointerInput(Unit) { detectTapGestures { } },
                )
            }
        }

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
            emulatorOptions = if (game.kind == GameKind.ROM) Platforms.byId(game.platformId)?.let { Emulators.candidates(it, game) } else null,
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
    val gap = 6.dp.roundToPx()
    val margin = 12.dp.roundToPx()
    // Below the control when there is room for a good part of the menu, else above it. A long menu
    // (every console) gets the room there is and scrolls.
    val roomBelow = (constraints.maxHeight - anchor.bottom - gap - margin).coerceAtLeast(0)
    val roomAbove = (anchor.top - gap - margin).coerceAtLeast(0)
    val below = roomBelow >= 240.dp.roundToPx() || roomBelow >= roomAbove
    val menu = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = if (below) roomBelow else roomAbove))
    layout(constraints.maxWidth, constraints.maxHeight) {
        val x = anchor.x.coerceIn(0, (constraints.maxWidth - menu.width).coerceAtLeast(0))
        val y = if (below) anchor.bottom + gap else (anchor.top - gap - menu.height).coerceAtLeast(0)
        menu.place(x, y)
    }
}

/** Places a panel above its control, its right edge lined up with the control's, inside the screen. */
private fun Modifier.risingFrom(anchor: MenuAnchor): Modifier = layout { measurable, constraints ->
    val gap = 10.dp.roundToPx()
    // No taller than the room above the button, less a margin at the top.
    val room = (anchor.top - gap - 12.dp.roundToPx()).coerceIn(0, constraints.maxHeight)
    val panel = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = room))
    layout(constraints.maxWidth, constraints.maxHeight) {
        val x = (anchor.right - panel.width).coerceIn(0, (constraints.maxWidth - panel.width).coerceAtLeast(0))
        val y = (anchor.top - gap - panel.height).coerceAtLeast(0)
        panel.place(x, y)
    }
}

/**
 * The bottom info bar: the console's name in a pill like the view menu button, then the title of the
 * game in focus, and [status] (the status button) at the right. Without a console (nothing to show
 * yet) only the status button is there.
 */
@Composable
private fun BottomInfoBar(
    console: String?,
    title: String?,
    status: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    /** The game's details (ES-DE's or ScreenScraper's), for its facts after the title in Retro. */
    detailsResult: DetailsResult? = null,
    /** The game's RetroAchievements progress, shown as "12/40" with a trophy. */
    achievement: RaGame? = null,
    /** The console's platform id ("android" for the Android view), for its pixel icon in Retro. */
    consoleId: String? = null,
) {
    if (LocalRetro.current) {
        // Retro: a text box from an old RPG, the console in a marigold tag and the title after it.
        Column(
            modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 20.dp, top = 8.dp, bottom = 10.dp)
                .height(52.dp)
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
                if (console != null) {
                    RetroTag(Modifier.height(32.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ConsoleIcon(consoleId, RetroTheme.Ink, Modifier.padding(end = 8.dp))
                            Text(console.uppercase(), style = RetroTheme.label(12), color = RetroTheme.Ink, maxLines = 1)
                        }
                    }
                }
                if (title != null) {
                    PixelIcon(PixelIcons.ArrowRight, RetroTheme.Tomato, Modifier.padding(start = 14.dp).size(width = 8.dp, height = 14.dp))
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 21.sp),
                        color = RetroTheme.Deep,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 10.dp).weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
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
                achievement?.let { AchievementCount(it, RetroTheme.Deep, Modifier.padding(start = 16.dp)) }
                Box(Modifier.padding(start = 12.dp)) { status() }
            }
        }
        return
    }
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (console != null) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Box(Modifier.height(40.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Text(console, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                }
            }
        }
        Box(Modifier.weight(1f).padding(start = 16.dp)) {
            if (title != null) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        achievement?.let { AchievementCount(it, MaterialTheme.colorScheme.onSurface, Modifier.padding(start = 12.dp)) }
        Box(Modifier.padding(start = 12.dp)) { status() }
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

/**
 * A long menu's scrolling, and a modifier for each row ([index]) that records where it is, so the
 * row the D-pad is on ([highlighted]) is always scrolled into view.
 */
@Composable
private fun rememberMenuScroll(highlighted: Int): Pair<ScrollState, (Int) -> Modifier> {
    val scroll = rememberScrollState()
    val rows = remember { HashMap<Int, IntRange>() }
    LaunchedEffect(highlighted) {
        // The rows are placed first.
        withFrameNanos { }
        val row = rows[highlighted] ?: return@LaunchedEffect
        val viewport = scroll.viewportSize
        if (viewport <= 0) return@LaunchedEffect
        val target = when {
            row.first < scroll.value -> row.first
            row.last > scroll.value + viewport -> row.last - viewport
            else -> return@LaunchedEffect
        }
        scroll.animateScrollTo(target)
    }
    val rowModifier: (Int) -> Modifier = remember {
        { index ->
            Modifier.onGloballyPositioned { coordinates ->
                val top = coordinates.positionInParent().y.roundToInt()
                rows[index] = top..(top + coordinates.size.height)
            }
        }
    }
    return scroll to rowModifier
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
    val (scroll, row) = rememberMenuScroll(highlighted)
    Surface(
        // It floats down from its control.
        modifier = modifier.floatDown(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
    ) {
        // As wide as the longest row, so every row's highlight has the same width. A long menu scrolls.
        Column(Modifier.widthIn(min = 220.dp).width(IntrinsicSize.Max).verticalScroll(scroll).padding(vertical = 8.dp)) {
            entries.forEachIndexed { index, entry ->
                Row(
                    row(index)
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
    val (scroll, row) = rememberMenuScroll(highlighted)
    Column(
        modifier
            // It floats down from its control, in a few steps.
            .floatDown()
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
        // A long menu (every console) scrolls under its title bar.
        Column(Modifier.weight(1f, fill = false).verticalScroll(scroll).padding(6.dp)) {
            entries.forEachIndexed { index, entry ->
                val on = index == highlighted
                Row(
                    row(index)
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
 * The console showing: its header (its name, a button that drops down the list of consoles, and its
 * sort order) over its games in a carousel as large as the page allows. A new console's games rise
 * into place from the middle out, and its name types out (Retro).
 */
@Composable
private fun GroupList(
    group: GameGroup,
    pager: PagerState,
    view: LibraryView,
    /** The D-pad is on the games (not on a bar or the header). */
    active: Boolean,
    consoleFocused: Boolean,
    sortFocused: Boolean,
    showTitles: Boolean,
    square: Boolean,
    accent: Color,
    onTouched: () -> Unit,
    onConsoleClick: () -> Unit,
    onSortClick: () -> Unit,
    /** Report where the name button and the sort order are, so their menus open under them. */
    onConsolePlaced: (MenuAnchor) -> Unit,
    onSortPlaced: (MenuAnchor) -> Unit,
    onLaunch: (Game) -> Unit,
    /** Holding a game (a long press) opens its info. */
    onHold: (Game) -> Unit,
    modifier: Modifier = Modifier,
) {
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
        Column(Modifier.fillMaxSize()) {
            GroupHeader(
                group = group,
                lit = active || consoleFocused || sortFocused,
                consoleFocused = consoleFocused,
                sortFocused = sortFocused,
                accent = accent,
                onConsoleClick = onConsoleClick,
                onSortClick = onSortClick,
                onConsolePlaced = onConsolePlaced,
                onSortPlaced = onSortPlaced,
                // The arrow lines up with the first cover.
                modifier = Modifier.fillMaxWidth().height(headerHeight).padding(start = margin - 4.dp, end = margin),
            )
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                // A composition of its own for every console (and view), so its games rise in afresh.
                key(view, group.id) {
                    GroupRow(
                        games = group.games,
                        pager = pager,
                        focused = active,
                        coverWidth = coverWidth,
                        coverHeight = coverHeight,
                        sidePadding = sidePadding,
                        showTitles = showTitles,
                        entrance = rememberEntrance(),
                        onFocus = onTouched,
                        onLaunch = onLaunch,
                        onHold = onHold,
                    )
                }
            }
        }
    }
}

/**
 * The console's name, a button (with the arrow it has always had) that drops down the list of the
 * view's consoles, then its sort order. While the D-pad is on one of them it shows: the name as a
 * marigold tag with the moving brackets (Retro) or outlined (Modern), the sort order as a focused
 * button. [lit]: the console has the D-pad somewhere, so its name shows in full colour.
 */
@Composable
private fun GroupHeader(
    group: GameGroup,
    lit: Boolean,
    consoleFocused: Boolean,
    sortFocused: Boolean,
    accent: Color,
    onConsoleClick: () -> Unit,
    onSortClick: () -> Unit,
    onConsolePlaced: (MenuAnchor) -> Unit,
    onSortPlaced: (MenuAnchor) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (LocalRetro.current) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            val nameColor = when {
                consoleFocused -> RetroTheme.Ink
                lit -> RetroTheme.Deep
                else -> RetroTheme.DeepSoft
            }
            Row(
                Modifier
                    .onGloballyPositioned { onConsolePlaced(it.toAnchor()) }
                    .focusBrackets({ consoleFocused })
                    .clickable(interactionSource = null, indication = null, onClick = onConsoleClick)
                    .then(
                        if (consoleFocused) Modifier.pixelPanel(fill = RetroTheme.Marigold, outline = Color(0xFFD98B14), unit = 2.dp)
                        else Modifier.padding(2.dp),
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelIcon(PixelIcons.ArrowDown, if (consoleFocused) RetroTheme.Ink else RetroTheme.Tomato, Modifier.size(width = 14.dp, height = 14.dp))
                ConsoleIcon(group.id, nameColor, Modifier.padding(start = 12.dp), cell = 3.dp)
                ThemedTitle(group.title.uppercase(), groupTitleStyle(), nameColor, Modifier.padding(start = 12.dp))
            }
            SortChip(
                order = group.sort,
                focused = sortFocused,
                accent = accent,
                onClick = onSortClick,
                modifier = Modifier.padding(start = 12.dp).onGloballyPositioned { onSortPlaced(it.toAnchor()) },
            )
        }
        return
    }
    val textColor = if (lit) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .onGloballyPositioned { onConsolePlaced(it.toAnchor()) }
                .clip(CircleShape)
                .background(if (consoleFocused) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                .border(2.dp, if (consoleFocused) accent else Color.Transparent, CircleShape)
                .clickable(onClick = onConsoleClick)
                .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Choose a console", tint = textColor)
            Text(
                group.title,
                style = MaterialTheme.typography.titleMedium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        SortChip(
            order = group.sort,
            focused = sortFocused,
            accent = accent,
            onClick = onSortClick,
            modifier = Modifier.padding(start = 8.dp).onGloballyPositioned { onSortPlaced(it.toAnchor()) },
        )
    }
}

/** The console's sort order next to its name. Tapping it opens the list of orders. */
@Composable
private fun SortChip(order: SortOrder, onClick: () -> Unit, modifier: Modifier = Modifier, focused: Boolean = false, accent: Color = Color.Unspecified) {
    if (LocalRetro.current) {
        RetroButton(onClick = onClick, modifier = modifier, height = 34.dp, focused = focused) { color ->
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
        border = if (focused) BorderStroke(3.dp, accent) else null,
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
 * shrink and fade with their distance from it. It loops, so there are games on both sides of the
 * first one too. While the D-pad is elsewhere it steps back a little as a whole. When the console
 * shows ([entrance]), its covers rise into place from the middle out.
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
    entrance: Entrance,
    onFocus: () -> Unit,
    onLaunch: (Game) -> Unit,
    /** Holding a game (a long press) opens its info. */
    onHold: (Game) -> Unit,
) {
    val scope = rememberCoroutineScope()
    // Read through a State so the pager always sees the current list.
    val gamesState = rememberUpdatedState(games)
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
            // When the console shows, the middle cover rises in first, then the ones beside it. Read
            // without observing, so moving the carousel doesn't recompose every page.
            val order = remember { Snapshot.withoutReadObservation { (page - pager.currentPage).absoluteValue } }
            // Scale only. Changing alpha here would flatten the card into an offscreen layer and clip
            // its shadow at the edges.
            val scaled = Modifier.riseIn(entrance, order, distance = 60.dp).height(coverHeight).graphicsLayer {
                val scale = lerp(1f, 0.84f, distance()) * rowScale
                scaleX = scale
                scaleY = scale
                // Fully hidden (not faded), so the shadow never ends up in an offscreen layer, while
                // its copy flies out for a launch.
                val middle = distance() < 0.5f
                alpha = if (middle && launchStage.flying == game.id) 0f else 1f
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
