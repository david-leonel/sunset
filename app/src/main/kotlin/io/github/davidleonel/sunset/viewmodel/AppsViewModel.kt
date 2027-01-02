package io.github.davidleonel.sunset.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameKind
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import androidx.lifecycle.viewModelScope

/** The Apps page: the apps and shortcuts that aren't in the games view or hidden, and what can be done with them. */
class AppsViewModel(application: Application) : AndroidViewModel(application) {
    private val graph = application.graph
    private val actions = graph.actions

    val settings = graph.settings.settings

    val apps: StateFlow<List<Game>> = graph.games
        .map { list -> list.orEmpty().filter { !it.inGames && !it.hidden && it.kind != GameKind.ROM } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun launch(game: Game) = graph.launcher.launch(game)
    fun moveToGames(game: Game) = actions.moveToGames(game)
    fun hide(game: Game) = actions.hideApp(game)
    fun canUninstall(game: Game): Boolean = actions.canUninstall(game)
    fun uninstall(game: Game) = actions.uninstall(game)
    fun removeShortcut(game: Game) = actions.removeShortcut(game)
}
