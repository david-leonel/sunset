package io.github.davidleonel.sunset.data

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The details of a game, or why there are none right now ([error], in words for the user). */
data class DetailsResult(val details: GameDetails?, val error: String? = null)

/** What is saved from ScreenScraper: [games] with a description, and [videoBytes] of videos. */
data class SavedDetails(val games: Int, val videoBytes: Long)

/**
 * Descriptions and gameplay videos from ScreenScraper, fetched on demand: a game is looked up the
 * first time it stays in focus, and its video is downloaded then too. Both are kept, so the next
 * time they show straight away.
 *
 * Requests go out one at a time (a free ScreenScraper account may only make one at once). A lookup
 * that has started finishes in [scope] even when the user moves on, so its answer is never wasted.
 */
class GameDetailsRepository(
    private val context: Context,
    private val dao: GameDetailsDao,
    private val prefs: Prefs,
    private val scope: CoroutineScope,
    /** Gives a game without artwork ScreenScraper's box cover. */
    private val saveCover: suspend (Game, String) -> Unit,
) {
    private val network = Mutex()
    private val lookups = mutableMapOf<Long, Deferred<DetailsResult>>()
    private val downloads = mutableMapOf<Long, Deferred<File?>>()
    /** When a game's lookup last failed for a passing reason (no internet, busy), so it isn't retried at once. */
    private val failedAt = mutableMapOf<Long, Long>()

    /** Set after a problem that every request would hit (credentials, daily limit). Cleared by [reset]. */
    @Volatile
    var blocked: String? = null
        private set

    private val videoFolder get() = File(context.cacheDir, "videos").apply { mkdirs() }

    /** Whether lookups can happen at all: this build has developer credentials and the user signed in. */
    val enabled: Boolean get() = ScreenScraperClient.available && !prefs.screenScraperUser.isNullOrBlank()

    /** Starts again after the account changed. */
    fun reset() {
        blocked = null
        failedAt.clear()
    }

    /** The details of [game]: saved ones, or looked up now. */
    suspend fun details(game: Game): DetailsResult {
        val saved = dao.get(game.id)
        if (saved != null && (saved.found || System.currentTimeMillis() - saved.scrapedAt < RETRY_MISSES_AFTER)) {
            return DetailsResult(saved)
        }
        if (!enabled) return DetailsResult(saved)
        blocked?.let { return DetailsResult(saved, it) }
        if (game.kind != GameKind.ROM && game.platformId == null) return DetailsResult(saved) // a plain Android app
        val failed = failedAt[game.id]
        if (failed != null && System.currentTimeMillis() - failed < RETRY_FAILURES_AFTER) return DetailsResult(saved)

        // A lookup already running for this game is shared; it removes itself from the map when done.
        val lookup = synchronized(lookups) {
            lookups.getOrPut(game.id) { scope.async(Dispatchers.IO) { lookUp(game) } }
        }
        return lookup.await()
    }

    private suspend fun lookUp(game: Game): DetailsResult = network.withLock {
        blocked?.let { return DetailsResult(dao.get(game.id), it) }
        try {
            val scraped = client().lookup(game)
            val details = GameDetails(
                gameId = game.id,
                found = scraped != null,
                scrapedAt = System.currentTimeMillis(),
                screenScraperId = scraped?.id,
                description = scraped?.description,
                year = scraped?.year,
                developer = scraped?.developer,
                publisher = scraped?.publisher,
                genre = scraped?.genre,
                players = scraped?.players,
                videoUrl = scraped?.videoUrl,
            )
            dao.put(details)
            failedAt.remove(game.id)
            val cover = scraped?.coverUrl
            if (cover != null && game.artworkUri == null) {
                runCatching { saveCover(game, client().withCredentials(cover)) }
                    .onFailure { DebugLog.add("ScreenScraper cover for ${game.title}: ${it.message}") }
            }
            DebugLog.add("ScreenScraper: ${game.title} ${if (scraped != null) "found" else "not found"}")
            DetailsResult(details)
        } catch (e: ScreenScraperException) {
            DebugLog.add("ScreenScraper: ${e.message}")
            if (e.lasting) blocked = e.message else failedAt[game.id] = System.currentTimeMillis()
            DetailsResult(null, e.message)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Anything unexpected (a bug, an odd answer) costs this game its details, never the app.
            DebugLog.add("ScreenScraper lookup for ${game.title} failed: $e")
            failedAt[game.id] = System.currentTimeMillis()
            DetailsResult(null, "Couldn't read ScreenScraper's answer")
        } finally {
            synchronized(lookups) { lookups.remove(game.id) }
        }
    }

    private fun client() = ScreenScraperClient(prefs.screenScraperUser, prefs.screenScraperPassword)

    // ---------------------------------------------------------------- videos

    private fun videoFile(gameId: Long) = File(videoFolder, "$gameId.mp4")

    /** The video of [game], downloaded now if it isn't yet. Null when it has none or it can't be had. */
    suspend fun video(game: Game, details: GameDetails): File? {
        val url = details.videoUrl ?: return null
        val file = videoFile(game.id)
        if (file.isFile && file.length() > 0) {
            // Played now, so it is the last one to be cleaned up.
            file.setLastModified(System.currentTimeMillis())
            return file
        }
        if (!prefs.gameVideos || !ScreenScraperClient.available || blocked != null) return null
        val download = synchronized(downloads) {
            downloads.getOrPut(game.id) { scope.async(Dispatchers.IO) { download(game.id, url, file) } }
        }
        return download.await()
    }

    private suspend fun download(gameId: Long, url: String, target: File): File? = network.withLock {
        val part = File(target.path + ".part")
        try {
            val connection = URL(client().withCredentials(url)).openConnection() as HttpURLConnection
            try {
                connection.setRequestProperty("User-Agent", "Sunset/${AppInfo.VERSION}")
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                val type = connection.contentType.orEmpty()
                // ScreenScraper answers "no media" and errors with a short text, not a video.
                if (connection.responseCode !in 200..299 || !type.startsWith("video/")) {
                    DebugLog.add("ScreenScraper video for game $gameId: ${connection.responseCode} $type")
                    return@withLock null
                }
                connection.inputStream.use { input -> part.outputStream().use { input.copyTo(it) } }
            } finally {
                connection.disconnect()
            }
            if (part.length() < 4096 || !part.renameTo(target)) {
                part.delete()
                return@withLock null
            }
            trimVideos()
            target
        } catch (e: CancellationException) {
            part.delete()
            throw e
        } catch (e: Exception) {
            part.delete()
            DebugLog.add("ScreenScraper video for game $gameId: $e")
            null
        } finally {
            synchronized(downloads) { downloads.remove(gameId) }
        }
    }

    /** Deletes the videos played longest ago until all of them fit in [MAX_VIDEO_BYTES]. */
    private fun trimVideos() {
        val files = videoFolder.listFiles()?.filter { it.isFile && it.extension == "mp4" } ?: return
        var total = files.sumOf { it.length() }
        for (file in files.sortedBy { it.lastModified() }) {
            if (total <= MAX_VIDEO_BYTES) break
            total -= file.length()
            file.delete()
        }
    }

    /** How much space the downloaded videos take, in bytes. */
    suspend fun videoBytes(): Long = withContext(Dispatchers.IO) {
        videoFolder.listFiles()?.sumOf { it.length() } ?: 0L
    }

    /** How many games have a saved description (found on ScreenScraper). */
    suspend fun savedCount(): Int = dao.foundCount()

    /** Forgets every description and deletes every video; they are fetched again when needed. */
    suspend fun clearAll() = withContext(Dispatchers.IO) {
        dao.deleteAll()
        videoFolder.listFiles()?.forEach { it.delete() }
        failedAt.clear()
    }

    private companion object {
        /** Games ScreenScraper didn't know are looked up again after two weeks (its database grows). */
        const val RETRY_MISSES_AFTER = 14L * 24 * 60 * 60 * 1000
        /** After a passing problem (no internet, busy server), a game waits this long before the next try. */
        const val RETRY_FAILURES_AFTER = 60_000L
        /** Videos are a few MB each; this keeps a couple of hundred. */
        const val MAX_VIDEO_BYTES = 1024L * 1024 * 1024
    }
}
