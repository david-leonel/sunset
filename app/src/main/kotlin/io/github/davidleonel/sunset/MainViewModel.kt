package io.github.davidleonel.sunset

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import java.io.IOException
import android.net.Uri
import android.os.Build
import android.os.Process
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.davidleonel.sunset.data.AppInfo
import io.github.davidleonel.sunset.data.ArcadeNames
import io.github.davidleonel.sunset.data.AppSync
import io.github.davidleonel.sunset.data.Recompa
import io.github.davidleonel.sunset.data.Backup
import io.github.davidleonel.sunset.data.DebugLog
import io.github.davidleonel.sunset.data.SortOrder
import io.github.davidleonel.sunset.data.ArtworkRepository
import io.github.davidleonel.sunset.data.BackgroundPalette
import io.github.davidleonel.sunset.data.AppTheme
import io.github.davidleonel.sunset.data.BackgroundStyle
import io.github.davidleonel.sunset.data.CollectionEntry
import io.github.davidleonel.sunset.data.CollectionInfo
import io.github.davidleonel.sunset.data.DetailsResult
import io.github.davidleonel.sunset.data.DetailsSource
import io.github.davidleonel.sunset.data.EmulatorLauncher
import io.github.davidleonel.sunset.data.EsDe
import io.github.davidleonel.sunset.data.EsDeState
import io.github.davidleonel.sunset.data.GameDetails
import io.github.davidleonel.sunset.data.GameDetailsRepository
import io.github.davidleonel.sunset.data.GameMedia
import io.github.davidleonel.sunset.data.ScreenScraperClient
import io.github.davidleonel.sunset.data.ScreenScraperException
import io.github.davidleonel.sunset.data.SavedDetails
import java.io.File
import io.github.davidleonel.sunset.data.GameCollection
import io.github.davidleonel.sunset.data.Emulators
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameKind
import io.github.davidleonel.sunset.data.HomeApp
import io.github.davidleonel.sunset.data.LaunchProblem
import io.github.davidleonel.sunset.data.LibraryRepository
import io.github.davidleonel.sunset.data.MAX_DOCK_APPS
import io.github.davidleonel.sunset.data.MenuStyle
import io.github.davidleonel.sunset.data.Platforms
import io.github.davidleonel.sunset.data.PlayTracker
import io.github.davidleonel.sunset.data.RaException
import io.github.davidleonel.sunset.data.RaGame
import io.github.davidleonel.sunset.data.RaResult
import io.github.davidleonel.sunset.data.RetroAchievementsRepository
import io.github.davidleonel.sunset.data.formatPlayTime
import io.github.davidleonel.sunset.data.RomRoot
import io.github.davidleonel.sunset.data.SgdbException
import io.github.davidleonel.sunset.data.SgdbGame
import io.github.davidleonel.sunset.data.SgdbGrid
import io.github.davidleonel.sunset.data.SteamGridDbClient
import io.github.davidleonel.sunset.data.StorageAccess
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SunsetApplication
    private val prefs = app.prefs
    private val dao = app.database.gameDao()
    private val collectionDao = app.database.collectionDao()
    private val library = LibraryRepository(dao, ArcadeNames(app)::lookup)
    private val recompa = Recompa(app)
    private val appSync = AppSync(app, dao, recompa)
    private val artwork = ArtworkRepository(app, dao, prefs, recompa)
    private val backup = Backup(app, app.database, prefs)
    private val detailsDao = app.database.gameDetailsDao()
    private val details = GameDetailsRepository(app, detailsDao, prefs, viewModelScope) { game, url ->
        artwork.applyScreenScraperCover(game, url)
    }
    private val playTracker = PlayTracker(app)
    private val esde = EsDe(prefs)
    private val raDao = app.database.raGameDao()
    private val achievements = RetroAchievementsRepository(app, raDao, prefs, viewModelScope)

    /** null while the database is still loading. */
    val games: StateFlow<List<Game>?> =
        dao.observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The user's collections in A-Z order, each with the ids of its games. */
    val collections: StateFlow<List<CollectionInfo>> =
        combine(collectionDao.observeCollections(), collectionDao.observeEntries()) { collections, entries ->
            val byCollection = entries.groupBy({ it.collectionId }, { it.gameId })
            collections.map { CollectionInfo(it.id, it.name, byCollection[it.id].orEmpty().toSet()) }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _romRoots = MutableStateFlow(prefs.romRoots)
    val romRoots: StateFlow<List<RomRoot>> = _romRoots.asStateFlow()

    private val _hasAccess = MutableStateFlow(false)
    val hasAccess: StateFlow<Boolean> = _hasAccess.asStateFlow()

    /** Android only hands out app shortcuts (Peanuts Native etc.) to the default home app. */
    private val _isDefaultHome = MutableStateFlow(false)
    val isDefaultHome: StateFlow<Boolean> = _isDefaultHome.asStateFlow()

    private val _hasApiKey = MutableStateFlow(artwork.hasKey)
    val hasApiKey: StateFlow<Boolean> = _hasApiKey.asStateFlow()

    /** Text like "Fetching artwork 3/20" while the automatic lookup runs, otherwise null. */
    private val _artworkStatus = MutableStateFlow<String?>(null)
    val artworkStatus: StateFlow<String?> = _artworkStatus.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    /** Ids of emulators that are installed on this device. */
    private val _installed = MutableStateFlow<Set<String>>(emptySet())
    val installed: StateFlow<Set<String>> = _installed.asStateFlow()

    /** Explicit emulator choices: platform id -> emulator id. Missing = automatic. */
    private val _choices = MutableStateFlow(
        Platforms.all.mapNotNull { p -> prefs.emulatorFor(p.id)?.let { p.id to it } }.toMap(),
    )
    val choices: StateFlow<Map<String, String>> = _choices.asStateFlow()

    private val _swapAB = MutableStateFlow(prefs.swapAB)
    val swapAB: StateFlow<Boolean> = _swapAB.asStateFlow()

    private val _showTitles = MutableStateFlow(prefs.showTitles)
    val showTitles: StateFlow<Boolean> = _showTitles.asStateFlow()

    private val _menuStyle = MutableStateFlow(prefs.menuStyle)
    val menuStyle: StateFlow<MenuStyle> = _menuStyle.asStateFlow()

    private val _appTheme = MutableStateFlow(prefs.appTheme)
    val appTheme: StateFlow<AppTheme> = _appTheme.asStateFlow()

    private val _autoHidePlatforms = MutableStateFlow(prefs.autoHidePlatforms)
    val autoHidePlatforms: StateFlow<Boolean> = _autoHidePlatforms.asStateFlow()

    private val _setupDone = MutableStateFlow(prefs.setupDone)
    val setupDone: StateFlow<Boolean> = _setupDone.asStateFlow()

    private val _squareArt = MutableStateFlow(prefs.squareArt)
    val squareArt: StateFlow<Boolean> = _squareArt.asStateFlow()

    private val _showDock = MutableStateFlow(prefs.showDock)
    val showDock: StateFlow<Boolean> = _showDock.asStateFlow()

    private val _dockIds = MutableStateFlow(prefs.dockIds)
    val dockIds: StateFlow<List<Long>> = _dockIds.asStateFlow()

    private val _backgroundStyle = MutableStateFlow(prefs.backgroundStyle)
    val backgroundStyle: StateFlow<BackgroundStyle> = _backgroundStyle.asStateFlow()

    private val _backgroundPalette = MutableStateFlow(prefs.backgroundPalette)
    val backgroundPalette: StateFlow<BackgroundPalette> = _backgroundPalette.asStateFlow()

    private val _animateBackground = MutableStateFlow(prefs.animateBackground)
    val animateBackground: StateFlow<Boolean> = _animateBackground.asStateFlow()

    private val _sounds = MutableStateFlow(prefs.sounds)
    val sounds: StateFlow<Boolean> = _sounds.asStateFlow()

    private val _soundVolume = MutableStateFlow(prefs.soundVolume)
    val soundVolume: StateFlow<Float> = _soundVolume.asStateFlow()

    private val _vibration = MutableStateFlow(prefs.vibration)
    val vibration: StateFlow<Boolean> = _vibration.asStateFlow()

    private val _sortOrder = MutableStateFlow(prefs.sortOrder)
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    private val _collapsedGroups = MutableStateFlow(prefs.collapsedGroups)
    val collapsedGroups: StateFlow<Set<String>> = _collapsedGroups.asStateFlow()

    private val _groupSorts = MutableStateFlow(prefs.groupSorts)
    val groupSorts: StateFlow<Map<String, SortOrder>> = _groupSorts.asStateFlow()

    private val _showHints = MutableStateFlow(prefs.showHints)
    val showHints: StateFlow<Boolean> = _showHints.asStateFlow()

    private val _artBlur = MutableStateFlow(prefs.artBlur)
    val artBlur: StateFlow<Float> = _artBlur.asStateFlow()

    private val _artDim = MutableStateFlow(prefs.artDim)
    val artDim: StateFlow<Float> = _artDim.asStateFlow()

    /** Whether this build can use ScreenScraper at all (it has Sunset's developer credentials). */
    val screenScraperAvailable: Boolean = ScreenScraperClient.available

    /** The ScreenScraper account name, or null while none is set. */
    private val _screenScraperUser = MutableStateFlow(prefs.screenScraperUser)
    val screenScraperUser: StateFlow<String?> = _screenScraperUser.asStateFlow()

    private val _gameVideos = MutableStateFlow(prefs.gameVideos)
    val gameVideos: StateFlow<Boolean> = _gameVideos.asStateFlow()

    /** Games with a saved description, and the space their videos take (updated by [refreshSavedDetails]). */
    private val _savedDetails = MutableStateFlow(SavedDetails(0, 0L))
    val savedDetails: StateFlow<SavedDetails> = _savedDetails.asStateFlow()

    /** ES-DE's folder and what is in it (see [EsDe]), read again when Sunset comes back. */
    private val _esDe = MutableStateFlow(EsDeState(folder = null, wanted = null, automatic = prefs.esDeFolder == null))
    val esDe: StateFlow<EsDeState> = _esDe.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    /**
     * How many times Home was pressed while Sunset is the home app. A count rather than an event,
     * so a press that arrives while the screens aren't listening (the launcher was behind a game)
     * is still seen when they are.
     */
    private val _homePresses = MutableStateFlow(0)
    val homePresses: StateFlow<Int> = _homePresses.asStateFlow()

    fun onHomePressed() {
        _homePresses.value++
    }

    private var lastScan = 0L
    private var rescanQueued = false
    private var scraping = false
    private var scrapeQueued = false
    private var queuedReplace = false

    init {
        refreshSystemState()
        refreshEsDe()
        rescan()
        syncApps()
        scrapeMissing()
    }

    private fun say(text: String) {
        _messages.trySend(text)
    }

    private fun refreshSystemState() {
        _hasAccess.value = StorageAccess.has(app)
        _isDefaultHome.value = HomeApp.isDefault(app)
        val pm = app.packageManager
        _installed.value = Emulators.all
            .filter { EmulatorLauncher.isInstalled(pm, it.packageName) }
            .map { it.id }
            .toSet()
    }

    /** Called whenever the app comes back to the foreground. */
    fun onResume() {
        finishPlaySession()
        refreshSystemState()
        refreshEsDe()
        syncApps()
        scrapeMissing()
        if (System.currentTimeMillis() - lastScan > 30_000) rescan()
    }

    /** Back from a game: its session is over (see [PlayTracker]). */
    private fun finishPlaySession() {
        val session = playTracker.finish() ?: return
        DebugLog.add("Played game ${session.gameId} for ${formatPlayTime(session.durationMs)}")
        // Achievements may have been earned meanwhile.
        achievements.invalidate(session.gameId)
        viewModelScope.launch { dao.addPlayTime(session.gameId, session.durationMs) }
    }

    /** A game or app was started: it is played from now until Sunset is back. */
    private fun startPlaySession(game: Game) {
        playTracker.started(game.id)
        viewModelScope.launch { dao.markPlayed(game.id, System.currentTimeMillis()) }
    }

    fun rescan(userInitiated: Boolean = false) {
        if (!_hasAccess.value) return
        if (_scanning.value) {
            rescanQueued = true
            return
        }
        val roots = _romRoots.value.map { it.path }
        viewModelScope.launch {
            _scanning.value = true
            try {
                val result = library.syncRoms(roots)
                lastScan = System.currentTimeMillis()
                // ES-DE's covers and fan art first, so SteamGridDB is only asked for what is left.
                fillFromEsDe()
                if (result.added > 0 || result.removed > 0) {
                    say("Library updated: ${result.added} added, ${result.removed} removed")
                    if (result.added > 0) scrapeMissing()
                } else if (userInitiated && result.unreadable.isEmpty()) {
                    say("Library is up to date")
                }
                if (userInitiated && result.unreadable.isNotEmpty()) {
                    say("Couldn't read: ${result.unreadable.joinToString()}")
                }
            } finally {
                _scanning.value = false
                if (rescanQueued) {
                    rescanQueued = false
                    rescan()
                }
            }
        }
    }

    private fun saveRoots(roots: List<RomRoot>) {
        prefs.romRoots = roots
        _romRoots.value = roots
    }

    /** Adds the picked folder to the list of ROM folders. */
    fun onFolderPicked(uri: Uri) {
        val path = StorageAccess.treeUriToPath(uri)
        if (path == null) {
            say("That folder can't be used")
            return
        }
        // Keep access to the folder so content:// URIs can be handed to emulators that need them.
        val grantedUri = try {
            app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            uri.toString()
        } catch (e: SecurityException) {
            null
        }
        saveRoots(_romRoots.value.filter { it.path != path } + RomRoot(path, grantedUri))
        if (_hasAccess.value) rescan(userInitiated = true) else say("Grant \"All files access\" so the folder can be read")
    }

    /** Removes a ROM folder and, on the next scan, the games that came from it. */
    fun removeRoot(root: RomRoot) {
        saveRoots(_romRoots.value.filter { it.path != root.path })
        root.uri?.let {
            try {
                app.contentResolver.releasePersistableUriPermission(Uri.parse(it), Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) {
                // Nothing to release.
            }
        }
        rescan()
    }

    fun launchGame(game: Game) {
        if (game.kind != GameKind.ROM) {
            launchAndroid(game)
            return
        }
        val platform = Platforms.byId(game.platformId)
        if (game.path == null || platform == null) {
            say("Can't launch ${game.title}")
            return
        }
        // An emulator picked for this one game wins, as long as it is installed and suits the game.
        val emulator = Emulators.forGame(game, platform, _choices.value, _installed.value)
        if (emulator == null) {
            val extension = game.path.substringAfterLast('/').substringAfterLast('.', "")
            say(
                when {
                    // A recomp's "platform" is the app that plays it, so name that app.
                    platform.recomp -> "${platform.name} isn't installed"
                    // Windows: Winlator is there, but this is a .steam file, say.
                    Emulators.resolve(platform, _choices.value, _installed.value) != null ->
                        "None of the installed emulators for ${platform.name} can start .$extension files"
                    else -> "No emulator installed for ${platform.name}"
                },
            )
            return
        }
        // The ROM folder this game lives in (the most specific one if folders are nested).
        val root = _romRoots.value
            .filter { game.path.startsWith(it.path + "/") }
            .maxByOrNull { it.path.length }
        val treeUri = root?.uri?.let { Uri.parse(it) }
        try {
            app.startActivity(EmulatorLauncher.buildIntent(app, game, platform, emulator, treeUri))
            startPlaySession(game)
        } catch (e: LaunchProblem) {
            DebugLog.add("Launch stopped: ${emulator.name}: ${e.message}")
            say(e.message.orEmpty())
        } catch (e: ActivityNotFoundException) {
            DebugLog.add("Launch failed: ${emulator.name} not found for ${game.title}")
            say("${emulator.name} isn't installed or can't open this game")
        } catch (e: Exception) {
            DebugLog.add("Launch failed: ${emulator.name}: ${e.message}")
            say("Couldn't start ${emulator.name}: ${e.message}")
        }
    }

    private fun syncApps() {
        viewModelScope.launch {
            try {
                appSync.sync()
                // Recompa's catalog tells which of its apps are game ports. With a new catalog, the
                // apps are looked at again, and the ports get their covers from it.
                if (recompa.refreshIfStale()) appSync.sync()
                artwork.applyCatalogCovers()
            } catch (e: Exception) {
                // The app list is refreshed again the next time the app comes back to the foreground.
                DebugLog.add("App sync: ${e.message}")
            }
        }
    }

    /** Opens an Android app or one of its shortcuts. */
    private fun launchAndroid(game: Game) {
        val packageName = game.packageName ?: return
        try {
            if (game.kind == GameKind.SHORTCUT) {
                val shortcutId = game.shortcutId ?: return
                app.getSystemService(LauncherApps::class.java)
                    .startShortcut(packageName, shortcutId, null, null, Process.myUserHandle())
            } else {
                val intent = app.packageManager.getLaunchIntentForPackage(packageName)
                if (intent == null) {
                    say("${game.title} can't be opened")
                    return
                }
                app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            startPlaySession(game)
        } catch (e: Exception) {
            say(
                if (game.kind == GameKind.SHORTCUT) {
                    "Couldn't open the shortcut. Shortcuts only work while Sunset is the default home app"
                } else {
                    "Couldn't open ${game.title}"
                },
            )
        }
    }

    /** Shows an app or shortcut in the games carousel (and takes it off the Apps page). */
    fun moveToGames(game: Game) {
        viewModelScope.launch {
            dao.setPlacement(game.id, inGames = true, hidden = false)
            scrapeMissing()
        }
    }

    // Only the two columns change: the Game passed in may be an older copy (for example held by an
    // open dialog), and writing it back whole would undo newer play time or artwork.

    /** Puts an app or shortcut back on the Apps page. */
    fun moveToApps(game: Game) {
        viewModelScope.launch { dao.setPlacement(game.id, inGames = false, hidden = false) }
    }

    fun hideApp(game: Game) {
        viewModelScope.launch { dao.setPlacement(game.id, inGames = false, hidden = true) }
    }

    fun unhideApp(game: Game) {
        viewModelScope.launch { dao.setPlacement(game.id, inGames = game.inGames, hidden = false) }
    }

    fun removeShortcut(game: Game) {
        viewModelScope.launch {
            dao.delete(game)
            val packageName = game.packageName ?: return@launch
            val shortcutId = game.shortcutId ?: return@launch
            try {
                // Let Android know the shortcut is no longer pinned.
                val launcherApps = app.getSystemService(LauncherApps::class.java)
                val user = Process.myUserHandle()
                val query = LauncherApps.ShortcutQuery()
                    .setPackage(packageName)
                    .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
                val remaining = launcherApps.getShortcuts(query, user).orEmpty().map { it.id }.filter { it != shortcutId }
                launcherApps.pinShortcuts(packageName, remaining, user)
            } catch (e: Exception) {
                // Not the default home app, or the app is gone: nothing to unpin.
            }
        }
    }

    fun rename(game: Game, title: String) {
        val trimmed = title.trim()
        if (trimmed.isEmpty() || trimmed == game.title) return
        viewModelScope.launch {
            dao.setTitle(game.id, trimmed)
            // Found by name, so a new name is worth another ScreenScraper lookup, and another
            // RetroAchievements match for games found by name there.
            detailsDao.delete(game.id)
            if (raDao.get(game.id)?.matchedBy != "hash") raDao.delete(game.id)
            // A new title means a new lookup, unless the artwork was picked by the user.
            if (game.inGames && artwork.hasKey) {
                var lookAgain = false
                if (artwork.isAuto(game.artworkUri)) {
                    artwork.clear(game.id)
                    artwork.forgetTried(game.id)
                    lookAgain = true
                }
                if (game.heroUri != null) {
                    artwork.clearHero(game.id)
                    lookAgain = true
                }
                if (lookAgain) scrapeMissing()
            }
        }
    }

    fun toggleFavorite(game: Game) {
        viewModelScope.launch { dao.setFavorite(game.id, !game.favorite) }
    }

    /** Picks the emulator for one game, or null to go back to the platform's emulator. */
    fun setGameEmulator(game: Game, emulatorId: String?) {
        viewModelScope.launch { dao.setEmulator(game.id, emulatorId) }
    }

    // ---------------------------------------------------------------- collections

    /** The collection already called [name] (ignoring case), other than [exceptId]. */
    private fun collectionNamed(name: String, exceptId: Long? = null): CollectionInfo? =
        collections.value.firstOrNull { it.id != exceptId && it.name.equals(name, ignoreCase = true) }

    /** Creates a collection, and puts [addGame] in it straight away if given. */
    fun createCollection(name: String, addGame: Game? = null) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        collectionNamed(trimmed)?.let {
            say("There is already a collection called \"${it.name}\"")
            return
        }
        viewModelScope.launch {
            val id = collectionDao.insert(GameCollection(name = trimmed))
            if (id < 0) {
                say("There is already a collection called \"$trimmed\"")
                return@launch
            }
            if (addGame != null) collectionDao.addEntry(CollectionEntry(collectionId = id, gameId = addGame.id))
            say(if (addGame != null) "Added ${addGame.title} to $trimmed" else "Collection \"$trimmed\" created")
        }
    }

    fun renameCollection(collection: CollectionInfo, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed == collection.name) return
        collectionNamed(trimmed, exceptId = collection.id)?.let {
            say("There is already a collection called \"${it.name}\"")
            return
        }
        viewModelScope.launch { collectionDao.rename(collection.id, trimmed) }
    }

    /** Deletes the collection only. Its games stay in the library. */
    fun deleteCollection(collection: CollectionInfo) {
        viewModelScope.launch {
            collectionDao.delete(collection.id)
            say("Collection \"${collection.name}\" deleted")
        }
    }

    /** Takes a game out of one collection and says so. The game stays in the library. */
    fun removeFromCollection(game: Game, collection: CollectionInfo) {
        viewModelScope.launch {
            collectionDao.removeEntry(collection.id, game.id)
            say("Removed ${game.title} from ${collection.name}")
        }
    }

    fun setInCollection(game: Game, collectionId: Long, inCollection: Boolean) {
        viewModelScope.launch {
            if (inCollection) {
                collectionDao.addEntry(CollectionEntry(collectionId = collectionId, gameId = game.id))
            } else {
                collectionDao.removeEntry(collectionId, game.id)
            }
        }
    }

    // ---------------------------------------------------------------- artwork

    suspend fun searchArtwork(term: String): List<SgdbGame> = artwork.search(term)

    suspend fun artworkGrids(gameId: Int): List<SgdbGrid> = artwork.grids(gameId)

    fun applyArtwork(game: Game, grid: SgdbGrid) {
        viewModelScope.launch {
            try {
                artwork.apply(game, grid)
                say("Artwork updated")
            } catch (e: SgdbException) {
                say(e.message ?: "Couldn't download the artwork")
            } catch (e: IOException) {
                say("Couldn't save the artwork")
            }
        }
    }

    fun applyLocalArtwork(game: Game, uri: Uri) {
        viewModelScope.launch {
            try {
                artwork.applyLocal(game, uri)
                say("Artwork updated")
            } catch (e: IOException) {
                say("Couldn't read that image")
            }
        }
    }

    fun clearArtwork(game: Game) {
        // Removed on purpose, so ES-DE's cover doesn't come back on the next scan.
        prefs.esDeCoverSkip = prefs.esDeCoverSkip + game.id.toString()
        viewModelScope.launch { artwork.clear(game.id) }
    }

    /** Saves the API key after checking that SteamGridDB accepts it, then fetches missing artwork. */
    fun setApiKey(key: String) {
        val trimmed = key.trim()
        viewModelScope.launch {
            if (trimmed.isEmpty()) {
                prefs.steamGridDbKey = null
                _hasApiKey.value = false
                say("API key removed")
                return@launch
            }
            try {
                SteamGridDbClient(trimmed).searchGames("mario")
                say("API key saved")
            } catch (e: SgdbException) {
                if (e.authFailed) {
                    say("SteamGridDB rejected that key. Check that you copied all of it")
                    return@launch
                }
                say("Key saved, but it couldn't be checked: ${e.message}")
            }
            prefs.steamGridDbKey = trimmed
            _hasApiKey.value = true
            scrapeMissing(retryAll = true)
        }
    }

    // ---------------------------------------------------------------- ScreenScraper

    /**
     * The description and facts of [game]: ES-DE's game list has them first, then ScreenScraper
     * (saved ones, or looked up now).
     */
    suspend fun gameDetails(game: Game): DetailsResult =
        esde.details(game)?.let { DetailsResult(it, source = DetailsSource.ESDE) } ?: details.details(game)

    /**
     * The gameplay video of [game]: ES-DE's, or ScreenScraper's (from [gameDetails], when it found the
     * game) downloaded now if needed. Null when videos are off or there is none.
     */
    suspend fun gameVideo(game: Game, gameDetails: GameDetails?): File? {
        if (!_gameVideos.value) return null
        return esde.video(game) ?: gameDetails?.let { details.video(game, it) }
    }

    /** [game]'s back cover or disc picture: ES-DE's, or ScreenScraper's downloaded now if needed. */
    suspend fun gameMedia(game: Game, gameDetails: GameDetails?, media: GameMedia): File? =
        esde.media(game, media) ?: gameDetails?.let { details.media(game, it, media) }

    /** A picture found or downloaded before, or null (no waiting, for the launch animation). */
    fun cachedGameMedia(gameId: Long, media: GameMedia): File? = esde.cachedMedia(gameId, media) ?: details.cachedMedia(gameId, media)

    /** [game]'s manual (the user's own PDF, ES-DE's, or ScreenScraper's downloaded now), or null. */
    suspend fun gameManual(game: Game): File? = details.manual(game, esde.manual(game))

    suspend fun hasManual(game: Game): Boolean = esde.manual(game) != null || details.hasManual(game)

    // ---------------------------------------------------------------- ES-DE

    private fun refreshEsDe() {
        viewModelScope.launch { _esDe.value = esde.state() }
    }

    /** Gives games without a cover or background picture ES-DE's. */
    private suspend fun fillFromEsDe() {
        try {
            val set = esde.fillArtwork(dao, prefs.esDeCoverSkip)
            if (set > 0) DebugLog.add("ES-DE: $set pictures set")
        } catch (e: Exception) {
            DebugLog.add("ES-DE pictures: $e")
        }
    }

    /** Uses ES-DE in the usual place ([automatic]), or not at all. */
    fun setEsDeFolder(automatic: Boolean) = changeEsDeFolder(if (automatic) null else EsDe.OFF)

    /** Uses the ES-DE folder the player picked. */
    fun onEsDeFolderPicked(uri: Uri) {
        val path = StorageAccess.treeUriToPath(uri)
        if (path == null) {
            say("That folder can't be used")
            return
        }
        changeEsDeFolder(path)
    }

    private fun changeEsDeFolder(folder: String?) {
        val before = esde.folder()
        prefs.esDeFolder = folder
        esde.reset()
        viewModelScope.launch {
            // Pictures taken from a folder that isn't used any more go; the new folder's come in.
            if (before != null && esde.folder()?.path != before.path) esde.forgetArtwork(dao, before)
            fillFromEsDe()
            val state = esde.state()
            _esDe.value = state
            say(
                when {
                    folder == EsDe.OFF -> "ES-DE's game data isn't used"
                    state.folder == null -> "No ES-DE game lists or media in ${state.wanted}"
                    else -> "Using ES-DE's data in ${state.folder}"
                },
            )
        }
    }

    /** Saves the ScreenScraper account after checking it. An empty [user] removes it. */
    fun setScreenScraperAccount(user: String, password: String) {
        val name = user.trim()
        viewModelScope.launch {
            if (name.isEmpty()) {
                prefs.screenScraperUser = null
                prefs.screenScraperPassword = null
                _screenScraperUser.value = null
                details.reset()
                say("ScreenScraper account removed")
                return@launch
            }
            if (screenScraperAvailable) {
                try {
                    ScreenScraperClient(name, password).checkAccount()
                } catch (e: ScreenScraperException) {
                    say(e.message ?: "ScreenScraper didn't accept the account")
                    if (e.lasting) return@launch
                }
            }
            prefs.screenScraperUser = name
            prefs.screenScraperPassword = password
            _screenScraperUser.value = name
            details.reset()
            // Games it didn't find before may be found with the account (or after a typo was fixed).
            detailsDao.forgetMisses()
            say(if (screenScraperAvailable) "Signed in to ScreenScraper as $name" else "ScreenScraper account saved")
        }
    }

    fun setGameVideos(value: Boolean) {
        prefs.gameVideos = value
        _gameVideos.value = value
    }

    // ---------------------------------------------------------------- RetroAchievements

    /** The RetroAchievements account name, or null while none is set. */
    private val _raUser = MutableStateFlow(prefs.raUser)
    val raUser: StateFlow<String?> = _raUser.asStateFlow()

    /** The games matched on RetroAchievements, by Sunset's game id, with the progress last read. */
    val raGames: StateFlow<Map<Long, RaGame>> = raDao.observeMatched()
        .map { list -> list.associateBy { it.gameId } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** [game]'s achievements and the user's progress, read now if the last read is old (or [force]). */
    suspend fun gameAchievements(game: Game, force: Boolean = false): RaResult = achievements.achievements(game, force)

    fun supportsAchievements(game: Game): Boolean = achievements.supports(game)

    /** Saves the RetroAchievements account after checking it with the site. An empty [user] signs out. */
    fun setRetroAchievementsAccount(user: String, key: String) {
        val name = user.trim()
        val webKey = key.trim()
        viewModelScope.launch {
            if (name.isEmpty()) {
                prefs.raUser = null
                prefs.raKey = null
                _raUser.value = null
                achievements.clearAll()
                say("Signed out of RetroAchievements")
                return@launch
            }
            val profile = try {
                achievements.check(name, webKey)
            } catch (e: RaException) {
                say(e.message ?: "RetroAchievements didn't accept the account")
                return@launch
            }
            // A different account: its progress replaces the old one's.
            if (!profile.user.equals(prefs.raUser, ignoreCase = true)) achievements.clearAll()
            prefs.raUser = profile.user
            prefs.raKey = webKey
            _raUser.value = profile.user
            achievements.reset()
            say("Signed in to RetroAchievements as ${profile.user} (${profile.points} points)")
        }
    }

    fun refreshSavedDetails() {
        viewModelScope.launch { _savedDetails.value = SavedDetails(details.savedCount(), details.videoBytes()) }
    }

    fun clearSavedDetails() {
        viewModelScope.launch {
            details.clearAll()
            _savedDetails.value = SavedDetails(details.savedCount(), details.videoBytes())
            say("Descriptions and videos deleted. They are fetched again when needed")
        }
    }

    /**
     * Looks up artwork for games in the games view that have none. Runs in the background; games
     * without a match aren't retried unless [retryAll] is set or they are renamed.
     */
    fun scrapeMissing(retryAll: Boolean = false, userInitiated: Boolean = false, replaceAuto: Boolean = false) {
        if (!artwork.hasKey) return
        if (scraping) {
            scrapeQueued = true
            queuedReplace = queuedReplace || replaceAuto
            return
        }
        scraping = true
        viewModelScope.launch {
            try {
                if (retryAll) artwork.forgetAllTried()
                // This can run before the first scan is done: ES-DE's pictures still go first.
                fillFromEsDe()
                val summary = artwork.scrapeMissing(replaceAuto) { done, total ->
                    _artworkStatus.value = "Fetching artwork $done/$total"
                }
                if (summary.error != null && (userInitiated || summary.authFailed)) say(summary.error)
                if (userInitiated && summary.error == null) {
                    say(if (summary.total == 0) "No games are missing artwork" else "Artwork found for ${summary.found} of ${summary.total} games")
                }
                DebugLog.add("Artwork lookup: ${summary.found} of ${summary.total} found" + (summary.error?.let { ", error: $it" } ?: ""))
                // The blurred background wants a wide hero image per game.
                if (summary.error == null && _backgroundStyle.value == BackgroundStyle.ARTWORK) {
                    val heroes = artwork.scrapeHeroes { done, total ->
                        _artworkStatus.value = "Fetching backgrounds $done/$total"
                    }
                    if (heroes.error != null && (userInitiated || heroes.authFailed)) say(heroes.error)
                    DebugLog.add("Background lookup: ${heroes.found} of ${heroes.total} found" + (heroes.error?.let { ", error: $it" } ?: ""))
                }
            } finally {
                scraping = false
                _artworkStatus.value = null
                if (scrapeQueued) {
                    scrapeQueued = false
                    val replace = queuedReplace
                    queuedReplace = false
                    scrapeMissing(replaceAuto = replace)
                }
            }
        }
    }

    fun setEmulator(platformId: String, emulatorId: String?) {
        prefs.setEmulator(platformId, emulatorId)
        _choices.value = if (emulatorId == null) _choices.value - platformId else _choices.value + (platformId to emulatorId)
    }

    fun setSwapAB(value: Boolean) {
        prefs.swapAB = value
        _swapAB.value = value
    }

    fun setSounds(value: Boolean) {
        prefs.sounds = value
        _sounds.value = value
    }

    fun setSoundVolume(value: Float) {
        prefs.soundVolume = value
        _soundVolume.value = value
    }

    fun setVibration(value: Boolean) {
        prefs.vibration = value
        _vibration.value = value
    }

    fun setMenuStyle(value: MenuStyle) {
        prefs.menuStyle = value
        _menuStyle.value = value
    }

    fun setAppTheme(value: AppTheme) {
        prefs.appTheme = value
        _appTheme.value = value
    }

    fun setAutoHidePlatforms(value: Boolean) {
        prefs.autoHidePlatforms = value
        _autoHidePlatforms.value = value
    }

    fun finishSetup() {
        prefs.setupDone = true
        _setupDone.value = true
    }

    /** Switches between portrait and square covers and fetches them again (picked covers are kept). */
    fun setSquareArt(value: Boolean) {
        if (prefs.squareArt == value) return
        prefs.squareArt = value
        _squareArt.value = value
        if (artwork.hasKey) scrapeMissing(retryAll = true, userInitiated = true, replaceAuto = true)
    }

    /** Only apps you installed: not Sunset itself, not system apps, not shortcuts. */
    fun canUninstall(game: Game): Boolean {
        val packageName = game.packageName ?: return false
        if (game.kind != GameKind.APP || packageName == app.packageName) return false
        return try {
            (app.packageManager.getApplicationInfo(packageName, 0).flags and ApplicationInfo.FLAG_SYSTEM) == 0
        } catch (e: Exception) {
            false
        }
    }

    /** Opens Android's own uninstall confirmation. The app list updates when you come back. */
    fun uninstall(game: Game) {
        val packageName = game.packageName ?: return
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            app.startActivity(intent)
        } catch (e: Exception) {
            say("Couldn't open the uninstall screen")
        }
    }

    fun setShowDock(value: Boolean) {
        prefs.showDock = value
        _showDock.value = value
    }

    private fun saveDock(ids: List<Long>) {
        prefs.dockIds = ids
        _dockIds.value = ids
    }

    fun addToDock(game: Game) {
        val ids = _dockIds.value
        if (game.id in ids) return
        if (ids.size >= MAX_DOCK_APPS) {
            say("The dock is full ($MAX_DOCK_APPS apps). Remove one first")
            return
        }
        saveDock(ids + game.id)
    }

    fun removeFromDock(game: Game) = saveDock(_dockIds.value - game.id)

    /** Moves an app one place left (-1) or right (+1) in the dock. */
    fun moveInDock(game: Game, delta: Int) {
        val ids = _dockIds.value.toMutableList()
        val from = ids.indexOf(game.id)
        val to = from + delta
        if (from < 0 || to !in ids.indices) return
        ids.add(to, ids.removeAt(from))
        saveDock(ids)
    }

    fun setBackgroundStyle(value: BackgroundStyle) {
        prefs.backgroundStyle = value
        _backgroundStyle.value = value
        // Hero images are only downloaded while they are used.
        if (value == BackgroundStyle.ARTWORK) scrapeMissing()
    }

    fun setSortOrder(value: SortOrder) {
        prefs.sortOrder = value
        _sortOrder.value = value
    }

    /** Groups menu style: fold a console down to its name, or open it again. */
    fun setGroupCollapsed(groupId: String, collapsed: Boolean) {
        val ids = if (collapsed) _collapsedGroups.value + groupId else _collapsedGroups.value - groupId
        prefs.collapsedGroups = ids
        _collapsedGroups.value = ids
    }

    /** Groups menu style: the sort order of one console. */
    fun setGroupSort(groupId: String, order: SortOrder) {
        val sorts = _groupSorts.value + (groupId to order)
        prefs.groupSorts = sorts
        _groupSorts.value = sorts
    }

    fun setShowHints(value: Boolean) {
        prefs.showHints = value
        _showHints.value = value
    }

    fun setArtBlur(value: Float) {
        prefs.artBlur = value
        _artBlur.value = value
    }

    fun setArtDim(value: Float) {
        prefs.artDim = value
        _artDim.value = value
    }

    fun setBackgroundPalette(value: BackgroundPalette) {
        prefs.backgroundPalette = value
        _backgroundPalette.value = value
    }

    fun setAnimateBackground(value: Boolean) {
        prefs.animateBackground = value
        _animateBackground.value = value
    }

    fun setShowTitles(value: Boolean) {
        prefs.showTitles = value
        _showTitles.value = value
    }

    // ---------------------------------------------------------------- backup, debug info

    fun exportBackup(target: Uri) {
        viewModelScope.launch {
            try {
                val count = backup.write(target)
                say("Backup saved ($count library entries)")
            } catch (e: Exception) {
                DebugLog.add("Backup failed: ${e.message}")
                say("Couldn't save the backup: ${e.message}")
            }
        }
    }

    fun restoreBackup(source: Uri) {
        viewModelScope.launch {
            try {
                val count = backup.restore(source)
                reloadFromPrefs()
                refreshSystemState()
                say("Backup restored ($count library entries)")
                syncApps()
                rescan()
                scrapeMissing()
            } catch (e: Exception) {
                DebugLog.add("Restore failed: ${e.message}")
                say("Couldn't restore the backup: ${e.message}")
            }
        }
    }

    /** Re-reads every setting after a restore replaced them. */
    private fun reloadFromPrefs() {
        _romRoots.value = prefs.romRoots
        _hasApiKey.value = artwork.hasKey
        _choices.value = Platforms.all.mapNotNull { p -> prefs.emulatorFor(p.id)?.let { p.id to it } }.toMap()
        _swapAB.value = prefs.swapAB
        _sounds.value = prefs.sounds
        _soundVolume.value = prefs.soundVolume
        _vibration.value = prefs.vibration
        _showTitles.value = prefs.showTitles
        _menuStyle.value = prefs.menuStyle
        _appTheme.value = prefs.appTheme
        _autoHidePlatforms.value = prefs.autoHidePlatforms
        _setupDone.value = prefs.setupDone
        _squareArt.value = prefs.squareArt
        _showDock.value = prefs.showDock
        _dockIds.value = prefs.dockIds
        _backgroundStyle.value = prefs.backgroundStyle
        _backgroundPalette.value = prefs.backgroundPalette
        _animateBackground.value = prefs.animateBackground
        _sortOrder.value = prefs.sortOrder
        _collapsedGroups.value = prefs.collapsedGroups
        _groupSorts.value = prefs.groupSorts
        _showHints.value = prefs.showHints
        _artBlur.value = prefs.artBlur
        _artDim.value = prefs.artDim
        _gameVideos.value = prefs.gameVideos
        _screenScraperUser.value = prefs.screenScraperUser
    }

    /** Plain text for bug reports: versions, emulators, settings and the recent log. No API key. */
    fun debugInfo(): String {
        val list = games.value.orEmpty()
        val library = list.filter { it.inGames }
        val pm = app.packageManager
        return buildString {
            appendLine("Sunset ${AppInfo.VERSION}")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Default home app: ${_isDefaultHome.value}, all files access: ${_hasAccess.value}, API key set: ${artwork.hasKey}")
            appendLine("ROM folders: " + _romRoots.value.joinToString { it.path + if (it.uri == null) " (no folder permission)" else "" }.ifEmpty { "none" })
            appendLine("Games view: ${library.size} entries (${library.count { it.kind == GameKind.ROM }} ROMs), " +
                "${library.count { it.artworkUri != null }} with covers, ${library.count { it.heroUri != null }} with background images")
            appendLine("Collections: ${collections.value.size} (" +
                "${collections.value.sumOf { it.gameIds.size }} entries)")
            appendLine("ScreenScraper: developer ID in build=$screenScraperAvailable, account set=${_screenScraperUser.value != null}, " +
                "videos=${_gameVideos.value}" + (details.blocked?.let { ", stopped: $it" } ?: ""))
            appendLine("Settings: theme=${_appTheme.value}, menu=${_menuStyle.value}, sort=${_sortOrder.value}, background=${_backgroundStyle.value}/${_backgroundPalette.value}, " +
                "square=${_squareArt.value}, titles=${_showTitles.value}, dock=${_showDock.value}, hints=${_showHints.value}, swapAB=${_swapAB.value}")
            appendLine()
            appendLine("Emulators:")
            for (emulator in Emulators.all) {
                val installed = EmulatorLauncher.isInstalled(pm, emulator.packageName)
                appendLine("  ${emulator.name} (${emulator.packageName}): ${if (installed) "installed" else "not installed"}")
            }
            appendLine()
            appendLine("Recent log:")
            append(DebugLog.text())
        }
    }
}
