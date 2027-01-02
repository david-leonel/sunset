package io.github.davidleonel.sunset.data

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

data class ScrapeSummary(
    val found: Int,
    val total: Int,
    val error: String? = null,
    val authFailed: Boolean = false,
)

/**
 * Artwork files live in the app's private storage (filesDir/artwork) and are referenced from
 * [Game.artworkUri]. File names tell where an image came from:
 *   auto_<id>_...    fetched automatically, replaced when the game is renamed
 *   custom_<id>_...  picked by the user, never replaced automatically
 */
class ArtworkRepository(
    private val context: Context,
    private val dao: GameDao,
    private val prefs: Prefs,
    private val recompa: Recompa,
) {
    private val folder get() = File(context.filesDir, "artwork").apply { mkdirs() }

    val hasKey: Boolean get() = !prefs.steamGridDbKey.isNullOrBlank()

    private fun client(): SteamGridDbClient =
        SteamGridDbClient(prefs.steamGridDbKey?.trim().orEmpty().ifEmpty { throw SgdbException("Add your SteamGridDB API key in Settings", authFailed = true) })

    // ---- used by the artwork picker ----

    suspend fun search(term: String): List<SgdbGame> = client().searchGames(term)

    suspend fun grids(gameId: Int): List<SgdbGrid> = client().grids(gameId, prefs.squareArt)

    /** Downloads [grid] and makes it the artwork of [game]. Chosen by the user, so it is kept on rename. */
    suspend fun apply(game: Game, grid: SgdbGrid) = apply(game, grid, prefix = "custom")

    /** Uses an image from the device as artwork. */
    suspend fun applyLocal(game: Game, uri: Uri) = withContext(Dispatchers.IO) {
        val extension = when (context.contentResolver.getType(uri)) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }
        val file = newFile(game.id, "custom", extension)
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Can't read that image")
        input.use { source -> file.outputStream().use { source.copyTo(it) } }
        setArtwork(game.id, file)
    }

    suspend fun clear(gameId: Long) {
        setArtwork(gameId, null)
        markTried(gameId)
    }

    // ---- automatic scraping ----

    fun isAuto(artworkUri: String?): Boolean =
        artworkUri == null || artworkUri.substringAfterLast('/').startsWith("auto_")

    fun markTried(gameId: Long) {
        prefs.artTried = prefs.artTried + gameId.toString()
    }

    fun forgetTried(gameId: Long) {
        prefs.artTried = prefs.artTried - gameId.toString()
    }

    fun forgetAllTried() {
        prefs.artTried = emptySet()
        prefs.heroTried = emptySet()
    }

    /**
     * Looks up artwork for every game in the games view that has none and hasn't been tried yet.
     * Stops at the first connection or key problem; games with no match are not retried until
     * they are renamed.
     *
     * With [replaceAuto] it instead looks again for every game whose artwork wasn't picked by the
     * user (after the cover shape changed). A game with no match in the new shape keeps its old cover.
     */
    suspend fun scrapeMissing(
        replaceAuto: Boolean = false,
        onProgress: (done: Int, total: Int) -> Unit,
    ): ScrapeSummary {
        if (!hasKey) return ScrapeSummary(0, 0)
        val client = client()
        val tried = prefs.artTried.toMutableSet()
        val todo = if (replaceAuto) {
            dao.library().filter { isAuto(it.artworkUri) }
        } else {
            dao.libraryWithoutArtwork().filter { it.id.toString() !in tried }
        }.filter { catalogCover(it) == null } // those get the cover Recompa's catalog has (applyCatalogCovers)
        var found = 0
        try {
            for ((index, game) in todo.withIndex()) {
                onProgress(index + 1, todo.size)
                if (scrapeOne(client, game)) found++
                tried += game.id.toString()
                delay(150)
            }
        } catch (e: SgdbException) {
            return ScrapeSummary(found, todo.size, e.message, e.authFailed)
        } catch (e: IOException) {
            return ScrapeSummary(found, todo.size, "Couldn't save the artwork")
        } finally {
            prefs.artTried = tried
        }
        return ScrapeSummary(found, todo.size)
    }

    private suspend fun scrapeOne(client: SteamGridDbClient, game: Game): Boolean {
        val match = client.searchGames(game.title).firstOrNull() ?: return false
        val square = prefs.squareArt
        val grids = client.grids(match.id, square)
        // Prefer covers closest to the wanted shape; the list is already sorted best-rated first.
        val wanted = if (square) 1f else 2f / 3f
        val best = grids.minByOrNull { abs(it.width.toFloat() / it.height.coerceAtLeast(1) - wanted) } ?: return false
        apply(game, best, prefix = "auto")
        return true
    }

    // ---- covers from Recompa's catalog ----

    /** The cover Recompa's catalog has for a port it installed, if any. */
    private fun catalogCover(game: Game): String? =
        if (game.kind == GameKind.APP && game.platformId == Recompa.PLATFORM_ID) {
            game.packageName?.let { recompa.portFor(it)?.cover }
        } else {
            null
        }

    /**
     * Gives Recompa's ports the covers its catalog lists for them. Needs no SteamGridDB key. A cover
     * the user removed stays removed (the game is then in the "already tried" list). Returns how many
     * covers were added.
     */
    suspend fun applyCatalogCovers(): Int {
        val tried = prefs.artTried
        val todo = dao.libraryWithoutArtwork()
            .filter { it.id.toString() !in tried }
            .mapNotNull { game -> catalogCover(game)?.let { game to it } }
        var added = 0
        for ((game, url) in todo) {
            val extension = url.substringBefore('?').substringAfterLast('.', "png").lowercase()
                .takeIf { it in setOf("png", "jpg", "jpeg", "webp") } ?: "png"
            val file = newFile(game.id, "auto", extension)
            try {
                download(url, file)
                setArtwork(game.id, file)
                added++
            } catch (e: SgdbException) {
                DebugLog.add("Recompa cover for ${game.title}: ${e.message}")
            }
        }
        return added
    }

    // ---- covers from ScreenScraper ----

    /**
     * Gives [game] the box cover ScreenScraper has, if it still has no artwork. It counts as found
     * automatically, so a SteamGridDB lookup may replace it later (after a rename, for example).
     */
    suspend fun applyScreenScraperCover(game: Game, url: String) {
        if (dao.artworkOf(game.id) != null) return
        val file = newFile(game.id, "auto", "png")
        download(url, file)
        // ScreenScraper answers a missing image with a short text, not an error code.
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0) {
            file.delete()
            return
        }
        setArtwork(game.id, file)
    }

    // ---- hero images (for the "Game artwork" background) ----

    /** Forgets the hero image of a game, so the next lookup fetches one for its new title. */
    suspend fun clearHero(gameId: Long) {
        setHero(gameId, null)
        prefs.heroTried = prefs.heroTried - gameId.toString()
    }

    /**
     * Looks up a wide hero image for every game in the games view that has none and hasn't been tried
     * yet. Games without a match simply use their cover for the background.
     */
    suspend fun scrapeHeroes(onProgress: (done: Int, total: Int) -> Unit): ScrapeSummary {
        if (!hasKey) return ScrapeSummary(0, 0)
        val client = client()
        val tried = prefs.heroTried.toMutableSet()
        val todo = dao.libraryWithoutHero().filter { it.id.toString() !in tried }
        var found = 0
        try {
            for ((index, game) in todo.withIndex()) {
                onProgress(index + 1, todo.size)
                val match = client.searchGames(game.title).firstOrNull()
                val hero = match?.let { client.heroes(it.id).firstOrNull() }
                if (hero != null) {
                    val extension = hero.url.substringBefore('?').substringAfterLast('.', "jpg").lowercase()
                        .takeIf { it in setOf("png", "jpg", "jpeg", "webp") } ?: "jpg"
                    val file = newFile(game.id, "hero", extension)
                    try {
                        download(hero.url, file)
                        setHero(game.id, file)
                        found++
                    } catch (e: SgdbException) {
                        // One image that won't download shouldn't stop the others.
                        DebugLog.add("Background image for \"${game.title}\" failed: ${e.message}")
                    }
                }
                tried += game.id.toString()
                delay(150)
            }
        } catch (e: SgdbException) {
            return ScrapeSummary(found, todo.size, e.message, e.authFailed)
        } catch (e: IOException) {
            return ScrapeSummary(found, todo.size, "Couldn't save the background image")
        } finally {
            prefs.heroTried = tried
        }
        return ScrapeSummary(found, todo.size)
    }

    /** Points the game's hero image at [file] (or at nothing) and deletes the file it used before. */
    private suspend fun setHero(gameId: Long, file: File?) = withContext(Dispatchers.IO) {
        val old = dao.heroOf(gameId)
        dao.setHero(gameId, file?.let { Uri.fromFile(it).toString() })
        val oldFile = old?.let { Uri.parse(it).path }?.let(::File)
        if (oldFile != null && oldFile.parentFile == folder && oldFile != file) oldFile.delete()
    }

    // ---- storage ----

    private suspend fun apply(game: Game, grid: SgdbGrid, prefix: String) {
        val extension = grid.url.substringBefore('?').substringAfterLast('.', "png").lowercase()
            .takeIf { it in setOf("png", "jpg", "jpeg", "webp") } ?: "png"
        val file = newFile(game.id, prefix, extension)
        download(grid.url, file)
        setArtwork(game.id, file)
    }

    private fun newFile(gameId: Long, prefix: String, extension: String) =
        File(folder, "${prefix}_${gameId}_${System.currentTimeMillis()}.$extension")

    private suspend fun download(url: String, target: File) = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.setRequestProperty("User-Agent", "Sunset/${AppInfo.VERSION}")
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            if (connection.responseCode !in 200..299) {
                throw SgdbException("Couldn't download the image (${connection.responseCode})")
            }
            connection.inputStream.use { input -> target.outputStream().use { input.copyTo(it) } }
        } catch (e: IOException) {
            target.delete()
            throw SgdbException("Couldn't download the image. Check your internet connection")
        } finally {
            connection.disconnect()
        }
    }

    /** Points the game at [file] (or at nothing) and deletes the file it used before. */
    private suspend fun setArtwork(gameId: Long, file: File?) = withContext(Dispatchers.IO) {
        val old = dao.artworkOf(gameId)
        dao.setArtwork(gameId, file?.let { Uri.fromFile(it).toString() })
        val oldFile = old?.let { Uri.parse(it).path }?.let(::File)
        if (oldFile != null && oldFile.parentFile == folder && oldFile != file) oldFile.delete()
    }
}
