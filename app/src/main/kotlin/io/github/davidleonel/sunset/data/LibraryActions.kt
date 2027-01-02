package io.github.davidleonel.sunset.data

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Process
import io.github.davidleonel.sunset.AppGraph
import java.io.IOException
import kotlinx.coroutines.launch

/**
 * Changes to the library that several screens offer: a game's title, favorite and emulator, where
 * an app is shown, collections, covers and the dock.
 *
 * Only the columns that change are written: the [Game] passed in may be an older copy (held by an
 * open dialog, say), and writing it back whole would undo newer play time or artwork.
 */
class LibraryActions(private val graph: AppGraph) {
    private val app get() = graph.app
    private val dao get() = graph.dao
    private val collectionDao get() = graph.collectionDao
    private val artwork get() = graph.artwork
    private fun say(text: String) = graph.messages.say(text)
    private fun launch(block: suspend () -> Unit) {
        graph.scope.launch { block() }
    }

    // ---------------------------------------------------------------- games

    fun rename(game: Game, title: String) {
        val trimmed = title.trim()
        if (trimmed.isEmpty() || trimmed == game.title) return
        launch {
            dao.setTitle(game.id, trimmed)
            // Found by name, so a new name is worth another ScreenScraper lookup, and another
            // RetroAchievements match for games found by name there.
            graph.detailsDao.delete(game.id)
            if (graph.raDao.get(game.id)?.matchedBy != "hash") graph.raDao.delete(game.id)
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
                if (lookAgain) graph.work.scrapeArtwork()
            }
        }
    }

    fun toggleFavorite(game: Game) = launch { dao.setFavorite(game.id, !game.favorite) }

    /** Picks the emulator for one game, or null to go back to the platform's emulator. */
    fun setGameEmulator(game: Game, emulatorId: String?) = launch { dao.setEmulator(game.id, emulatorId) }

    // ---------------------------------------------------------------- apps and shortcuts

    /** Shows an app or shortcut in the games carousel (and takes it off the Apps page). */
    fun moveToGames(game: Game) = launch {
        dao.setPlacement(game.id, inGames = true, hidden = false)
        graph.work.scrapeArtwork()
    }

    /** Puts an app or shortcut back on the Apps page. */
    fun moveToApps(game: Game) = launch { dao.setPlacement(game.id, inGames = false, hidden = false) }

    fun hideApp(game: Game) = launch { dao.setPlacement(game.id, inGames = false, hidden = true) }

    fun unhideApp(game: Game) = launch { dao.setPlacement(game.id, inGames = game.inGames, hidden = false) }

    fun removeShortcut(game: Game) = launch {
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
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            app.startActivity(intent)
        } catch (e: Exception) {
            say("Couldn't open the uninstall screen")
        }
    }

    // ---------------------------------------------------------------- the dock

    private fun saveDock(ids: List<Long>) = graph.settings.update { dockIds = ids }

    fun addToDock(game: Game) {
        val ids = graph.settings.current.dockIds
        if (game.id in ids) return
        if (ids.size >= MAX_DOCK_APPS) {
            say("The dock is full ($MAX_DOCK_APPS apps). Remove one first")
            return
        }
        saveDock(ids + game.id)
    }

    fun removeFromDock(game: Game) = saveDock(graph.settings.current.dockIds - game.id)

    /** Moves an app one place left (-1) or right (+1) in the dock. */
    fun moveInDock(game: Game, delta: Int) {
        val ids = graph.settings.current.dockIds.toMutableList()
        val from = ids.indexOf(game.id)
        val to = from + delta
        if (from < 0 || to !in ids.indices) return
        ids.add(to, ids.removeAt(from))
        saveDock(ids)
    }

    // ---------------------------------------------------------------- collections

    /** The collection already called [name] (ignoring case), other than [exceptId]. */
    private fun collectionNamed(name: String, exceptId: Long? = null): CollectionInfo? =
        graph.collections.value.firstOrNull { it.id != exceptId && it.name.equals(name, ignoreCase = true) }

    /** Creates a collection, and puts [addGame] in it straight away if given. */
    fun createCollection(name: String, addGame: Game? = null) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        collectionNamed(trimmed)?.let {
            say("There is already a collection called \"${it.name}\"")
            return
        }
        launch {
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
        launch { collectionDao.rename(collection.id, trimmed) }
    }

    /** Deletes the collection only. Its games stay in the library. */
    fun deleteCollection(collection: CollectionInfo) = launch {
        collectionDao.delete(collection.id)
        say("Collection \"${collection.name}\" deleted")
    }

    /** Takes a game out of one collection and says so. The game stays in the library. */
    fun removeFromCollection(game: Game, collection: CollectionInfo) = launch {
        collectionDao.removeEntry(collection.id, game.id)
        say("Removed ${game.title} from ${collection.name}")
    }

    fun setInCollection(game: Game, collectionId: Long, inCollection: Boolean) = launch {
        if (inCollection) {
            collectionDao.addEntry(CollectionEntry(collectionId = collectionId, gameId = game.id))
        } else {
            collectionDao.removeEntry(collectionId, game.id)
        }
    }

    // ---------------------------------------------------------------- covers

    suspend fun searchArtwork(term: String): List<SgdbGame> = artwork.search(term)

    suspend fun artworkGrids(gameId: Int): List<SgdbGrid> = artwork.grids(gameId)

    fun applyArtwork(game: Game, grid: SgdbGrid) = launch {
        try {
            artwork.apply(game, grid)
            say("Artwork updated")
        } catch (e: SgdbException) {
            say(e.message ?: "Couldn't download the artwork")
        } catch (e: IOException) {
            say("Couldn't save the artwork")
        }
    }

    fun applyLocalArtwork(game: Game, uri: Uri) = launch {
        try {
            artwork.applyLocal(game, uri)
            say("Artwork updated")
        } catch (e: IOException) {
            say("Couldn't read that image")
        }
    }

    fun clearArtwork(game: Game) {
        // Removed on purpose, so ES-DE's cover doesn't come back on the next scan.
        graph.prefs.esDeCoverSkip = graph.prefs.esDeCoverSkip + game.id.toString()
        launch { artwork.clear(game.id) }
    }
}
