package io.github.davidleonel.sunset.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import io.github.davidleonel.sunset.AppGraph
import io.github.davidleonel.sunset.SunsetApplication
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameMedia
import java.io.File

internal val Application.graph: AppGraph get() = (this as SunsetApplication).graph

/**
 * What the whole window needs whatever screen shows: the settings (theme, menu style, background),
 * the library for the background and the covers to load first, messages, Home presses, and the
 * launch (the animation covers every screen).
 */
class RootViewModel(application: Application) : AndroidViewModel(application) {
    private val graph = application.graph

    val settings = graph.settings.settings
    val games = graph.games
    val messages = graph.messages.flow
    val homePresses = graph.homePresses

    init {
        graph.start()
    }

    fun onResume() = graph.onResume()

    fun onHomePressed() = graph.onHomePressed()

    fun launch(game: Game) = graph.launcher.launch(game)

    /** The disc picture of [gameId] found before, for the launch animation (which can't wait). */
    fun cachedMedia(gameId: Long, media: GameMedia): File? = graph.gameInfo.cachedMedia(gameId, media)
}
