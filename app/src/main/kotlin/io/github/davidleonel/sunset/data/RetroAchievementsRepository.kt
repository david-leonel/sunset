package io.github.davidleonel.sunset.data

import android.content.Context
import java.io.File
import java.text.Normalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A game's achievements for the game info: its match and the user's progress, or why there are none ([error]). */
data class RaResult(val game: RaGame?, val progress: RaProgress?, val error: String? = null)

/**
 * The user's RetroAchievements progress, read on demand like ScreenScraper's details: a game is
 * matched the first time it stays in focus, and its progress is read then and again when it is old.
 *
 * Matching: RetroAchievements lists, for each console, its games with the hashes of the files it
 * supports. That list is downloaded once a week per console ([LIST_FRESH_MS]; RetroAchievements asks
 * apps to cache it) and the game's file is hashed the way their emulators hash it ([RaHash]). Disc
 * systems, 7-Zip archives and files whose hash isn't listed are matched by name instead, which
 * finds the game but not whether this file is a version its achievements work with ([RaGame.matchedBy]).
 */
class RetroAchievementsRepository(
    private val context: Context,
    private val dao: RaGameDao,
    private val prefs: Prefs,
    private val scope: CoroutineScope,
) {
    private val network = Mutex()
    private val folder get() = File(context.filesDir, "retroachievements").apply { mkdirs() }
    private val lists = HashMap<Int, ConsoleList>()
    private val lookups = HashMap<Long, Deferred<RaResult>>()
    /** The last progress read for each game, by Sunset's game id, with the time it was read. */
    private val progress = HashMap<Long, Pair<Long, RaProgress>>()
    private val failedAt = HashMap<Long, Long>()

    /** Set after a problem every request would hit (the key was refused). Cleared by [reset]. */
    @Volatile
    var blocked: String? = null
        private set

    val enabled: Boolean get() = !prefs.raUser.isNullOrBlank() && !prefs.raKey.isNullOrBlank()

    /** Starts again after the account changed. */
    fun reset() {
        blocked = null
        summary = null
        synchronized(failedAt) { failedAt.clear() }
        synchronized(progress) { progress.clear() }
    }

    /** The game was just played: read its progress (and the user's points and unlocks) again next time. */
    fun invalidate(gameId: Long) {
        synchronized(progress) { progress.remove(gameId) }
        summary = null
    }

    /** The last [RaSummary] read, with the time it was read. */
    @Volatile
    private var summary: Pair<Long, RaSummary>? = null

    /**
     * The user's points and the achievements they earned in the last 30 days, for the Home view. Kept
     * for [SUMMARY_FRESH_MS] (or until a game was played); the last one read stands in when
     * RetroAchievements can't be reached. Null while signed out, or before anything could be read.
     */
    suspend fun summary(): RaSummary? {
        if (!enabled) return null
        val saved = summary
        if (saved != null && System.currentTimeMillis() - saved.first < SUMMARY_FRESH_MS) return saved.second
        if (blocked != null) return saved?.second
        return network.withLock {
            withContext(Dispatchers.IO) {
                try {
                    val client = client()
                    val profile = client.profile()
                    val unlocks = client.recentUnlocks(RECENT_UNLOCKS_MINUTES).take(12)
                    RaSummary(profile.user, profile.points, profile.softcorePoints, unlocks).also {
                        summary = System.currentTimeMillis() to it
                    }
                } catch (e: RaException) {
                    DebugLog.add("RetroAchievements summary: ${e.message}")
                    if (e.lasting) blocked = e.message
                    saved?.second
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    DebugLog.add("RetroAchievements summary failed: $e")
                    saved?.second
                }
            }
        }
    }

    /** Whether [game] can have achievements at all (its console is on RetroAchievements). */
    fun supports(game: Game): Boolean = game.kind == GameKind.ROM && RaHash.consoleId(game.platformId) != null

    /** [game]'s achievements: the last progress if it is recent (or [force] is false and it is), else read now. */
    suspend fun achievements(game: Game, force: Boolean = false): RaResult {
        if (!enabled || !supports(game)) return RaResult(null, null)
        val saved = dao.get(game.id)
        val cached = synchronized(progress) { progress[game.id] }
        if (!force && cached != null && System.currentTimeMillis() - cached.first < PROGRESS_FRESH_MS) {
            return RaResult(saved, cached.second)
        }
        blocked?.let { return RaResult(saved, cached?.second, it) }
        val failed = synchronized(failedAt) { failedAt[game.id] }
        if (failed != null && System.currentTimeMillis() - failed < RETRY_FAILURES_AFTER) return RaResult(saved, cached?.second)
        // A lookup already running for this game is shared; it removes itself when done.
        val lookup = synchronized(lookups) {
            lookups.getOrPut(game.id) { scope.async(Dispatchers.IO) { lookUp(game) } }
        }
        return lookup.await()
    }

    private suspend fun lookUp(game: Game): RaResult = network.withLock {
        try {
            val match = match(game)
            val raId = match?.raId ?: return@withLock RaResult(match, null)
            val read = client().progress(raId)
            synchronized(progress) { progress[game.id] = System.currentTimeMillis() to read }
            val updated = match.copy(
                title = read.title.ifEmpty { match.title },
                achievements = read.achievements.size,
                earned = read.earned,
                earnedHardcore = read.earnedHardcore,
                progressAt = System.currentTimeMillis(),
            )
            dao.put(updated)
            synchronized(failedAt) { failedAt.remove(game.id) }
            RaResult(updated, read)
        } catch (e: RaException) {
            DebugLog.add("RetroAchievements: ${e.message}")
            if (e.lasting) blocked = e.message else synchronized(failedAt) { failedAt[game.id] = System.currentTimeMillis() }
            RaResult(dao.get(game.id), synchronized(progress) { progress[game.id]?.second }, e.message)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DebugLog.add("RetroAchievements for ${game.title} failed: $e")
            synchronized(failedAt) { failedAt[game.id] = System.currentTimeMillis() }
            RaResult(dao.get(game.id), null, "Couldn't read RetroAchievements' answer")
        } finally {
            synchronized(lookups) { lookups.remove(game.id) }
        }
    }

    /** Finds [game] on RetroAchievements, once: by its file's hash, or else by its name. */
    private suspend fun match(game: Game): RaGame? {
        val consoleId = RaHash.consoleId(game.platformId) ?: return null
        val saved = dao.get(game.id)
        val now = System.currentTimeMillis()
        if (saved != null && (saved.raId != null || now - saved.checkedAt < LIST_FRESH_MS)) return saved
        val list = consoleList(consoleId)
        val hash = game.path?.let { path ->
            withContext(Dispatchers.IO) { runCatching { RaHash.hash(File(path), game.platformId) }.getOrNull() }
        }
        val byHash = hash?.let { list.byHash[it] }
        val found = byHash ?: list.byName[normalizeTitle(game.title)]
        val row = RaGame(
            gameId = game.id,
            raId = found?.id,
            matchedBy = when {
                byHash != null -> "hash"
                found != null -> "title"
                else -> null
            },
            checkedAt = now,
            title = found?.title,
            achievements = found?.achievements ?: 0,
        )
        dao.put(row)
        DebugLog.add("RetroAchievements: ${game.title} ${row.matchedBy?.let { "found by $it" } ?: "not found"}")
        return row
    }

    /** The console's game list: from memory, from the saved copy if it is recent, or downloaded now. */
    private suspend fun consoleList(consoleId: Int): ConsoleList = withContext(Dispatchers.IO) {
        val file = File(folder, "games_$consoleId.json")
        val fresh = file.isFile && System.currentTimeMillis() - file.lastModified() < LIST_FRESH_MS
        synchronized(lists) { lists[consoleId] }?.takeIf { fresh }?.let { return@withContext it }
        val body = if (fresh) {
            file.readText()
        } else {
            try {
                client().gameList(consoleId).also { text ->
                    val part = File(file.path + ".part")
                    part.writeText(text)
                    part.renameTo(file)
                }
            } catch (e: RaException) {
                // An old list is better than none while RetroAchievements can't be reached.
                if (file.isFile && !e.lasting) file.readText() else throw e
            }
        }
        ConsoleList(RetroAchievementsClient.parseGameList(body)).also { synchronized(lists) { lists[consoleId] = it } }
    }

    private fun client() = RetroAchievementsClient(prefs.raUser.orEmpty(), prefs.raKey.orEmpty())

    /** Checks an account before it is saved. */
    suspend fun check(user: String, key: String): RaProfile = withContext(Dispatchers.IO) {
        RetroAchievementsClient(user, key).profile()
    }

    /** Forgets every match and all progress (signing out). */
    suspend fun clearAll() {
        dao.deleteAll()
        synchronized(progress) { progress.clear() }
        synchronized(lists) { lists.clear() }
        reset()
    }

    /** One console's games, found by file hash and by name. */
    private class ConsoleList(games: List<RaListedGame>) {
        val byHash: Map<String, RaListedGame> = games.flatMap { game -> game.hashes.map { it to game } }.toMap()
        val byName: Map<String, RaListedGame> = buildMap {
            // Plain titles first, so "~Hack~ Some Game" never wins over the real one; subsets never match.
            val (tagged, plain) = games.filter { "[Subset" !in it.title }.partition { it.title.startsWith("~") }
            for (game in plain + tagged) {
                val name = normalizeTitle(game.title.replace(Regex("""^~[^~]*~\s*"""), ""))
                if (name.isNotEmpty() && name !in this) put(name, game)
            }
        }
    }

    private companion object {
        /** RetroAchievements asks for the game lists to be cached; they change little. */
        const val LIST_FRESH_MS = 7L * 24 * 60 * 60 * 1000
        /** Progress is read again after this, or after the game was played. */
        const val PROGRESS_FRESH_MS = 30L * 60 * 1000
        const val RETRY_FAILURES_AFTER = 60_000L
        /** The user's points and latest unlocks are read again after this. */
        const val SUMMARY_FRESH_MS = 10L * 60 * 1000
        /** How far back the Home view's latest unlocks go: 30 days. */
        const val RECENT_UNLOCKS_MINUTES = 30 * 24 * 60
    }
}

/**
 * A title reduced to what two spellings of it share: lower case, no accents, no bracketed tags, no
 * articles, no punctuation. "Legend of Zelda, The: A Link to the Past" and
 * "The Legend of Zelda - A Link to the Past (USA)" both become "legend of zelda link to past".
 */
internal fun normalizeTitle(title: String): String {
    val plain = Normalizer.normalize(title, Normalizer.Form.NFD).replace(Regex("""\p{M}+"""), "").lowercase()
    return plain
        .replace(Regex("""\(.*?\)|\[.*?]"""), " ")
        .replace("&", " and ")
        .replace(Regex("""[^a-z0-9]+"""), " ")
        .split(' ')
        .filter { it.isNotEmpty() && it !in ARTICLES }
        .joinToString(" ")
}

private val ARTICLES = setOf("the", "a", "an")
