package io.github.davidleonel.sunset.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import io.github.davidleonel.sunset.data.CollectionInfo
import io.github.davidleonel.sunset.data.DetailsResult
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameDetails
import io.github.davidleonel.sunset.data.GameMedia
import io.github.davidleonel.sunset.data.RaResult
import io.github.davidleonel.sunset.data.RaSummary
import io.github.davidleonel.sunset.data.ScreenScraperClient
import io.github.davidleonel.sunset.data.SgdbGame
import io.github.davidleonel.sunset.data.SgdbGrid
import io.github.davidleonel.sunset.data.SortOrder
import java.io.File

/**
 * The games view in every menu style (Carousel, Tiles, Groups with its Android view): the library,
 * what plays each game, its details, pictures and achievements, and the edits its menus offer.
 */
class GamesViewModel(application: Application) : AndroidViewModel(application) {
    private val graph = application.graph
    private val actions = graph.actions

    val settings = graph.settings.settings
    val games = graph.games
    val collections = graph.collections
    val device = graph.device.device
    val scanning = graph.work.scanning
    val artworkStatus = graph.work.artworkStatus
    val raGames = graph.raGames
    val esDe = graph.esDe

    /** Whether this build can use ScreenScraper at all (it has Sunset's developer credentials). */
    val screenScraperAvailable: Boolean = ScreenScraperClient.available

    fun rescan() = graph.work.rescan(userInitiated = true)

    fun onFolderPicked(uri: Uri) = graph.settingsActions.onFolderPicked(uri)

    /** After "All files access" was asked for: scans once it was given. */
    fun checkAccess() = graph.checkAccess()

    // ---------------------------------------------------------------- the Groups style's consoles

    fun setGroupSort(groupId: String, order: SortOrder) {
        val sorts = graph.settings.current.groupSorts + (groupId to order)
        graph.settings.update { groupSorts = sorts }
    }


    // ---------------------------------------------------------------- details, pictures, manuals

    suspend fun details(game: Game): DetailsResult = graph.gameInfo.details(game)

    suspend fun video(game: Game, found: GameDetails?): File? = graph.gameInfo.video(game, found)

    suspend fun media(game: Game, found: GameDetails?, media: GameMedia): File? = graph.gameInfo.media(game, found, media)

    fun cachedMedia(gameId: Long, media: GameMedia): File? = graph.gameInfo.cachedMedia(gameId, media)

    suspend fun manual(game: Game): File? = graph.gameInfo.manual(game)

    suspend fun hasManual(game: Game): Boolean = graph.gameInfo.hasManual(game)

    // ---------------------------------------------------------------- RetroAchievements

    suspend fun achievements(game: Game, force: Boolean = false): RaResult = graph.achievements.achievements(game, force)

    fun supportsAchievements(game: Game): Boolean = graph.achievements.supports(game)

    /** The user's points and latest unlocks, for the Home view. */
    suspend fun achievementSummary(): RaSummary? = graph.achievements.summary()

    // ---------------------------------------------------------------- Home

    /** The Home view showed the "trophy unlocked" banner for these milestones. */
    fun markMilestonesSeen(ids: Set<String>) {
        val seen = graph.settings.current.milestonesSeen
        graph.settings.update { milestonesSeen = seen + ids }
    }

    // ---------------------------------------------------------------- edits

    fun rename(game: Game, title: String) = actions.rename(game, title)
    fun toggleFavorite(game: Game) = actions.toggleFavorite(game)
    fun setGameEmulator(game: Game, emulatorId: String?) = actions.setGameEmulator(game, emulatorId)
    fun moveToGames(game: Game) = actions.moveToGames(game)
    fun moveToApps(game: Game) = actions.moveToApps(game)
    fun hideApp(game: Game) = actions.hideApp(game)
    fun removeShortcut(game: Game) = actions.removeShortcut(game)
    fun canUninstall(game: Game): Boolean = actions.canUninstall(game)
    fun uninstall(game: Game) = actions.uninstall(game)
    fun launchApp(game: Game) = graph.launcher.launch(game)

    fun addToDock(game: Game) = actions.addToDock(game)
    fun removeFromDock(game: Game) = actions.removeFromDock(game)
    fun moveInDock(game: Game, delta: Int) = actions.moveInDock(game, delta)

    fun createCollection(name: String, addGame: Game?) = actions.createCollection(name, addGame)
    fun setInCollection(game: Game, collectionId: Long, inCollection: Boolean) = actions.setInCollection(game, collectionId, inCollection)
    fun removeFromCollection(game: Game, collection: CollectionInfo) = actions.removeFromCollection(game, collection)

    suspend fun searchArtwork(term: String): List<SgdbGame> = actions.searchArtwork(term)
    suspend fun artworkGrids(gameId: Int): List<SgdbGrid> = actions.artworkGrids(gameId)
    fun applyArtwork(game: Game, grid: SgdbGrid) = actions.applyArtwork(game, grid)
    fun applyLocalArtwork(game: Game, uri: Uri) = actions.applyLocalArtwork(game, uri)
    fun clearArtwork(game: Game) = actions.clearArtwork(game)
}
