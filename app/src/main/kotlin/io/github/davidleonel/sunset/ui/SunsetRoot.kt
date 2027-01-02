package io.github.davidleonel.sunset.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import io.github.davidleonel.sunset.MainViewModel
import io.github.davidleonel.sunset.data.AppTheme
import io.github.davidleonel.sunset.data.BackgroundStyle
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameKind
import io.github.davidleonel.sunset.data.GameMedia
import io.github.davidleonel.sunset.data.HomeApp
import io.github.davidleonel.sunset.data.MenuStyle
import io.github.davidleonel.sunset.data.StorageAccess

private enum class Screen { Games, Apps, Settings, Setup }

@Composable
fun SunsetRoot(vm: MainViewModel = viewModel()) {
    val context = LocalContext.current
    var screen by rememberSaveable { mutableStateOf(Screen.Games) }
    // The view picked in the Groups menu style's top bar. Starts on Emulation every time the app starts.
    var libraryView by rememberSaveable { mutableStateOf(LibraryView.EMULATION) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val entries by vm.games.collectAsStateWithLifecycle()
    val romRoots by vm.romRoots.collectAsStateWithLifecycle()
    val hasAccess by vm.hasAccess.collectAsStateWithLifecycle()
    val isDefaultHome by vm.isDefaultHome.collectAsStateWithLifecycle()
    val hasApiKey by vm.hasApiKey.collectAsStateWithLifecycle()
    val artworkStatus by vm.artworkStatus.collectAsStateWithLifecycle()
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    val installed by vm.installed.collectAsStateWithLifecycle()
    val choices by vm.choices.collectAsStateWithLifecycle()
    val swapAB by vm.swapAB.collectAsStateWithLifecycle()
    val showTitles by vm.showTitles.collectAsStateWithLifecycle()
    val menuStyle by vm.menuStyle.collectAsStateWithLifecycle()
    val appTheme by vm.appTheme.collectAsStateWithLifecycle()
    val showDock by vm.showDock.collectAsStateWithLifecycle()
    val setupDone by vm.setupDone.collectAsStateWithLifecycle()
    val autoHidePlatforms by vm.autoHidePlatforms.collectAsStateWithLifecycle()
    val squareArt by vm.squareArt.collectAsStateWithLifecycle()
    val dockIds by vm.dockIds.collectAsStateWithLifecycle()
    val backgroundStyle by vm.backgroundStyle.collectAsStateWithLifecycle()
    val backgroundPalette by vm.backgroundPalette.collectAsStateWithLifecycle()
    val animateBackground by vm.animateBackground.collectAsStateWithLifecycle()
    val sortOrder by vm.sortOrder.collectAsStateWithLifecycle()
    val showHints by vm.showHints.collectAsStateWithLifecycle()
    val artBlur by vm.artBlur.collectAsStateWithLifecycle()
    val artDim by vm.artDim.collectAsStateWithLifecycle()
    val collections by vm.collections.collectAsStateWithLifecycle()
    val collapsedGroups by vm.collapsedGroups.collectAsStateWithLifecycle()
    val groupSorts by vm.groupSorts.collectAsStateWithLifecycle()
    val screenScraperUser by vm.screenScraperUser.collectAsStateWithLifecycle()
    val gameVideos by vm.gameVideos.collectAsStateWithLifecycle()
    val savedDetails by vm.savedDetails.collectAsStateWithLifecycle()
    val sounds by vm.sounds.collectAsStateWithLifecycle()
    val soundVolume by vm.soundVolume.collectAsStateWithLifecycle()
    val vibration by vm.vibration.collectAsStateWithLifecycle()
    val raUser by vm.raUser.collectAsStateWithLifecycle()
    val raGames by vm.raGames.collectAsStateWithLifecycle()
    // RetroAchievements, once the user signed in.
    val achievementsActions = remember(raUser) {
        if (raUser != null) AchievementsActions(load = vm::gameAchievements, supports = vm::supportsAchievements) else null
    }

    // Descriptions and videos, from ES-DE's data on the device, or from ScreenScraper once this build
    // can use it and the user has signed in. The Retro theme shows them as you browse; both themes
    // show them in the game info.
    val esDe by vm.esDe.collectAsStateWithLifecycle()
    val hasEsDe = esDe.folder != null
    val detailsActions = remember(screenScraperUser, hasEsDe) {
        if (hasEsDe || (vm.screenScraperAvailable && screenScraperUser != null)) {
            DetailsActions(details = vm::gameDetails, video = vm::gameVideo, media = vm::gameMedia)
        } else {
            null
        }
    }
    // Manuals and the pictures of box and disc; manuals the user has work without ScreenScraper.
    val caseActions = remember { CaseActions(hasManual = vm::hasManual, manual = vm::gameManual, cachedMedia = vm::cachedGameMedia) }

    // The image behind the games: the one in focus (reported by the games view), or the first one
    // there is, so the Apps page and the previews in Settings and Setup have something to show.
    var focusedArtwork by remember { mutableStateOf<String?>(null) }
    val previewArtwork = focusedArtwork ?: inGamesFirstArtwork(entries)

    // The carousel shows everything with inGames = true, the Apps page the rest (minus hidden).
    val inGames = remember(entries) { entries?.filter { it.inGames } }
    val appEntries = remember(entries) {
        entries.orEmpty().filter { !it.inGames && !it.hidden && it.kind != GameKind.ROM }
    }
    val hiddenApps = remember(entries) {
        entries.orEmpty()
            .filter { !it.inGames && it.hidden && it.kind != GameKind.ROM }
            .sortedBy { it.title.lowercase() }
    }

    // The dock holds apps and shortcuts only, in the order the user placed them. Apps that were
    // uninstalled since simply drop out.
    val dockActions = remember(entries, dockIds) {
        val byId = entries.orEmpty().associateBy { it.id }
        DockActions(
            apps = dockIds.mapNotNull { id -> byId[id]?.takeIf { it.kind != GameKind.ROM } },
            candidates = entries.orEmpty()
                .filter { it.kind != GameKind.ROM && it.id !in dockIds }
                .sortedBy { it.title.lowercase() },
            onAdd = vm::addToDock,
            onRemove = vm::removeFromDock,
            onMove = vm::moveInDock,
        )
    }

    val artworkActions = remember(hasApiKey, squareArt) {
        ArtworkActions(
            hasKey = hasApiKey,
            square = squareArt,
            search = { vm.searchArtwork(it) },
            grids = { vm.artworkGrids(it) },
            apply = vm::applyArtwork,
            applyLocal = vm::applyLocalArtwork,
            clear = vm::clearArtwork,
        )
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResume() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    // The Groups menu style replaces Android's status bar with its status button, so the bar stays
    // hidden on every screen (Settings, the Apps page, the setup) instead of coming back with them.
    if (menuStyle == MenuStyle.GROUPS) HideStatusBar()

    // Home, while Sunset is the home app: back to the games view. The games screens close their
    // own overlays on the same count. The setup isn't left this way (it shows until it is done).
    val homePresses by vm.homePresses.collectAsStateWithLifecycle()
    LaunchedEffect(homePresses) { if (homePresses > 0) screen = Screen.Games }

    // This app can be the home screen, so "back" must never close it.
    BackHandler { if (screen != Screen.Games) screen = Screen.Games }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.onFolderPicked(uri)
    }
    val legacyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.onResume()
    }
    val requestAccess: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.startActivity(StorageAccess.allFilesSettingsIntent(context))
        } else {
            legacyPermission.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }
    val pickFolder: () -> Unit = { folderPicker.launch(null) }
    val esDePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.onEsDeFolderPicked(uri)
    }

    val backupWriter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }
    val backupReader = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.restoreBackup(uri)
    }
    val copyDebugInfo: () -> Unit = {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText("Sunset debug info", vm.debugInfo()))
        scope.launch { snackbar.showSnackbar("Debug info copied") }
    }
    val changeHomeApp: () -> Unit = { runCatching { context.startActivity(HomeApp.settingsIntent()) } }

    // Launch animation: the screen goes black first, then the emulator is started. If we are still
    // here a moment later the launch failed (the message says why), so the launcher comes back.
    var launching by remember { mutableStateOf(false) }
    var launchingGame by remember { mutableStateOf<Game?>(null) }
    // Retro: the case flies out and the screen dissolves first, so the emulator starts a little later.
    val launchDelay = if (appTheme == AppTheme.RETRO) 650L else 300L
    fun launchWithAnimation(game: Game) {
        if (launching) return
        Feedback.play(Cue.LAUNCH)
        launchingGame = game
        launching = true
        scope.launch {
            delay(launchDelay)
            vm.launchGame(game)
            delay(2500)
            launching = false
        }
    }
    // Once the game's window has taken over there is nothing left to cover.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { launching = false }
    BackHandler(enabled = launching) { }

    // After a cold start (for example when Android ended the launcher while a heavy game ran) the
    // screen stays black until the first covers are read, then fades in. If the process is still
    // warm (rotation, theme change) there is nothing to wait for.
    var coversReady by remember { mutableStateOf(CoverCache.isWarm()) }
    LaunchedEffect(entries) {
        val list = entries ?: return@LaunchedEffect
        val covers = list.filter { it.inGames }.mapNotNull { it.artworkUri }
        if (!coversReady) {
            withTimeoutOrNull(1500) { CoverCache.preload(covers.take(14)) }
            coversReady = true
        }
        CoverCache.preload(covers.take(80))
    }

    // The colour of the selected palette, used for the tile outline and the dock. Without a
    // background the plain device colours apply.
    val darkTheme = darkLook()
    val scheme = MaterialTheme.colorScheme
    val accent = if (backgroundStyle == BackgroundStyle.NONE || backgroundStyle == BackgroundStyle.ARTWORK) scheme.primary
    else paletteAccent(backgroundPalette, scheme, darkTheme, LocalRetro.current)

    // Surface provides the default text/icon colour (onSurface); without it they are black.
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Box(Modifier.fillMaxSize()) {
            // The first run always starts with the setup, whatever screen was remembered.
            val visible = if (!setupDone) Screen.Setup else screen
            // Settings and the setup stay plain so text and previews remain easy to read.
            if (visible != Screen.Settings && visible != Screen.Setup) {
                AppBackground(
                    backgroundStyle, backgroundPalette, animateBackground,
                    artworkUri = previewArtwork, artBlur = artBlur, artDim = artDim,
                )
            }
            Crossfade(targetState = visible, label = "screen") { current ->
                when (current) {
                    Screen.Games -> if (menuStyle == MenuStyle.GROUPS) GroupsScreen(
                        games = inGames,
                        view = libraryView,
                        onViewChange = { libraryView = it },
                        hasAccess = hasAccess,
                        romRoots = romRoots,
                        scanning = scanning || artworkStatus != null,
                        swapAB = swapAB,
                        showTitles = showTitles,
                        squareArt = squareArt,
                        accent = accent,
                        sortOrder = sortOrder,
                        groupSorts = groupSorts,
                        onGroupSort = vm::setGroupSort,
                        collapsedGroups = collapsedGroups,
                        onGroupCollapsed = vm::setGroupCollapsed,
                        showHints = showHints,
                        installedEmulators = installed,
                        onToggleFavorite = vm::toggleFavorite,
                        collections = collections,
                        onSetInCollection = vm::setInCollection,
                        onCreateCollection = { name, game -> vm.createCollection(name, game) },
                        onRemoveFromCollection = vm::removeFromCollection,
                        onSetGameEmulator = vm::setGameEmulator,
                        onFocusedArtwork = { focusedArtwork = it },
                        canUninstall = vm::canUninstall,
                        onUninstall = vm::uninstall,
                        onLaunch = { launchWithAnimation(it) },
                        onRename = vm::rename,
                        onMoveToApps = vm::moveToApps,
                        artwork = artworkActions,
                        onOpenApps = { screen = Screen.Apps },
                        onOpenSettings = { screen = Screen.Settings },
                        onRequestAccess = requestAccess,
                        onPickFolder = pickFolder,
                        onRescan = { vm.rescan(userInitiated = true) },
                        apps = appEntries,
                        onLaunchApp = vm::launchGame,
                        onAddToGames = vm::moveToGames,
                        onHideApp = vm::hideApp,
                        onRemoveShortcut = vm::removeShortcut,
                        details = detailsActions,
                        emulatorChoices = choices,
                        homePresses = homePresses,
                        achievements = achievementsActions,
                        raGames = raGames,
                        case = caseActions,
                    ) else GamesScreen(
                        games = inGames,
                        hasAccess = hasAccess,
                        romRoots = romRoots,
                        scanning = scanning || artworkStatus != null,
                        swapAB = swapAB,
                        showTitles = showTitles,
                        menuStyle = menuStyle,
                        showDock = showDock,
                        autoHidePlatforms = autoHidePlatforms,
                        squareArt = squareArt,
                        accent = accent,
                        sortOrder = sortOrder,
                        showHints = showHints,
                        installedEmulators = installed,
                        onToggleFavorite = vm::toggleFavorite,
                        collections = collections,
                        onSetInCollection = vm::setInCollection,
                        onCreateCollection = { name, game -> vm.createCollection(name, game) },
                        onRemoveFromCollection = vm::removeFromCollection,
                        onSetGameEmulator = vm::setGameEmulator,
                        onFocusedArtwork = { focusedArtwork = it },
                        canUninstall = vm::canUninstall,
                        onUninstall = vm::uninstall,
                        dock = dockActions,
                        onLaunch = { launchWithAnimation(it) },
                        onLaunchApp = vm::launchGame,
                        onRename = vm::rename,
                        onMoveToApps = vm::moveToApps,
                        artwork = artworkActions,
                        onOpenApps = { screen = Screen.Apps },
                        onOpenSettings = { screen = Screen.Settings },
                        onRequestAccess = requestAccess,
                        onPickFolder = pickFolder,
                        homePresses = homePresses,
                    )
                    Screen.Apps -> AppsScreen(
                        apps = appEntries,
                        swapAB = swapAB,
                        onLaunch = vm::launchGame,
                        onAddToGames = vm::moveToGames,
                        onHide = vm::hideApp,
                        canUninstall = vm::canUninstall,
                        onUninstall = vm::uninstall,
                        onRemoveShortcut = vm::removeShortcut,
                        onBack = { screen = Screen.Games },
                        onOpenSettings = { screen = Screen.Settings },
                    )
                    Screen.Setup -> SetupScreen(
                        appTheme = appTheme,
                        onAppTheme = vm::setAppTheme,
                        animateBackground = animateBackground,
                        menuStyle = menuStyle,
                        showTitles = showTitles,
                        autoHidePlatforms = autoHidePlatforms,
                        squareArt = squareArt,
                        backgroundStyle = backgroundStyle,
                        backgroundPalette = backgroundPalette,
                        sortOrder = sortOrder,
                        showHints = showHints,
                        artBlur = artBlur,
                        artDim = artDim,
                        previewArtwork = previewArtwork,
                        onSortOrder = vm::setSortOrder,
                        onShowHints = vm::setShowHints,
                        onArtBlur = vm::setArtBlur,
                        onArtDim = vm::setArtDim,
                        hasAccess = hasAccess,
                        romRoots = romRoots,
                        hasApiKey = hasApiKey,
                        canExit = setupDone,
                        onMenuStyle = vm::setMenuStyle,
                        onShowTitles = vm::setShowTitles,
                        onAutoHidePlatforms = vm::setAutoHidePlatforms,
                        onSquareArt = vm::setSquareArt,
                        onBackgroundStyle = vm::setBackgroundStyle,
                        onBackgroundPalette = vm::setBackgroundPalette,
                        onRequestAccess = requestAccess,
                        onPickFolder = pickFolder,
                        onSetApiKey = vm::setApiKey,
                        onFinish = {
                            vm.finishSetup()
                            screen = Screen.Games
                        },
                    )
                    Screen.Settings -> SettingsScreen(
                        romRoots = romRoots,
                        hasAccess = hasAccess,
                        scanning = scanning,
                        choices = choices,
                        installed = installed,
                        swapAB = swapAB,
                        showTitles = showTitles,
                        isDefaultHome = isDefaultHome,
                        hasApiKey = hasApiKey,
                        artworkStatus = artworkStatus,
                        hiddenApps = hiddenApps,
                        appTheme = appTheme,
                        onAppTheme = vm::setAppTheme,
                        menuStyle = menuStyle,
                        showDock = showDock,
                        autoHidePlatforms = autoHidePlatforms,
                        onAutoHidePlatforms = vm::setAutoHidePlatforms,
                        onRunSetup = { screen = Screen.Setup },
                        onMenuStyle = vm::setMenuStyle,
                        onShowDock = vm::setShowDock,
                        squareArt = squareArt,
                        onSquareArt = vm::setSquareArt,
                        backgroundStyle = backgroundStyle,
                        backgroundPalette = backgroundPalette,
                        animateBackground = animateBackground,
                        onBackgroundStyle = vm::setBackgroundStyle,
                        onBackgroundPalette = vm::setBackgroundPalette,
                        onAnimateBackground = vm::setAnimateBackground,
                        onBack = { screen = Screen.Games },
                        onPickFolder = pickFolder,
                        onRemoveRoot = vm::removeRoot,
                        onRequestAccess = requestAccess,
                        onChangeHomeApp = changeHomeApp,
                        onUnhideApp = vm::unhideApp,
                        onSetApiKey = vm::setApiKey,
                        onFetchArtwork = { vm.scrapeMissing(retryAll = true, userInitiated = true) },
                        onRescan = { vm.rescan(userInitiated = true) },
                        onSelectEmulator = vm::setEmulator,
                        onSwapAB = vm::setSwapAB,
                        onShowTitles = vm::setShowTitles,
                        sortOrder = sortOrder,
                        onSortOrder = vm::setSortOrder,
                        showHints = showHints,
                        onShowHints = vm::setShowHints,
                        artBlur = artBlur,
                        artDim = artDim,
                        onArtBlur = vm::setArtBlur,
                        onArtDim = vm::setArtDim,
                        previewArtwork = previewArtwork,
                        onBackup = { backupWriter.launch("Sunset-backup.zip") },
                        onRestore = { backupReader.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                        onCopyDebugInfo = copyDebugInfo,
                        collections = collections,
                        onCreateCollection = { vm.createCollection(it) },
                        onRenameCollection = vm::renameCollection,
                        onDeleteCollection = vm::deleteCollection,
                        screenScraperAvailable = vm.screenScraperAvailable,
                        screenScraperUser = screenScraperUser,
                        onSetScreenScraperAccount = vm::setScreenScraperAccount,
                        gameVideos = gameVideos,
                        onGameVideos = vm::setGameVideos,
                        savedDetails = savedDetails,
                        onRefreshSavedDetails = vm::refreshSavedDetails,
                        onClearSavedDetails = vm::clearSavedDetails,
                        esDe = esDe,
                        onEsDeAutomatic = { vm.setEsDeFolder(automatic = true) },
                        onEsDeOff = { vm.setEsDeFolder(automatic = false) },
                        onPickEsDeFolder = { esDePicker.launch(null) },
                        sounds = sounds,
                        onSounds = vm::setSounds,
                        soundVolume = soundVolume,
                        onSoundVolume = vm::setSoundVolume,
                        vibration = vibration,
                        onVibration = vm::setVibration,
                        raUser = raUser,
                        onSetRaAccount = vm::setRetroAchievementsAccount,
                    )
                }
            }
            if (LocalRetro.current) {
                RetroLaunchOverlay(
                    active = launching,
                    game = launchingGame,
                    discPhoto = { caseActions.cachedMedia(it, GameMedia.DISC) },
                )
            } else {
                LaunchOverlay(active = launching)
            }
            BootCurtain(visible = !coversReady)
            SnackbarHost(
                snackbar,
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
            )
        }
    }
}

/** The first hero image or cover in the games view, used when nothing is in focus yet. */
private fun inGamesFirstArtwork(entries: List<Game>?): String? =
    entries?.firstNotNullOfOrNull { game -> if (game.inGames) game.heroUri ?: game.artworkUri else null }
