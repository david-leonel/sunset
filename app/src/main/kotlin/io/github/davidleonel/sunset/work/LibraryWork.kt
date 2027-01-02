package io.github.davidleonel.sunset.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.davidleonel.sunset.AppGraph
import io.github.davidleonel.sunset.SunsetApplication
import io.github.davidleonel.sunset.data.BackgroundStyle
import io.github.davidleonel.sunset.data.DebugLog
import io.github.davidleonel.sunset.data.ScrapeSummary
import io.github.davidleonel.sunset.data.StorageAccess
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The library's long jobs, run by WorkManager so they finish even when Android ends the launcher
 * while a heavy game runs: the ROM scan ([ScanWorker]) and the artwork lookup ([ArtworkWorker]).
 * Each is unique work: an automatic request while one runs is dropped, one the player asked for
 * replaces it. Their progress shows in [scanning] and [artworkStatus], and what they found is said
 * in a message when they end (for the requests this process made).
 */
class LibraryWork(private val graph: AppGraph) {
    private val workManager by lazy { WorkManager.getInstance(graph.app) }

    /** Requests made while this process runs, whose results are said when they end: id -> asked for by the player. */
    private val watched = ConcurrentHashMap<UUID, Boolean>()

    /** When the last scan was asked for, so coming back often doesn't rescan each time. */
    @Volatile
    private var lastScan = 0L

    val scanning: StateFlow<Boolean> by lazy {
        workManager.getWorkInfosForUniqueWorkFlow(SCAN)
            .map { infos -> infos.any { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED } }
            .stateIn(graph.scope, SharingStarted.Eagerly, false)
    }

    /** "Fetching artwork 3/20" while the lookup runs, otherwise null. */
    val artworkStatus: StateFlow<String?> by lazy {
        workManager.getWorkInfosForUniqueWorkFlow(ARTWORK)
            .map { infos ->
                val running = infos.firstOrNull { it.state == WorkInfo.State.RUNNING } ?: return@map null
                val total = running.progress.getInt(TOTAL, 0)
                if (total == 0) return@map null
                val what = if (running.progress.getString(KIND) == KIND_HEROES) "backgrounds" else "artwork"
                "Fetching $what ${running.progress.getInt(DONE, 0)}/$total"
            }
            .stateIn(graph.scope, SharingStarted.Eagerly, null)
    }

    private var observing = false

    /** Says what each watched request found once it ends. */
    private fun observe() {
        if (observing) return
        observing = true
        graph.scope.launch {
            workManager.getWorkInfosForUniqueWorkFlow(SCAN).collect { infos -> infos.forEach { finished(it, ::scanEnded) } }
        }
        graph.scope.launch {
            workManager.getWorkInfosForUniqueWorkFlow(ARTWORK).collect { infos -> infos.forEach { finished(it, ::artworkEnded) } }
        }
    }

    private fun finished(info: WorkInfo, report: (Data, Boolean) -> Unit) {
        if (!info.state.isFinished) return
        val userInitiated = watched.remove(info.id) ?: return
        if (info.state == WorkInfo.State.SUCCEEDED) report(info.outputData, userInitiated)
    }

    // ---------------------------------------------------------------- scans

    /**
     * Looks for new and removed games. [userInitiated] says so when nothing changed; [restart]
     * (the folders changed) stops a scan that is running and starts again.
     */
    fun rescan(userInitiated: Boolean = false, restart: Boolean = userInitiated) {
        if (!graph.device.current.hasAccess) return
        observe()
        lastScan = System.currentTimeMillis()
        val request = OneTimeWorkRequestBuilder<ScanWorker>().build()
        watched[request.id] = userInitiated
        workManager.enqueueUniqueWork(SCAN, if (restart) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, request)
    }

    /** A scan, unless the last one was asked for less than 30 seconds ago. */
    fun rescanIfStale() {
        if (System.currentTimeMillis() - lastScan > RESCAN_AFTER_MS) rescan()
    }

    private fun scanEnded(output: Data, userInitiated: Boolean) {
        val added = output.getInt(ADDED, 0)
        val removed = output.getInt(REMOVED, 0)
        val moved = output.getInt(MOVED, 0)
        val unreadable = output.getStringArray(UNREADABLE).orEmpty()
        val changes = listOfNotNull(
            "$added added".takeIf { added > 0 },
            "$removed removed".takeIf { removed > 0 },
            "$moved moved".takeIf { moved > 0 },
        )
        when {
            changes.isNotEmpty() -> graph.messages.say("Library updated: ${changes.joinToString()}")
            userInitiated && unreadable.isEmpty() -> graph.messages.say("Library is up to date")
        }
        if (userInitiated && unreadable.isNotEmpty()) graph.messages.say("Couldn't read: ${unreadable.joinToString()}")
    }

    // ---------------------------------------------------------------- artwork

    /**
     * Looks up artwork for games in the games view that have none, once there is a network. Games
     * without a match aren't retried unless [retryAll] is set or they are renamed; [replaceAuto]
     * looks again for every cover the player didn't pick (after the cover shape changed).
     */
    fun scrapeArtwork(retryAll: Boolean = false, userInitiated: Boolean = false, replaceAuto: Boolean = false) {
        if (!graph.artwork.hasKey) return
        observe()
        val request = OneTimeWorkRequestBuilder<ArtworkWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInputData(workDataOf(RETRY_ALL to retryAll, REPLACE_AUTO to replaceAuto))
            .build()
        watched[request.id] = userInitiated
        val policy = if (retryAll || replaceAuto || userInitiated) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        workManager.enqueueUniqueWork(ARTWORK, policy, request)
    }

    private fun artworkEnded(output: Data, userInitiated: Boolean) {
        val error = output.getString(ERROR)
        val authFailed = output.getBoolean(AUTH_FAILED, false)
        if (error != null && (userInitiated || authFailed)) graph.messages.say(error)
        if (userInitiated && error == null) {
            val total = output.getInt(TOTAL, 0)
            graph.messages.say(if (total == 0) "No games are missing artwork" else "Artwork found for ${output.getInt(FOUND, 0)} of $total games")
        }
        val heroError = output.getString(HERO_ERROR)
        if (heroError != null && (userInitiated || output.getBoolean(HERO_AUTH_FAILED, false))) graph.messages.say(heroError)
    }

    companion object {
        const val SCAN = "scan"
        const val ARTWORK = "artwork"
        private const val RESCAN_AFTER_MS = 30_000L

        const val ADDED = "added"
        const val REMOVED = "removed"
        const val MOVED = "moved"
        const val UNREADABLE = "unreadable"
        const val RETRY_ALL = "retryAll"
        const val REPLACE_AUTO = "replaceAuto"
        const val FOUND = "found"
        const val TOTAL = "total"
        const val DONE = "done"
        const val KIND = "kind"
        const val KIND_HEROES = "heroes"
        const val ERROR = "error"
        const val AUTH_FAILED = "authFailed"
        const val HERO_ERROR = "heroError"
        const val HERO_AUTH_FAILED = "heroAuthFailed"
    }
}

private val Context.graph: AppGraph get() = (applicationContext as SunsetApplication).graph

/** Compares the ROM folders with the library (see LibraryRepository), then gives new games ES-DE's pictures. */
class ScanWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val graph = applicationContext.graph
        if (!StorageAccess.has(applicationContext)) return Result.success()
        return try {
            val result = graph.library.syncRoms(graph.settings.current.romRoots.map { it.path })
            // ES-DE's covers and fan art first, so SteamGridDB is only asked for what is left.
            graph.fillFromEsDe()
            if (result.added > 0) graph.work.scrapeArtwork()
            DebugLog.add("Scan: ${result.added} added, ${result.removed} removed, ${result.moved} moved, ${result.unreadable.size} unreadable")
            Result.success(
                workDataOf(
                    LibraryWork.ADDED to result.added,
                    LibraryWork.REMOVED to result.removed,
                    LibraryWork.MOVED to result.moved,
                    LibraryWork.UNREADABLE to result.unreadable.toTypedArray(),
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DebugLog.add("Scan failed: $e")
            Result.failure()
        }
    }
}

/** Looks up SteamGridDB covers for games without one, and wide backgrounds while the "Game artwork" background is on. */
class ArtworkWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val graph = applicationContext.graph
        val artwork = graph.artwork
        return try {
            // This can run before the first scan is done: ES-DE's pictures still go first.
            graph.fillFromEsDe()
            if (!artwork.hasKey) return Result.success()
            if (inputData.getBoolean(LibraryWork.RETRY_ALL, false)) artwork.forgetAllTried()
            val summary = artwork.scrapeMissing(inputData.getBoolean(LibraryWork.REPLACE_AUTO, false)) { done, total ->
                setProgressAsync(workDataOf(LibraryWork.DONE to done, LibraryWork.TOTAL to total))
            }
            DebugLog.add("Artwork lookup: ${summary.found} of ${summary.total} found" + (summary.error?.let { ", error: $it" } ?: ""))
            // The blurred background wants a wide hero image per game.
            var heroes: ScrapeSummary? = null
            if (summary.error == null && graph.settings.current.backgroundStyle == BackgroundStyle.ARTWORK) {
                heroes = artwork.scrapeHeroes { done, total ->
                    setProgressAsync(workDataOf(LibraryWork.KIND to LibraryWork.KIND_HEROES, LibraryWork.DONE to done, LibraryWork.TOTAL to total))
                }
                DebugLog.add("Background lookup: ${heroes.found} of ${heroes.total} found" + (heroes.error?.let { ", error: $it" } ?: ""))
            }
            Result.success(
                workDataOf(
                    LibraryWork.FOUND to summary.found,
                    LibraryWork.TOTAL to summary.total,
                    LibraryWork.ERROR to summary.error,
                    LibraryWork.AUTH_FAILED to summary.authFailed,
                    LibraryWork.HERO_ERROR to heroes?.error,
                    LibraryWork.HERO_AUTH_FAILED to (heroes?.authFailed ?: false),
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DebugLog.add("Artwork lookup failed: $e")
            Result.failure()
        }
    }
}
