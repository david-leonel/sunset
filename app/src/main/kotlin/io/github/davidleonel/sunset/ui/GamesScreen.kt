package io.github.davidleonel.sunset.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key as composeKey
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import io.github.davidleonel.sunset.data.CollectionInfo
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameKind
import io.github.davidleonel.sunset.data.Emulators
import io.github.davidleonel.sunset.data.MenuStyle
import io.github.davidleonel.sunset.data.Platforms
import io.github.davidleonel.sunset.data.RomRoot
import io.github.davidleonel.sunset.data.SortOrder
import kotlin.math.absoluteValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Filter id for "all apps and shortcuts in the carousel". Platform ids never start with underscores. */
private const val ANDROID_FILTER = "__android"

/** Filter id for the "Favorites" pill. */
internal const val FAVORITES_FILTER = "__favorites"

/** Filter ids for collection pills: this prefix plus the collection id. */
internal const val COLLECTION_FILTER_PREFIX = "__collection:"

internal fun collectionFilter(id: Long): String = "$COLLECTION_FILTER_PREFIX$id"

internal fun filterLabel(id: String?, collections: List<CollectionInfo>): String = when {
    id == ANDROID_FILTER -> "Apps"
    id == FAVORITES_FILTER -> "Favorites"
    id != null && id.startsWith(COLLECTION_FILTER_PREFIX) ->
        collections.firstOrNull { collectionFilter(it.id) == id }?.name ?: "Collection"
    else -> Platforms.byId(id)?.name ?: "All"
}

/** The letter a title is filed under for the L2 / R2 jump ('#' for digits and symbols). */
internal fun letterOf(game: Game): Char =
    game.title.trim().firstOrNull()?.takeIf { it.isLetter() }?.uppercaseChar() ?: '#'

/** The games in the chosen sort order. */
internal fun List<Game>.sortedFor(order: SortOrder): List<Game> = when (order) {
    SortOrder.RECENT -> sortedWith(compareByDescending<Game> { it.lastPlayed }.thenBy { it.title.lowercase() })
    SortOrder.ALPHABETICAL -> sortedBy { it.title.lowercase() }
    SortOrder.ADDED -> sortedWith(compareByDescending<Game> { it.addedAt }.thenBy { it.title.lowercase() })
    SortOrder.PLAY_TIME -> sortedWith(compareByDescending<Game> { it.playTimeMs }.thenBy { it.title.lowercase() })
}

/**
 * L2 / R2 in A-Z order: the first game of the next letter ([direction] > 0), or the first game of the
 * current letter, and from there the first game of the previous letter ([direction] < 0).
 */
internal fun letterJumpTarget(games: List<Game>, current: Int, direction: Int): Int {
    val letter = letterOf(games[current])
    return if (direction > 0) {
        var i = current
        while (i < games.lastIndex && letterOf(games[i]) == letter) i++
        i
    } else {
        var start = current
        while (start > 0 && letterOf(games[start - 1]) == letter) start--
        if (start == current && start > 0) {
            val previous = letterOf(games[start - 1])
            start = current - 1
            while (start > 0 && letterOf(games[start - 1]) == previous) start--
        }
        start
    }
}

/** The small grey line under a title: the system for ROMs, "Android app" / "Shortcut" otherwise. */
internal fun Game.subtitle(): String = Platforms.byId(platformId)?.name ?: when (kind) {
    GameKind.APP -> "Android app"
    GameKind.SHORTCUT -> "Shortcut"
    GameKind.ROM -> ""
}

@Composable
fun GamesScreen(
    games: List<Game>?,
    hasAccess: Boolean,
    romRoots: List<RomRoot>,
    scanning: Boolean,
    swapAB: Boolean,
    showTitles: Boolean,
    menuStyle: MenuStyle,
    showDock: Boolean,
    autoHidePlatforms: Boolean,
    /** Square (1:1) covers instead of portrait (2:3). */
    squareArt: Boolean,
    /** Highlight colour of the selected palette (tile outline, dock). */
    accent: Color,
    sortOrder: SortOrder,
    /** The row of button hints along the bottom. */
    showHints: Boolean,
    /** Ids of the emulators that are installed (for the per-game emulator choice). */
    installedEmulators: Set<String>,
    onToggleFavorite: (Game) -> Unit,
    /** The user's collections; each one with games in this view gets a pill. */
    collections: List<CollectionInfo>,
    onSetInCollection: (Game, Long, Boolean) -> Unit,
    /** Creates a collection and puts the game in it. */
    onCreateCollection: (String, Game) -> Unit,
    /** Takes a game out of a collection (from that collection's own view). */
    onRemoveFromCollection: (Game, CollectionInfo) -> Unit,
    onSetGameEmulator: (Game, String?) -> Unit,
    /** Tells the background which image (hero or cover) belongs to the game in focus. */
    onFocusedArtwork: (String?) -> Unit,
    canUninstall: (Game) -> Boolean,
    onUninstall: (Game) -> Unit,
    dock: DockActions,
    /** Starts a game from the games view (with the launch animation). */
    onLaunch: (Game) -> Unit,
    /** Starts an app from the dock (no animation). */
    onLaunchApp: (Game) -> Unit,
    onRename: (Game, String) -> Unit,
    onMoveToApps: (Game) -> Unit,
    artwork: ArtworkActions,
    onOpenApps: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestAccess: () -> Unit,
    onPickFolder: () -> Unit,
    /** Counts Home presses: each one closes the open dialogs, as on other launchers. */
    homePresses: Int = 0,
) {
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Game?>(null) }
    val chipListState = rememberLazyListState()

    // Tiles view: which game is selected (by id, so it follows a game that moves up the
    // "recently played" order), and which dock item the D-pad is on (null = the tile row).
    val tilesMode = menuStyle == MenuStyle.TILES
    val dockVisible = tilesMode && showDock
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var dockFocusRaw by remember { mutableStateOf<Int?>(null) }
    var dockEditing by remember { mutableStateOf<Game?>(null) }
    var pickerOpen by remember { mutableStateOf(false) }
    val dockFocus = dockFocusRaw?.takeIf { dockVisible }?.coerceIn(0, (dock.itemCount - 1).coerceAtLeast(0))
    LaunchedEffect(homePresses) {
        if (homePresses == 0) return@LaunchedEffect
        editing = null
        dockEditing = null
        pickerOpen = false
        dockFocusRaw = null
    }

    val all = games.orEmpty()
    val platformIds = remember(all, collections) {
        val ids = all.mapNotNull { it.platformId }.distinct().sortedBy { Platforms.byId(it)?.name ?: it }
        val withApps = if (all.any { it.kind != GameKind.ROM }) ids + ANDROID_FILTER else ids
        // Collections come after Favorites, A-Z, and only while they hold something from the games view.
        val inView = all.map { it.id }.toSet()
        val collectionIds = collections.filter { c -> c.gameIds.any { it in inView } }.map { collectionFilter(it.id) }
        // The Favorites pill sits right after "All" and only exists while something is a favorite.
        val favorites = if (all.any { it.favorite }) listOf(FAVORITES_FILTER) else emptyList()
        favorites + collectionIds + withApps
    }
    val activeFilter = filter?.takeIf { it in platformIds }
    // The collection whose pill is selected, if any.
    val openCollection = collections.firstOrNull { collectionFilter(it.id) == activeFilter }
    val chipOptions = remember(platformIds) { listOf<String?>(null) + platformIds }

    // Filtered by the selected pill, then ordered by the chosen sort order.
    val shown = remember(all, activeFilter, sortOrder, collections) {
        val filtered = when {
            activeFilter == null -> all
            activeFilter == ANDROID_FILTER -> all.filter { it.kind != GameKind.ROM }
            activeFilter == FAVORITES_FILTER -> all.filter { it.favorite }
            activeFilter.startsWith(COLLECTION_FILTER_PREFIX) -> {
                val ids = collections.firstOrNull { collectionFilter(it.id) == activeFilter }?.gameIds.orEmpty()
                all.filter { it.id in ids }
            }
            else -> all.filter { it.platformId == activeFilter }
        }
        filtered.sortedFor(sortOrder)
    }

    // The list is read through a State so the pager always sees its current size, and the pager
    // state is recreated for every filter so it starts again on the first game.
    val shownState = rememberUpdatedState(shown)
    val pagerState = composeKey(activeFilter) { rememberPagerState(pageCount = { shownState.value.size }) }

    // L1 / R1 can change the filter while it is off-screen, so bring its chip into view.
    LaunchedEffect(activeFilter, chipOptions) {
        val index = chipOptions.indexOf(activeFilter)
        if (index >= 0) runCatching { chipListState.animateScrollToItem(index) }
    }

    val selectedIndex = shown.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)

    // Keep keyboard / gamepad focus on the screen so the D-pad works without touching anything.
    LaunchedEffect(editing, dockEditing, pickerOpen) {
        if (editing == null && dockEditing == null && !pickerOpen) runCatching { focus.requestFocus() }
    }

    // A different platform starts on its first game again.
    LaunchedEffect(activeFilter) { selectedId = null }

    // B / back from the dock returns to the tiles instead of leaving the screen.
    BackHandler(enabled = dockFocus != null) { dockFocusRaw = null }

    fun select(index: Int) {
        shown.getOrNull(index)?.let { selectedId = it.id }
        dockFocusRaw = null
    }

    fun move(delta: Int) {
        if (shown.isEmpty()) return
        val target = (pagerState.targetPage + delta).coerceIn(0, shown.lastIndex)
        scope.launch { pagerState.animateScrollToPage(target) }
    }

    // The blurred artwork background follows the game in focus.
    val tileArt = shown.getOrNull(selectedIndex)?.let { it.heroUri ?: it.artworkUri }
    LaunchedEffect(tilesMode, tileArt) { if (tilesMode) onFocusedArtwork(tileArt) }
    LaunchedEffect(pagerState, tilesMode) {
        if (!tilesMode) {
            snapshotFlow { shownState.value.getOrNull(pagerState.currentPage)?.let { it.heroUri ?: it.artworkUri } }
                .collect { onFocusedArtwork(it) }
        }
    }

    // L2 / R2: jump to the next / previous letter (A-Z order) or ten games ahead / back.
    var jumpLabel by remember { mutableStateOf<String?>(null) }
    var jumpPings by remember { mutableIntStateOf(0) }
    LaunchedEffect(jumpPings) {
        if (jumpPings > 0) {
            delay(900)
            jumpLabel = null
        }
    }

    fun jump(direction: Int) {
        if (shown.isEmpty()) return
        val current = (if (tilesMode) selectedIndex else pagerState.targetPage).coerceIn(0, shown.lastIndex)
        val alphabetical = sortOrder == SortOrder.ALPHABETICAL
        val target = if (alphabetical) {
            letterJumpTarget(shown, current, direction)
        } else {
            (current + direction * 10).coerceIn(0, shown.lastIndex)
        }
        if (tilesMode) select(target) else scope.launch { pagerState.scrollToPage(target) }
        jumpLabel = if (alphabetical) letterOf(shown[target]).toString() else "${target + 1} / ${shown.size}"
        jumpPings++
    }

    // With "auto-hide platform switcher" the pills appear whenever the platform is changed and fade
    // out again about two seconds after the last change.
    var chipsAwake by remember { mutableStateOf(false) }
    var chipPings by remember { mutableIntStateOf(0) }
    LaunchedEffect(chipPings) {
        if (chipPings > 0) {
            chipsAwake = true
            delay(2000)
            chipsAwake = false
        }
    }
    val chipAlpha by animateFloatAsState(
        if (!autoHidePlatforms || chipsAwake) 1f else 0f,
        animationSpec = tween(durationMillis = 400),
        label = "chipAlpha",
    )

    fun cycleFilter(step: Int) {
        val options = listOf<String?>(null) + platformIds
        val index = options.indexOf(activeFilter)
        filter = options[(index + step + options.size) % options.size]
        chipPings++
    }

    Box(
        Modifier
            .fillMaxSize()
            .focusRequester(focus)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || editing != null || dockEditing != null || pickerOpen) {
                    return@onPreviewKeyEvent false
                }
                if (event.key == Key.ButtonStart || event.key == Key.Menu) {
                    onOpenSettings()
                    return@onPreviewKeyEvent true
                }
                if (event.key == Key.ButtonSelect) {
                    onOpenApps()
                    return@onPreviewKeyEvent true
                }
                if ((event.key == Key.ButtonL2 || event.key == Key.ButtonR2) && dockFocus == null && shown.isNotEmpty()) {
                    jump(if (event.key == Key.ButtonR2) 1 else -1)
                    return@onPreviewKeyEvent true
                }
                val confirm = if (swapAB) Key.ButtonB else Key.ButtonA
                if (tilesMode) {
                    return@onPreviewKeyEvent when (event.key) {
                        Key.ButtonL1 -> { cycleFilter(-1); true }
                        Key.ButtonR1 -> { cycleFilter(1); true }
                        else -> if (dockFocus != null) {
                            // The D-pad is on the dock.
                            when (event.key) {
                                Key.DirectionLeft -> { dockFocusRaw = (dockFocus - 1).coerceAtLeast(0); true }
                                Key.DirectionRight -> { dockFocusRaw = (dockFocus + 1).coerceAtMost(dock.itemCount - 1); true }
                                Key.DirectionUp -> { dockFocusRaw = null; true }
                                Key.ButtonX, Key.ButtonY -> { dock.apps.getOrNull(dockFocus)?.let { dockEditing = it }; true }
                                confirm, Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                    when (dockFocus) {
                                        dock.appsIndex -> onOpenApps()
                                        dock.settingsIndex -> onOpenSettings()
                                        else -> {
                                            val app = dock.apps.getOrNull(dockFocus)
                                            if (app != null) onLaunchApp(app) else pickerOpen = true
                                        }
                                    }
                                    true
                                }
                                else -> false
                            }
                        } else {
                            // The D-pad is on the tiles.
                            val current = shown.getOrNull(selectedIndex)
                            when (event.key) {
                                Key.DirectionLeft -> { if (shown.isNotEmpty()) select((selectedIndex - 1).coerceAtLeast(0)); true }
                                Key.DirectionRight -> {
                                    if (shown.isNotEmpty()) select((selectedIndex + 1).coerceAtMost(shown.lastIndex))
                                    true
                                }
                                Key.DirectionDown -> if (dockVisible) { dockFocusRaw = 0; true } else false
                                Key.ButtonX, Key.ButtonY -> { current?.let { editing = it }; current != null }
                                confirm, Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                    current?.let(onLaunch)
                                    current != null
                                }
                                else -> false
                            }
                        }
                    }
                }
                if (shown.isEmpty()) return@onPreviewKeyEvent false
                val current = shown.getOrNull(pagerState.currentPage)
                when (event.key) {
                    Key.DirectionLeft -> { move(-1); true }
                    Key.DirectionRight -> { move(1); true }
                    Key.ButtonL1 -> { cycleFilter(-1); true }
                    Key.ButtonR1 -> { cycleFilter(1); true }
                    Key.ButtonX, Key.ButtonY -> { current?.let { editing = it }; true }
                    confirm, Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        current?.let(onLaunch)
                        true
                    }
                    else -> false
                }
            }
            .focusable(),
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // Top bar: platform pills on the left, Apps and settings icons on the right.
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    // Shoulder-button hints sit right next to the pills and fade with them.
                    if (showHints && platformIds.isNotEmpty()) {
                        Row(
                            Modifier.graphicsLayer { alpha = chipAlpha }.padding(end = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Hint(listOf("L1", "R1"), null)
                            Hint(listOf("L2", "R2"), "Jump")
                        }
                    }
                    Box(Modifier.weight(1f)) {
                    if (platformIds.isNotEmpty()) {
                        LazyRow(
                            state = chipListState,
                            modifier = Modifier.graphicsLayer { alpha = chipAlpha },
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            items(chipOptions, key = { it ?: "__all" }) { id ->
                                FilterChip(
                                    selected = activeFilter == id,
                                    onClick = { filter = id; chipPings++ },
                                    // Invisible pills must not catch touches.
                                    enabled = chipAlpha > 0.5f,
                                    label = { Text(filterLabel(id, collections), maxLines = 1) },
                                    leadingIcon = when {
                                        id == FAVORITES_FILTER -> {
                                            { Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                                        }
                                        id?.startsWith(COLLECTION_FILTER_PREFIX) == true -> {
                                            { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                                        }
                                        else -> null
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
                    if (LocalRetro.current) RetroLoader() else CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                // With the tiles view and its dock, these two live in the dock instead.
                if (!dockVisible) {
                    IconButton(onClick = onOpenApps) {
                        Icon(AppsIcon, contentDescription = "Apps")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            }

            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    games == null -> Unit
                    shown.isEmpty() -> EmptyState(
                        hasAccess = hasAccess,
                        romRoots = romRoots,
                        onRequestAccess = onRequestAccess,
                        onPickFolder = onPickFolder,
                        onOpenSettings = onOpenSettings,
                    )
                    tilesMode -> TileRow(
                        games = shown,
                        selectedIndex = selectedIndex,
                        active = dockFocus == null,
                        showTitles = showTitles,
                        square = squareArt,
                        accent = accent,
                        onSelect = { select(it) },
                        onLaunch = onLaunch,
                        onEdit = { editing = it },
                        modifier = Modifier.fillMaxSize(),
                    )
                    else -> {
                        val titleSpace = if (showTitles) 88.dp else 24.dp
                        // Square covers are a bit smaller than portrait ones are tall.
                        val cardHeight = (maxHeight - titleSpace).coerceAtLeast(120.dp) * (if (squareArt) 0.85f else 1f)
                        val cardWidth = if (squareArt) cardHeight else cardHeight * 2f / 3f
                        // Read maxWidth here: inside the Column below it can't be accessed implicitly.
                        val sidePadding = ((maxWidth - cardWidth) / 2).coerceAtLeast(0.dp)
                        val retro = LocalRetro.current
                        val sway = if (retro) rememberCaseSway() else null
                        val launchStage = LocalLaunchStage.current

                        Column(
                            Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            composeKey(activeFilter) {
                            // Every filter's covers rise in, the middle one first.
                            val entrance = rememberEntrance()
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = sidePadding),
                                pageSize = PageSize.Fixed(cardWidth),
                                pageSpacing = 20.dp,
                                beyondViewportPageCount = 3,
                                key = { shownState.value.getOrNull(it)?.id ?: it.toLong() },
                            ) { page ->
                                val game = shownState.value.getOrNull(page) ?: return@HorizontalPager
                                // Pages from the centred card: negative to the left, positive to the right.
                                val offset = { page - pagerState.currentPage - pagerState.currentPageOffsetFraction }
                                // 0 for the centred card, 1 for cards one page or more away.
                                val distance = { offset().absoluteValue.coerceIn(0f, 1f) }
                                val onClick: () -> Unit = {
                                    if (page == pagerState.currentPage) {
                                        onLaunch(game)
                                    } else {
                                        scope.launch { pagerState.animateScrollToPage(page) }
                                    }
                                }
                                // Read without observing, so moving the carousel doesn't recompose every page.
                                val order = remember { Snapshot.withoutReadObservation { (page - pagerState.currentPage).absoluteValue } }
                                // Scale only. Changing alpha here would flatten the card into an
                                // offscreen layer and clip its shadow at the edges.
                                val scaled = Modifier.riseIn(entrance, order, distance = 60.dp).height(cardHeight).graphicsLayer {
                                    val scale = lerp(1f, 0.84f, distance())
                                    scaleX = scale
                                    scaleY = scale
                                    // Hidden while its copy flies out for a launch (Retro).
                                    alpha = if (distance() < 0.5f && launchStage.flying == game.id) 0f else 1f
                                }
                                    // The launch animation lifts the case off from exactly here.
                                    .onGloballyPositioned { if (page == pagerState.currentPage) launchStage.report(game.id, it) }
                                if (retro) {
                                    // Retro: 3D cases, as in the Groups style.
                                    GameBox3D(
                                        game = game,
                                        angle = { caseAngle(offset()) + (sway?.value ?: 0f) * (1f - distance()) },
                                        modifier = scaled.fillMaxWidth().focusBrackets({ distance() < 0.5f }),
                                    ) {
                                        GameCard(
                                            game = game,
                                            dim = { lerp(0f, 0.45f, distance()) },
                                            highlight = { distance() < 0.5f },
                                            onClick = onClick,
                                            onLongClick = { editing = game },
                                            inCase = true,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                } else {
                                    GameCard(
                                        game = game,
                                        dim = { lerp(0f, 0.45f, distance()) },
                                        highlight = { distance() < 0.5f },
                                        onClick = onClick,
                                        onLongClick = { editing = game },
                                        modifier = scaled,
                                    )
                                }
                            }
                            }

                            if (showTitles) {
                                val current = shown.getOrNull(pagerState.currentPage)
                                if (current != null) {
                                    Column(
                                        Modifier.padding(top = 16.dp, start = 32.dp, end = 32.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        ThemedTitle(current.title, MaterialTheme.typography.titleLarge, LocalContentColor.current)
                                        Text(
                                            current.subtitle(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (dockVisible) {
                Dock(
                    dock = dock,
                    focusedIndex = dockFocus,
                    accent = accent,
                    onLaunch = onLaunchApp,
                    onEdit = { dockEditing = it },
                    onAdd = { pickerOpen = true },
                    onOpenApps = onOpenApps,
                    onOpenSettings = onOpenSettings,
                )
            }
            if (showHints) HintBar(swapAB = swapAB)
        }

        jumpLabel?.let { label ->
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
    }

    if (pickerOpen) {
        DockPickerDialog(
            candidates = dock.candidates,
            onPick = { dock.onAdd(it); pickerOpen = false },
            onDismiss = { pickerOpen = false },
        )
    }

    dockEditing?.let { app ->
        val position = dock.apps.indexOfFirst { it.id == app.id }
        DockEditDialog(
            game = app,
            canMoveLeft = position > 0,
            canMoveRight = position in 0 until dock.apps.lastIndex,
            onMove = { dock.onMove(app, it) },
            onRemove = { dock.onRemove(app) },
            onDismiss = { dockEditing = null },
        )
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GameCard(
    game: Game,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    dim: () -> Float,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.extraLarge,
    /**
     * Retro theme: the selected cover, framed in tomato with moving corner brackets. Read while
     * drawing, so it may change every frame.
     */
    highlight: () -> Boolean = { false },
    /** The front of a [GameBox3D]: the case draws the shadow and the focus brackets itself. */
    inCase: Boolean = false,
) {
    val scrim = MaterialTheme.colorScheme.surface
    val retro = LocalRetro.current
    // Retro: pixel corners, a solid frame and a hard shadow instead of rounded corners and a soft one.
    // A case's front has square corners, so it meets the spine and the edge.
    val cardShape = when {
        retro && inCase -> RectangleShape
        retro -> RetroCardShape
        else -> shape
    }
    Surface(
        // Retro: the moving corner brackets around the selected cover are the focus animation.
        modifier = modifier
            .fillMaxWidth()
            .then(if (retro && !inCase) Modifier.focusBrackets(highlight).hardShadow(cardShape, 6.dp) else Modifier),
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = if (retro) 0.dp else 4.dp,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .then(
                    if (retro) Modifier.pixelFrame(cardShape, 4.dp) { if (highlight()) RetroTheme.Tomato else RetroTheme.Khaki }
                    else Modifier,
                )
                // Fades cards that aren't in focus by painting the background colour over them.
                .drawWithContent {
                    drawContent()
                    val amount = dim()
                    if (amount > 0f) drawRect(scrim, alpha = amount)
                },
        ) {
            // Only shown for games without artwork (or whose artwork file can't be read), so a cover
            // that is still loading never flashes the title first.
            var artworkFailed by remember(game.artworkUri) { mutableStateOf(false) }
            if (game.artworkUri == null || artworkFailed) BoxWithConstraints(Modifier.fillMaxSize()) {
                // Small covers (the Home view's rows) get smaller type, so words aren't broken up.
                val small = maxWidth < 124.dp
                Column(
                    Modifier.fillMaxSize().padding(if (small) 8.dp else 16.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (game.kind != GameKind.ROM) {
                        EntryIcon(game, size = if (small) 44.dp else 64.dp)
                        Spacer(Modifier.height(if (small) 8.dp else 12.dp))
                    }
                    Text(
                        game.subtitle(),
                        style = if (small) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        game.title,
                        style = if (small) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = if (small) 4.dp else 8.dp),
                    )
                }
            }
            if (game.artworkUri != null) {
                CoverImage(
                    uri = game.artworkUri,
                    contentDescription = game.title,
                    modifier = Modifier.fillMaxSize(),
                    onFailed = { artworkFailed = true },
                )
            }
            if (game.favorite && retro) {
                // A pixel heart, like a life in an old game.
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(30.dp)
                        .pixelPanel(fill = RetroTheme.Paper, outline = RetroTheme.Khaki, unit = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    PixelIcon(PixelIcons.Heart, RetroTheme.Tomato, Modifier.size(width = 21.dp, height = 18.dp))
                }
            } else if (game.favorite) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Star, contentDescription = "Favorite", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

private data class EmptyContent(
    val title: String,
    val body: String,
    val button: String,
    val onClick: () -> Unit,
)

@Composable
internal fun EmptyState(
    hasAccess: Boolean,
    romRoots: List<RomRoot>,
    onRequestAccess: () -> Unit,
    onPickFolder: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val content = when {
        !hasAccess -> EmptyContent(
            title = "Allow access to your files",
            body = "Sunset needs \"All files access\" to read your ROM folder and hand games to emulators.",
            button = "Open permission settings",
            onClick = onRequestAccess,
        )
        romRoots.isEmpty() -> EmptyContent(
            title = "Choose your ROM folder",
            body = "Pick the folder that contains one subfolder per system, like psp, gc or snes.",
            button = "Choose folder",
            onClick = onPickFolder,
        )
        else -> EmptyContent(
            title = "No games found",
            body = "Nothing recognised in ${romRoots.joinToString { it.path }}. Put ROMs in one folder per system (psp, gc, snes, ...).",
            button = "Open settings",
            onClick = onOpenSettings,
        )
    }
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(content.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(
            content.body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp, bottom = 24.dp),
        )
        Button(onClick = content.onClick) { Text(content.button) }
    }
}

/**
 * The row of button hints along the bottom of the games view. It can be switched off in Settings.
 * The confirm button shows as B when A and B are swapped.
 */
@Composable
internal fun HintBar(
    swapAB: Boolean,
    modifier: Modifier = Modifier,
    /** Groups menu style: Y opens the console's sort menu. */
    consoleMenu: Boolean = false,
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Face buttons bottom left, Select / Start bottom right, like on the device itself.
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Hint(listOf(if (swapAB) "B" else "A"), "Launch")
            // Groups: holding the same button opens the game info.
            if (consoleMenu) Hint(listOf(if (swapAB) "Hold B" else "Hold A"), "Info")
            Hint(listOf("X"), "Edit")
            if (consoleMenu) Hint(listOf("Y"), "Sort")
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Hint(listOf("Select"), "Apps")
            Hint(listOf("Start"), "Settings")
        }
    }
}

@Composable
internal fun Hint(keys: List<String>, label: String?) {
    val retro = LocalRetro.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        keys.forEach { key ->
            // Retro: a paper key cap with its name in the arcade font, like START and SELECT on a pixel UI kit.
            if (retro) Box(
                Modifier
                    .pixelPanel(fill = RetroTheme.Paper, outline = RetroTheme.Khaki, unit = 2.dp, light = Color.White, dark = Color(0xFFEFE2AE))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(key.uppercase(), style = RetroTheme.label(8), color = RetroTheme.Deep, maxLines = 1)
            } else Box(
                Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.9f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(key, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            }
        }
        if (label != null) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.padding(start = 2.dp),
            )
        }
    }
}
