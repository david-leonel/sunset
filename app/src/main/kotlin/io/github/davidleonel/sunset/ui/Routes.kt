package io.github.davidleonel.sunset.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameKind
import io.github.davidleonel.sunset.data.HomeApp
import io.github.davidleonel.sunset.data.MenuStyle
import io.github.davidleonel.sunset.data.StorageAccess
import io.github.davidleonel.sunset.viewmodel.AppsViewModel
import io.github.davidleonel.sunset.viewmodel.GamesViewModel
import io.github.davidleonel.sunset.viewmodel.SettingsViewModel
import io.github.davidleonel.sunset.viewmodel.SetupViewModel

/*
 * Each screen's route: it gets the screen's view model, reads what the screen shows from it, and
 * hands the screen plain values and callbacks. The screens themselves don't know the view models.
 */

/** Opens Android's folder picker; [onPicked] gets the folder. */
@Composable
private fun rememberFolderPicker(onPicked: (Uri) -> Unit): () -> Unit {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) onPicked(uri) }
    return { picker.launch(null) }
}

/** Asks for "All files access" (Android 11 and up: its settings page); [onDone] runs when it might have changed. */
@Composable
private fun rememberAccessRequest(onDone: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val legacy = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onDone() }
    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.startActivity(StorageAccess.allFilesSettingsIntent(context))
        } else {
            legacy.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }
}

@Composable
fun GamesRoute(
    libraryView: LibraryView,
    onViewChange: (LibraryView) -> Unit,
    accent: Color,
    homePresses: Int,
    onLaunch: (Game) -> Unit,
    onFocusedArtwork: (String?) -> Unit,
    onOpenApps: () -> Unit,
    onOpenSettings: () -> Unit,
    vm: GamesViewModel = viewModel(),
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val entries by vm.games.collectAsStateWithLifecycle()
    val collections by vm.collections.collectAsStateWithLifecycle()
    val device by vm.device.collectAsStateWithLifecycle()
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    val artworkStatus by vm.artworkStatus.collectAsStateWithLifecycle()
    val raGames by vm.raGames.collectAsStateWithLifecycle()
    val esDe by vm.esDe.collectAsStateWithLifecycle()
    // The empty games view offers both.
    val pickFolder = rememberFolderPicker(vm::onFolderPicked)
    val requestAccess = rememberAccessRequest(vm::checkAccess)

    val inGames = remember(entries) { entries?.filter { it.inGames } }
    val apps = remember(entries) { entries.orEmpty().filter { !it.inGames && !it.hidden && it.kind != GameKind.ROM } }

    // RetroAchievements, once the user signed in.
    val raUser = settings.raUser
    val achievements = remember(raUser) {
        if (raUser != null) {
            AchievementsActions(load = vm::achievements, supports = vm::supportsAchievements, summary = vm::achievementSummary)
        } else {
            null
        }
    }
    // Descriptions and videos, from ES-DE's data on the device, or from ScreenScraper once this build
    // can use it and the user has signed in.
    val hasEsDe = esDe.folder != null
    val screenScraperUser = settings.screenScraperUser
    val details = remember(screenScraperUser, hasEsDe) {
        if (hasEsDe || (vm.screenScraperAvailable && screenScraperUser != null)) {
            DetailsActions(details = vm::details, video = vm::video, media = vm::media)
        } else {
            null
        }
    }
    // Manuals and the pictures of box and disc; manuals the user has work without ScreenScraper.
    val case = remember { CaseActions(hasManual = vm::hasManual, manual = vm::manual, cachedMedia = vm::cachedMedia) }
    val artwork = remember(settings.hasSteamGridDbKey, settings.squareArt) {
        ArtworkActions(
            hasKey = settings.hasSteamGridDbKey,
            square = settings.squareArt,
            search = { vm.searchArtwork(it) },
            grids = { vm.artworkGrids(it) },
            apply = vm::applyArtwork,
            applyLocal = vm::applyLocalArtwork,
            clear = vm::clearArtwork,
        )
    }
    val dockIds = settings.dockIds
    val dock = remember(entries, dockIds) {
        val byId = entries.orEmpty().associateBy { it.id }
        DockActions(
            apps = dockIds.mapNotNull { id -> byId[id]?.takeIf { it.kind != GameKind.ROM } },
            candidates = entries.orEmpty().filter { it.kind != GameKind.ROM && it.id !in dockIds }.sortedBy { it.title.lowercase() },
            onAdd = vm::addToDock,
            onRemove = vm::removeFromDock,
            onMove = vm::moveInDock,
        )
    }

    if (settings.menuStyle == MenuStyle.GROUPS) {
        GroupsScreen(
            games = inGames,
            view = libraryView,
            onViewChange = onViewChange,
            hasAccess = device.hasAccess,
            romRoots = settings.romRoots,
            scanning = scanning || artworkStatus != null,
            swapAB = settings.swapAB,
            showTitles = settings.showTitles,
            squareArt = settings.squareArt,
            accent = accent,
            sortOrder = settings.sortOrder,
            groupSorts = settings.groupSorts,
            onGroupSort = vm::setGroupSort,
            showHints = settings.showHints,
            installedEmulators = device.installedEmulators,
            onToggleFavorite = vm::toggleFavorite,
            collections = collections,
            onSetInCollection = vm::setInCollection,
            onCreateCollection = { name, game -> vm.createCollection(name, game) },
            onRemoveFromCollection = vm::removeFromCollection,
            onSetGameEmulator = vm::setGameEmulator,
            onFocusedArtwork = onFocusedArtwork,
            canUninstall = vm::canUninstall,
            onUninstall = vm::uninstall,
            onLaunch = onLaunch,
            onRename = vm::rename,
            onMoveToApps = vm::moveToApps,
            artwork = artwork,
            onOpenApps = onOpenApps,
            onOpenSettings = onOpenSettings,
            onRequestAccess = requestAccess,
            onPickFolder = pickFolder,
            onRescan = vm::rescan,
            apps = apps,
            onLaunchApp = vm::launchApp,
            onAddToGames = vm::moveToGames,
            onHideApp = vm::hideApp,
            onRemoveShortcut = vm::removeShortcut,
            details = details,
            emulatorChoices = settings.emulatorChoices,
            homePresses = homePresses,
            achievements = achievements,
            raGames = raGames,
            case = case,
            milestonesSeen = settings.milestonesSeen,
            onMilestonesSeen = vm::markMilestonesSeen,
        )
    } else {
        GamesScreen(
            games = inGames,
            hasAccess = device.hasAccess,
            romRoots = settings.romRoots,
            scanning = scanning || artworkStatus != null,
            swapAB = settings.swapAB,
            showTitles = settings.showTitles,
            menuStyle = settings.menuStyle,
            showDock = settings.showDock,
            autoHidePlatforms = settings.autoHidePlatforms,
            squareArt = settings.squareArt,
            accent = accent,
            sortOrder = settings.sortOrder,
            showHints = settings.showHints,
            installedEmulators = device.installedEmulators,
            onToggleFavorite = vm::toggleFavorite,
            collections = collections,
            onSetInCollection = vm::setInCollection,
            onCreateCollection = { name, game -> vm.createCollection(name, game) },
            onRemoveFromCollection = vm::removeFromCollection,
            onSetGameEmulator = vm::setGameEmulator,
            onFocusedArtwork = onFocusedArtwork,
            canUninstall = vm::canUninstall,
            onUninstall = vm::uninstall,
            dock = dock,
            onLaunch = onLaunch,
            onLaunchApp = vm::launchApp,
            onRename = vm::rename,
            onMoveToApps = vm::moveToApps,
            artwork = artwork,
            onOpenApps = onOpenApps,
            onOpenSettings = onOpenSettings,
            onRequestAccess = requestAccess,
            onPickFolder = pickFolder,
            homePresses = homePresses,
        )
    }
}

@Composable
fun AppsRoute(onBack: () -> Unit, onOpenSettings: () -> Unit, vm: AppsViewModel = viewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    AppsScreen(
        apps = apps,
        swapAB = settings.swapAB,
        onLaunch = vm::launch,
        onAddToGames = vm::moveToGames,
        onHide = vm::hide,
        canUninstall = vm::canUninstall,
        onUninstall = vm::uninstall,
        onRemoveShortcut = vm::removeShortcut,
        onBack = onBack,
        onOpenSettings = onOpenSettings,
    )
}

@Composable
fun SetupRoute(previewArtwork: String?, onFinished: () -> Unit, vm: SetupViewModel = viewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val device by vm.device.collectAsStateWithLifecycle()
    val pickFolder = rememberFolderPicker(vm::onFolderPicked)
    val requestAccess = rememberAccessRequest(vm::checkAccess)
    SetupScreen(
        appTheme = settings.appTheme,
        onAppTheme = vm::setAppTheme,
        animateBackground = settings.animateBackground,
        menuStyle = settings.menuStyle,
        showTitles = settings.showTitles,
        autoHidePlatforms = settings.autoHidePlatforms,
        squareArt = settings.squareArt,
        backgroundStyle = settings.backgroundStyle,
        backgroundPalette = settings.backgroundPalette,
        sortOrder = settings.sortOrder,
        showHints = settings.showHints,
        artBlur = settings.artBlur,
        artDim = settings.artDim,
        previewArtwork = previewArtwork,
        onSortOrder = vm::setSortOrder,
        onShowHints = vm::setShowHints,
        onArtBlur = vm::setArtBlur,
        onArtDim = vm::setArtDim,
        hasAccess = device.hasAccess,
        romRoots = settings.romRoots,
        hasApiKey = settings.hasSteamGridDbKey,
        canExit = settings.setupDone,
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
            vm.finish()
            onFinished()
        },
    )
}

@Composable
fun SettingsRoute(
    previewArtwork: String?,
    onBack: () -> Unit,
    onRunSetup: () -> Unit,
    onMessage: (String) -> Unit,
    vm: SettingsViewModel = viewModel(),
) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val device by vm.device.collectAsStateWithLifecycle()
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    val artworkStatus by vm.artworkStatus.collectAsStateWithLifecycle()
    val hiddenApps by vm.hiddenApps.collectAsStateWithLifecycle()
    val collections by vm.collections.collectAsStateWithLifecycle()
    val savedDetails by vm.savedDetails.collectAsStateWithLifecycle()
    val esDe by vm.esDe.collectAsStateWithLifecycle()
    val definitions by vm.definitions.collectAsStateWithLifecycle()

    val pickFolder = rememberFolderPicker(vm::onFolderPicked)
    val pickEsDeFolder = rememberFolderPicker(vm::onEsDeFolderPicked)
    val requestAccess = rememberAccessRequest(vm::checkAccess)
    val backupWriter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }
    val backupReader = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.restoreBackup(uri)
    }
    // Android's own dialog (or its settings page), which answers back, so the setting updates at once.
    val homeApp = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { vm.refreshDevice() }

    SettingsScreen(
        romRoots = settings.romRoots,
        hasAccess = device.hasAccess,
        scanning = scanning,
        choices = settings.emulatorChoices,
        installed = device.installedEmulators,
        swapAB = settings.swapAB,
        showTitles = settings.showTitles,
        isDefaultHome = device.isDefaultHome,
        hasApiKey = settings.hasSteamGridDbKey,
        artworkStatus = artworkStatus,
        hiddenApps = hiddenApps,
        appTheme = settings.appTheme,
        onAppTheme = vm::setAppTheme,
        menuStyle = settings.menuStyle,
        showDock = settings.showDock,
        autoHidePlatforms = settings.autoHidePlatforms,
        onAutoHidePlatforms = vm::setAutoHidePlatforms,
        onRunSetup = onRunSetup,
        onMenuStyle = vm::setMenuStyle,
        onShowDock = vm::setShowDock,
        squareArt = settings.squareArt,
        onSquareArt = vm::setSquareArt,
        backgroundStyle = settings.backgroundStyle,
        backgroundPalette = settings.backgroundPalette,
        animateBackground = settings.animateBackground,
        onBackgroundStyle = vm::setBackgroundStyle,
        onBackgroundPalette = vm::setBackgroundPalette,
        onAnimateBackground = vm::setAnimateBackground,
        onBack = onBack,
        onPickFolder = pickFolder,
        onRemoveRoot = vm::removeRoot,
        onRequestAccess = requestAccess,
        onChangeHomeApp = { runCatching { homeApp.launch(HomeApp.changeIntent(context)) } },
        onUnhideApp = vm::unhideApp,
        onSetApiKey = vm::setApiKey,
        onFetchArtwork = vm::fetchArtwork,
        onRescan = vm::rescan,
        onSelectEmulator = vm::setEmulator,
        onSwapAB = vm::setSwapAB,
        onShowTitles = vm::setShowTitles,
        sortOrder = settings.sortOrder,
        onSortOrder = vm::setSortOrder,
        showHints = settings.showHints,
        onShowHints = vm::setShowHints,
        artBlur = settings.artBlur,
        artDim = settings.artDim,
        onArtBlur = vm::setArtBlur,
        onArtDim = vm::setArtDim,
        previewArtwork = previewArtwork,
        onBackup = { backupWriter.launch("Sunset-backup.zip") },
        onRestore = { backupReader.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
        onCopyDebugInfo = {
            val clipboard = context.getSystemService(ClipboardManager::class.java)
            clipboard?.setPrimaryClip(ClipData.newPlainText("Sunset debug info", vm.debugInfo()))
            onMessage("Debug info copied")
        },
        collections = collections,
        onCreateCollection = vm::createCollection,
        onRenameCollection = vm::renameCollection,
        onDeleteCollection = vm::deleteCollection,
        screenScraperAvailable = vm.screenScraperAvailable,
        screenScraperUser = settings.screenScraperUser,
        onSetScreenScraperAccount = vm::setScreenScraperAccount,
        gameVideos = settings.gameVideos,
        onGameVideos = vm::setGameVideos,
        savedDetails = savedDetails,
        onRefreshSavedDetails = vm::refreshSavedDetails,
        onClearSavedDetails = vm::clearSavedDetails,
        esDe = esDe,
        onEsDeAutomatic = { vm.setEsDeFolder(automatic = true) },
        onEsDeOff = { vm.setEsDeFolder(automatic = false) },
        onPickEsDeFolder = pickEsDeFolder,
        definitions = definitions,
        sounds = settings.sounds,
        onSounds = vm::setSounds,
        soundVolume = settings.soundVolume,
        onSoundVolume = vm::setSoundVolume,
        vibration = settings.vibration,
        onVibration = vm::setVibration,
        raUser = settings.raUser,
        onSetRaAccount = vm::setRetroAchievementsAccount,
    )
}
