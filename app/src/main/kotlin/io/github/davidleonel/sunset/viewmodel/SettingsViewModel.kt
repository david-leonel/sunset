package io.github.davidleonel.sunset.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.davidleonel.sunset.data.AppTheme
import io.github.davidleonel.sunset.data.BackgroundPalette
import io.github.davidleonel.sunset.data.BackgroundStyle
import io.github.davidleonel.sunset.data.CollectionInfo
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameKind
import io.github.davidleonel.sunset.data.MenuStyle
import io.github.davidleonel.sunset.data.RomRoot
import io.github.davidleonel.sunset.data.SavedDetails
import io.github.davidleonel.sunset.data.ScreenScraperClient
import io.github.davidleonel.sunset.data.SortOrder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The Settings screen: every setting, the accounts, folders, emulators, backups and debug info. */
class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val graph = application.graph
    private val store = graph.settings
    private val settingsActions = graph.settingsActions

    val settings = store.settings
    val device = graph.device.device
    val scanning = graph.work.scanning
    val artworkStatus = graph.work.artworkStatus
    val collections = graph.collections
    val esDe = graph.esDe
    val definitions = graph.definitions

    /** Whether this build can use ScreenScraper at all (it has Sunset's developer credentials). */
    val screenScraperAvailable: Boolean = ScreenScraperClient.available

    /** The apps and shortcuts hidden from the Apps page, A-Z. */
    val hiddenApps: StateFlow<List<Game>> = graph.games
        .map { list -> list.orEmpty().filter { !it.inGames && it.hidden && it.kind != GameKind.ROM }.sortedBy { it.title.lowercase() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Games with a saved description, and the space their videos take (updated by [refreshSavedDetails]). */
    private val _savedDetails = MutableStateFlow(SavedDetails(0, 0L))
    val savedDetails: StateFlow<SavedDetails> = _savedDetails.asStateFlow()

    // ---------------------------------------------------------------- plain settings

    fun setAppTheme(value: AppTheme) = store.update { appTheme = value }
    fun setMenuStyle(value: MenuStyle) = store.update { menuStyle = value }
    fun setShowDock(value: Boolean) = store.update { showDock = value }
    fun setAutoHidePlatforms(value: Boolean) = store.update { autoHidePlatforms = value }
    fun setBackgroundPalette(value: BackgroundPalette) = store.update { backgroundPalette = value }
    fun setAnimateBackground(value: Boolean) = store.update { animateBackground = value }
    fun setSwapAB(value: Boolean) = store.update { swapAB = value }
    fun setShowTitles(value: Boolean) = store.update { showTitles = value }
    fun setSortOrder(value: SortOrder) = store.update { sortOrder = value }
    fun setShowHints(value: Boolean) = store.update { showHints = value }
    fun setArtBlur(value: Float) = store.update { artBlur = value }
    fun setArtDim(value: Float) = store.update { artDim = value }
    fun setGameVideos(value: Boolean) = store.update { gameVideos = value }
    fun setSounds(value: Boolean) = store.update { sounds = value }
    fun setSoundVolume(value: Float) = store.update { soundVolume = value }
    fun setVibration(value: Boolean) = store.update { vibration = value }

    // ---------------------------------------------------------------- settings that do more

    fun setSquareArt(value: Boolean) = settingsActions.setSquareArt(value)
    fun setBackgroundStyle(value: BackgroundStyle) = settingsActions.setBackgroundStyle(value)
    fun setEmulator(platformId: String, emulatorId: String?) = settingsActions.setEmulator(platformId, emulatorId)
    fun onFolderPicked(uri: Uri) = settingsActions.onFolderPicked(uri)
    fun removeRoot(root: RomRoot) = settingsActions.removeRoot(root)
    fun setApiKey(key: String) = settingsActions.setApiKey(key)
    fun setScreenScraperAccount(user: String, password: String) = settingsActions.setScreenScraperAccount(user, password)
    fun setRetroAchievementsAccount(user: String, key: String) = settingsActions.setRetroAchievementsAccount(user, key)
    fun setEsDeFolder(automatic: Boolean) = settingsActions.setEsDeFolder(automatic)
    fun onEsDeFolderPicked(uri: Uri) = settingsActions.onEsDeFolderPicked(uri)
    fun exportBackup(target: Uri) = settingsActions.exportBackup(target)
    fun restoreBackup(source: Uri) = settingsActions.restoreBackup(source)
    fun debugInfo(): String = settingsActions.debugInfo()

    fun rescan() = graph.work.rescan(userInitiated = true)
    fun fetchArtwork() = graph.work.scrapeArtwork(retryAll = true, userInitiated = true)

    /** After "All files access" was asked for: scans once it was given. */
    fun checkAccess() = graph.checkAccess()

    /** After the home app dialog: whether Sunset is the home app now. */
    fun refreshDevice() = graph.device.refresh()

    fun refreshSavedDetails() {
        viewModelScope.launch { _savedDetails.value = settingsActions.savedDetails() }
    }

    fun clearSavedDetails() {
        viewModelScope.launch { _savedDetails.value = settingsActions.clearSavedDetails() }
    }

    // ---------------------------------------------------------------- library

    fun unhideApp(game: Game) = graph.actions.unhideApp(game)
    fun createCollection(name: String) = graph.actions.createCollection(name)
    fun renameCollection(collection: CollectionInfo, name: String) = graph.actions.renameCollection(collection, name)
    fun deleteCollection(collection: CollectionInfo) = graph.actions.deleteCollection(collection)
}
