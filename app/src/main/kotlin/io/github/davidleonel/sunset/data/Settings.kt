package io.github.davidleonel.sunset.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Every setting the screens show, in one value. Read it from [SettingsStore.settings]; change it
 * with [SettingsStore.update]. Secrets (keys, passwords) are left out: only whether they are set.
 */
data class Settings(
    val appTheme: AppTheme = AppTheme.MODERN,
    val menuStyle: MenuStyle = MenuStyle.CAROUSEL,
    val setupDone: Boolean = false,
    val swapAB: Boolean = false,
    val showTitles: Boolean = true,
    val showHints: Boolean = true,
    val showDock: Boolean = true,
    val autoHidePlatforms: Boolean = false,
    val squareArt: Boolean = false,
    val sortOrder: SortOrder = SortOrder.RECENT,
    /** Groups menu style: the sort order picked for one console. Consoles without one use [sortOrder]. */
    val groupSorts: Map<String, SortOrder> = emptyMap(),
    /** Home view: the milestones whose "trophy unlocked" banner has been shown. */
    val milestonesSeen: Set<String> = emptySet(),
    /** Ids of the apps in the dock, in order. */
    val dockIds: List<Long> = emptyList(),
    val backgroundStyle: BackgroundStyle = BackgroundStyle.NONE,
    val backgroundPalette: BackgroundPalette = BackgroundPalette.DEVICE,
    val animateBackground: Boolean = true,
    val artBlur: Float = 0.6f,
    val artDim: Float = 0.5f,
    val sounds: Boolean = true,
    val soundVolume: Float = 0.6f,
    val vibration: Boolean = true,
    val gameVideos: Boolean = true,
    val romRoots: List<RomRoot> = emptyList(),
    /** The emulator picked for a platform, by platform id. Missing = automatic. */
    val emulatorChoices: Map<String, String> = emptyMap(),
    /** See [Prefs.esDeFolder]. */
    val esDeFolder: String? = null,
    val hasSteamGridDbKey: Boolean = false,
    val screenScraperUser: String? = null,
    val raUser: String? = null,
)

/**
 * Keeps [settings] in step with the stored preferences: a change made here, by a restored backup,
 * or anywhere else shows at once, so no screen keeps its own copy of a setting.
 */
class SettingsStore(private val prefs: Prefs) {
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    val current: Settings get() = _settings.value

    // Held here: Android only keeps a weak reference to it.
    @Suppress("unused")
    private val listener = prefs.listen { _settings.value = read() }

    /** Changes preferences through [Prefs] and shows the result at once. */
    fun update(change: Prefs.() -> Unit) {
        prefs.change()
        _settings.value = read()
    }

    private fun read() = Settings(
        appTheme = prefs.appTheme,
        menuStyle = prefs.menuStyle,
        setupDone = prefs.setupDone,
        swapAB = prefs.swapAB,
        showTitles = prefs.showTitles,
        showHints = prefs.showHints,
        showDock = prefs.showDock,
        autoHidePlatforms = prefs.autoHidePlatforms,
        squareArt = prefs.squareArt,
        sortOrder = prefs.sortOrder,
        groupSorts = prefs.groupSorts,
        milestonesSeen = prefs.milestonesSeen,
        dockIds = prefs.dockIds,
        backgroundStyle = prefs.backgroundStyle,
        backgroundPalette = prefs.backgroundPalette,
        animateBackground = prefs.animateBackground,
        artBlur = prefs.artBlur,
        artDim = prefs.artDim,
        sounds = prefs.sounds,
        soundVolume = prefs.soundVolume,
        vibration = prefs.vibration,
        gameVideos = prefs.gameVideos,
        romRoots = prefs.romRoots,
        emulatorChoices = prefs.emulatorChoices(),
        esDeFolder = prefs.esDeFolder,
        hasSteamGridDbKey = !prefs.steamGridDbKey.isNullOrBlank(),
        screenScraperUser = prefs.screenScraperUser,
        raUser = prefs.raUser,
    )
}
