package io.github.davidleonel.sunset.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import io.github.davidleonel.sunset.data.AppTheme
import io.github.davidleonel.sunset.data.BackgroundPalette
import io.github.davidleonel.sunset.data.BackgroundStyle
import io.github.davidleonel.sunset.data.MenuStyle
import io.github.davidleonel.sunset.data.SortOrder

/** The first-run setup: the look, the ROM folders and the artwork key, saved as the player goes. */
class SetupViewModel(application: Application) : AndroidViewModel(application) {
    private val graph = application.graph
    private val store = graph.settings

    val settings = store.settings
    val device = graph.device.device

    fun setAppTheme(value: AppTheme) = store.update { appTheme = value }
    fun setMenuStyle(value: MenuStyle) = store.update { menuStyle = value }
    fun setShowTitles(value: Boolean) = store.update { showTitles = value }
    fun setAutoHidePlatforms(value: Boolean) = store.update { autoHidePlatforms = value }
    fun setSortOrder(value: SortOrder) = store.update { sortOrder = value }
    fun setShowHints(value: Boolean) = store.update { showHints = value }
    fun setArtBlur(value: Float) = store.update { artBlur = value }
    fun setArtDim(value: Float) = store.update { artDim = value }
    fun setBackgroundPalette(value: BackgroundPalette) = store.update { backgroundPalette = value }
    fun setSquareArt(value: Boolean) = graph.settingsActions.setSquareArt(value)
    fun setBackgroundStyle(value: BackgroundStyle) = graph.settingsActions.setBackgroundStyle(value)
    fun setApiKey(key: String) = graph.settingsActions.setApiKey(key)
    fun onFolderPicked(uri: Uri) = graph.settingsActions.onFolderPicked(uri)

    /** After "All files access" was asked for: scans once it was given. */
    fun checkAccess() = graph.checkAccess()

    fun finish() = store.update { setupDone = true }
}
