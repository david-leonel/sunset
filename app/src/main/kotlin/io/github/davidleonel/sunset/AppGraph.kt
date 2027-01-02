package io.github.davidleonel.sunset

import io.github.davidleonel.sunset.data.AppSync
import io.github.davidleonel.sunset.data.ArcadeNames
import io.github.davidleonel.sunset.data.ArtworkRepository
import io.github.davidleonel.sunset.data.Backup
import io.github.davidleonel.sunset.data.CollectionInfo
import io.github.davidleonel.sunset.data.DebugLog
import io.github.davidleonel.sunset.data.Definitions
import io.github.davidleonel.sunset.data.DefinitionsState
import io.github.davidleonel.sunset.data.DeviceState
import io.github.davidleonel.sunset.data.EsDe
import io.github.davidleonel.sunset.data.EsDeState
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameDetailsRepository
import io.github.davidleonel.sunset.data.GameInfoSource
import io.github.davidleonel.sunset.data.GameLauncher
import io.github.davidleonel.sunset.data.LibraryActions
import io.github.davidleonel.sunset.data.LibraryRepository
import io.github.davidleonel.sunset.data.Messages
import io.github.davidleonel.sunset.data.PlayTracker
import io.github.davidleonel.sunset.data.RaGame
import io.github.davidleonel.sunset.data.Recompa
import io.github.davidleonel.sunset.data.RetroAchievementsRepository
import io.github.davidleonel.sunset.data.SettingsActions
import io.github.davidleonel.sunset.data.SettingsStore
import io.github.davidleonel.sunset.work.LibraryWork
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Everything the screens and the background work share, made once per process: the stores, the
 * repositories and the app-wide state. Each screen's view model reads from here and calls into it,
 * and so do the workers (see [LibraryWork]), which can run while no screen is there.
 *
 * Work that has to finish even when the screens go (a lookup the user started, the library sync)
 * runs in [scope], which lives as long as the process; scans and artwork downloads go further and
 * run through WorkManager, so they also survive Android ending the process during a game.
 */
class AppGraph(val app: SunsetApplication) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val prefs get() = app.prefs
    private val database get() = app.database
    val dao = database.gameDao()
    val collectionDao = database.collectionDao()
    val detailsDao = database.gameDetailsDao()
    val raDao = database.raGameDao()

    val settings = SettingsStore(app.prefs)
    val messages = Messages()
    val device = DeviceState(app)

    val recompa = Recompa(app)
    val appSync = AppSync(app, dao, recompa)
    val artwork = ArtworkRepository(app, dao, app.prefs, recompa)
    val esde = EsDe(app.prefs)
    val library = LibraryRepository(dao, ArcadeNames(app)::lookup)
    val details = GameDetailsRepository(app, detailsDao, app.prefs, scope) { game, url -> artwork.applyScreenScraperCover(game, url) }
    val achievements = RetroAchievementsRepository(app, raDao, app.prefs, scope)
    val playTracker = PlayTracker(app)
    val backup = Backup(app, database, app.prefs)

    val gameInfo = GameInfoSource(esde, details, settings)
    val work = LibraryWork(this)
    val launcher = GameLauncher(this)
    val actions = LibraryActions(this)
    val settingsActions = SettingsActions(this)

    /** Every entry in the library; null while the database is still loading. */
    val games: StateFlow<List<Game>?> = dao.observeAll().stateIn(scope, SharingStarted.Eagerly, null)

    /** The user's collections in A-Z order, each with the ids of its games. */
    val collections: StateFlow<List<CollectionInfo>> =
        combine(collectionDao.observeCollections(), collectionDao.observeEntries()) { collections, entries ->
            val byCollection = entries.groupBy({ it.collectionId }, { it.gameId })
            collections.map { CollectionInfo(it.id, it.name, byCollection[it.id].orEmpty().toSet()) }
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** The games matched on RetroAchievements, by Sunset's game id, with the progress last read. */
    val raGames: StateFlow<Map<Long, RaGame>> = raDao.observeMatched()
        .map { list -> list.associateBy { it.gameId } }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /** ES-DE's folder and what is in it (see [EsDe]), read again when Sunset comes back. */
    private val _esDe = MutableStateFlow(EsDeState(folder = null, wanted = null, automatic = app.prefs.esDeFolder == null))
    val esDe: StateFlow<EsDeState> = _esDe.asStateFlow()

    /** Which emulator and system files of the player's are in use, and what was wrong in them. */
    private val _definitions = MutableStateFlow(Definitions.state)
    val definitions: StateFlow<DefinitionsState> = _definitions.asStateFlow()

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

    private var started = false

    /** The first time the screens show: everything is looked at once. */
    fun start() {
        if (started) return
        started = true
        device.refresh()
        refreshEsDe()
        work.rescan()
        syncApps()
        work.scrapeArtwork()
    }

    /** Whenever Sunset comes back to the front. */
    fun onResume() {
        launcher.finishPlaySession()
        device.refresh()
        // The player's emulator and system files may have changed meanwhile (see Definitions).
        val newDefinitions = Definitions.reloadIfChanged(app)
        _definitions.value = Definitions.state
        if (newDefinitions) device.refresh()
        refreshEsDe()
        syncApps()
        work.scrapeArtwork()
        if (newDefinitions) work.rescan(userInitiated = false, restart = true) else work.rescanIfStale()
    }

    /** After "All files access" was asked for: reads it again, and scans if it was just given. */
    fun checkAccess() {
        device.refresh()
        work.rescanIfStale()
    }

    fun refreshEsDe() {
        scope.launch { _esDe.value = esde.state() }
    }

    /** Puts [state] in the flow after the ES-DE folder changed. */
    fun esDeChanged(state: EsDeState) {
        _esDe.value = state
    }

    /** Gives games without a cover or background picture ES-DE's. */
    suspend fun fillFromEsDe() {
        try {
            val set = esde.fillArtwork(dao, app.prefs.esDeCoverSkip)
            if (set > 0) DebugLog.add("ES-DE: $set pictures set")
        } catch (e: Exception) {
            DebugLog.add("ES-DE pictures: $e")
        }
    }

    fun syncApps() {
        scope.launch {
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
}
