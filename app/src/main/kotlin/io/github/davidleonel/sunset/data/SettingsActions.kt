package io.github.davidleonel.sunset.data

import android.content.Intent
import android.net.Uri
import android.os.Build
import io.github.davidleonel.sunset.AppGraph
import kotlinx.coroutines.launch

/**
 * Settings that do more than store a value (a new key starts the artwork lookup, a new folder a
 * scan), the accounts, the ROM and ES-DE folders, backups and the debug info. Shared by the
 * Settings and setup screens; plain values go through [SettingsStore.update].
 */
class SettingsActions(private val graph: AppGraph) {
    private val app get() = graph.app
    private val prefs get() = graph.prefs
    private fun say(text: String) = graph.messages.say(text)
    private fun launch(block: suspend () -> Unit) {
        graph.scope.launch { block() }
    }

    /** Switches between portrait and square covers and fetches them again (picked covers are kept). */
    fun setSquareArt(value: Boolean) {
        if (graph.settings.current.squareArt == value) return
        graph.settings.update { squareArt = value }
        if (graph.artwork.hasKey) graph.work.scrapeArtwork(retryAll = true, userInitiated = true, replaceAuto = true)
    }

    fun setBackgroundStyle(value: BackgroundStyle) {
        graph.settings.update { backgroundStyle = value }
        // Hero images are only downloaded while they are used.
        if (value == BackgroundStyle.ARTWORK) graph.work.scrapeArtwork()
    }

    fun setEmulator(platformId: String, emulatorId: String?) = graph.settings.update { setEmulator(platformId, emulatorId) }

    // ---------------------------------------------------------------- ROM folders

    /** Adds the picked folder to the list of ROM folders. */
    fun onFolderPicked(uri: Uri) {
        val path = StorageAccess.treeUriToPath(uri)
        if (path == null) {
            say("That folder can't be used")
            return
        }
        // Keep access to the folder so content:// URIs can be handed to emulators that need them.
        val grantedUri = try {
            app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            uri.toString()
        } catch (e: SecurityException) {
            null
        }
        val roots = graph.settings.current.romRoots
        graph.settings.update { romRoots = roots.filter { it.path != path } + RomRoot(path, grantedUri) }
        graph.device.refresh()
        if (graph.device.current.hasAccess) graph.work.rescan(userInitiated = true) else say("Grant \"All files access\" so the folder can be read")
    }

    /** Removes a ROM folder and, on the next scan, the games that came from it. */
    fun removeRoot(root: RomRoot) {
        val roots = graph.settings.current.romRoots
        graph.settings.update { romRoots = roots.filter { it.path != root.path } }
        root.uri?.let {
            try {
                app.contentResolver.releasePersistableUriPermission(Uri.parse(it), Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) {
                // Nothing to release.
            }
        }
        graph.work.rescan(restart = true)
    }

    // ---------------------------------------------------------------- accounts

    /** Saves the API key after checking that SteamGridDB accepts it, then fetches missing artwork. */
    fun setApiKey(key: String) {
        val trimmed = key.trim()
        launch {
            if (trimmed.isEmpty()) {
                graph.settings.update { steamGridDbKey = null }
                say("API key removed")
                return@launch
            }
            try {
                SteamGridDbClient(trimmed).searchGames("mario")
                say("API key saved")
            } catch (e: SgdbException) {
                if (e.authFailed) {
                    say("SteamGridDB rejected that key. Check that you copied all of it")
                    return@launch
                }
                say("Key saved, but it couldn't be checked: ${e.message}")
            }
            graph.settings.update { steamGridDbKey = trimmed }
            graph.work.scrapeArtwork(retryAll = true)
        }
    }

    /** Saves the ScreenScraper account after checking it. An empty [user] removes it. */
    fun setScreenScraperAccount(user: String, password: String) {
        val name = user.trim()
        launch {
            if (name.isEmpty()) {
                graph.settings.update {
                    screenScraperUser = null
                    screenScraperPassword = null
                }
                graph.details.reset()
                say("ScreenScraper account removed")
                return@launch
            }
            if (ScreenScraperClient.available) {
                try {
                    ScreenScraperClient(name, password).checkAccount()
                } catch (e: ScreenScraperException) {
                    say(e.message ?: "ScreenScraper didn't accept the account")
                    if (e.lasting) return@launch
                }
            }
            graph.settings.update {
                screenScraperUser = name
                screenScraperPassword = password
            }
            graph.details.reset()
            // Games it didn't find before may be found with the account (or after a typo was fixed).
            graph.detailsDao.forgetMisses()
            say(if (ScreenScraperClient.available) "Signed in to ScreenScraper as $name" else "ScreenScraper account saved")
        }
    }

    /** Saves the RetroAchievements account after checking it with the site. An empty [user] signs out. */
    fun setRetroAchievementsAccount(user: String, key: String) {
        val name = user.trim()
        val webKey = key.trim()
        launch {
            if (name.isEmpty()) {
                graph.settings.update {
                    raUser = null
                    raKey = null
                }
                graph.achievements.clearAll()
                say("Signed out of RetroAchievements")
                return@launch
            }
            val profile = try {
                graph.achievements.check(name, webKey)
            } catch (e: RaException) {
                say(e.message ?: "RetroAchievements didn't accept the account")
                return@launch
            }
            // A different account: its progress replaces the old one's.
            if (!profile.user.equals(prefs.raUser, ignoreCase = true)) graph.achievements.clearAll()
            graph.settings.update {
                raUser = profile.user
                raKey = webKey
            }
            graph.achievements.reset()
            say("Signed in to RetroAchievements as ${profile.user} (${profile.points} points)")
        }
    }

    // ---------------------------------------------------------------- saved descriptions and videos

    suspend fun savedDetails(): SavedDetails = SavedDetails(graph.details.savedCount(), graph.details.videoBytes())

    suspend fun clearSavedDetails(): SavedDetails {
        graph.details.clearAll()
        say("Descriptions and videos deleted. They are fetched again when needed")
        return savedDetails()
    }

    // ---------------------------------------------------------------- ES-DE

    /** Uses ES-DE in the usual place ([automatic]), or not at all. */
    fun setEsDeFolder(automatic: Boolean) = changeEsDeFolder(if (automatic) null else EsDe.OFF)

    /** Uses the ES-DE folder the player picked. */
    fun onEsDeFolderPicked(uri: Uri) {
        val path = StorageAccess.treeUriToPath(uri)
        if (path == null) {
            say("That folder can't be used")
            return
        }
        changeEsDeFolder(path)
    }

    private fun changeEsDeFolder(folder: String?) {
        val esde = graph.esde
        val before = esde.folder()
        graph.settings.update { esDeFolder = folder }
        esde.reset()
        launch {
            // Pictures taken from a folder that isn't used any more go; the new folder's come in.
            if (before != null && esde.folder()?.path != before.path) esde.forgetArtwork(graph.dao, before)
            graph.fillFromEsDe()
            val state = esde.state()
            graph.esDeChanged(state)
            say(
                when {
                    folder == EsDe.OFF -> "ES-DE's game data isn't used"
                    state.folder == null -> "No ES-DE game lists or media in ${state.wanted}"
                    else -> "Using ES-DE's data in ${state.folder}"
                },
            )
        }
    }

    // ---------------------------------------------------------------- backup, debug info

    fun exportBackup(target: Uri) = launch {
        try {
            val count = graph.backup.write(target)
            say("Backup saved ($count library entries)")
        } catch (e: Exception) {
            DebugLog.add("Backup failed: ${e.message}")
            say("Couldn't save the backup: ${e.message}")
        }
    }

    fun restoreBackup(source: Uri) = launch {
        try {
            val count = graph.backup.restore(source)
            // The settings follow by themselves (see SettingsStore); the rest is looked at again.
            graph.device.refresh()
            say("Backup restored ($count library entries)")
            graph.syncApps()
            graph.work.rescan(restart = true)
            graph.work.scrapeArtwork()
        } catch (e: Exception) {
            DebugLog.add("Restore failed: ${e.message}")
            say("Couldn't restore the backup: ${e.message}")
        }
    }

    /** Plain text for bug reports: versions, emulators, settings and the recent log. No API key. */
    fun debugInfo(): String {
        val list = graph.games.value.orEmpty()
        val library = list.filter { it.inGames }
        val settings = graph.settings.current
        val device = graph.device.current
        val definitions = graph.definitions.value
        return buildString {
            appendLine("Sunset ${AppInfo.VERSION}")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Default home app: ${device.isDefaultHome}, all files access: ${device.hasAccess}, API key set: ${graph.artwork.hasKey}")
            appendLine("ROM folders: " + settings.romRoots.joinToString { it.path + if (it.uri == null) " (no folder permission)" else "" }.ifEmpty { "none" })
            appendLine("Games view: ${library.size} entries (${library.count { it.kind == GameKind.ROM }} ROMs), " +
                "${library.count { it.artworkUri != null }} with covers, ${library.count { it.heroUri != null }} with background images")
            appendLine("Collections: ${graph.collections.value.size} (${graph.collections.value.sumOf { it.gameIds.size }} entries)")
            appendLine("ScreenScraper: developer ID in build=${ScreenScraperClient.available}, account set=${settings.screenScraperUser != null}, " +
                "videos=${settings.gameVideos}" + (graph.details.blocked?.let { ", stopped: $it" } ?: ""))
            appendLine("Settings: theme=${settings.appTheme}, menu=${settings.menuStyle}, sort=${settings.sortOrder}, " +
                "background=${settings.backgroundStyle}/${settings.backgroundPalette}, square=${settings.squareArt}, " +
                "titles=${settings.showTitles}, dock=${settings.showDock}, hints=${settings.showHints}, swapAB=${settings.swapAB}")
            appendLine("Emulator files: " + definitions.userFiles.ifEmpty { listOf("built-in only") }.joinToString() +
                definitions.problems.joinToString("") { "\n  problem: $it" })
            appendLine()
            appendLine("Emulators:")
            for (emulator in Emulators.all) {
                val installed = emulator.id in device.installedEmulators
                appendLine("  ${emulator.name} (${emulator.packageName}): ${if (installed) "installed" else "not installed"}")
            }
            appendLine()
            appendLine("Recent log:")
            append(DebugLog.text())
        }
    }
}
