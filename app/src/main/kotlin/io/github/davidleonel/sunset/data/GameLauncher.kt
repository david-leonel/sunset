package io.github.davidleonel.sunset.data

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Process
import io.github.davidleonel.sunset.AppGraph
import kotlinx.coroutines.launch

/** Starts games (in their emulator) and apps, and times how long they are played (see [PlayTracker]). */
class GameLauncher(private val graph: AppGraph) {
    private val app get() = graph.app
    private fun say(text: String) = graph.messages.say(text)

    fun launch(game: Game) {
        if (game.kind != GameKind.ROM) {
            launchAndroid(game)
            return
        }
        val platform = Platforms.byId(game.platformId)
        if (game.path == null || platform == null) {
            say("Can't launch ${game.title}")
            return
        }
        val choices = graph.settings.current.emulatorChoices
        val installed = graph.device.current.installedEmulators
        // An emulator picked for this one game wins, as long as it is installed and suits the game.
        val emulator = Emulators.forGame(game, platform, choices, installed)
        if (emulator == null) {
            val extension = game.path.substringAfterLast('/').substringAfterLast('.', "")
            say(
                when {
                    // A recomp's "platform" is the app that plays it, so name that app.
                    platform.recomp -> "${platform.name} isn't installed"
                    // Windows: Winlator is there, but this is a .steam file, say.
                    Emulators.resolve(platform, choices, installed) != null ->
                        "None of the installed emulators for ${platform.name} can start .$extension files"
                    else -> "No emulator installed for ${platform.name}"
                },
            )
            return
        }
        // The ROM folder this game lives in (the most specific one if folders are nested).
        val root = graph.settings.current.romRoots
            .filter { game.path.startsWith(it.path + "/") }
            .maxByOrNull { it.path.length }
        val treeUri = root?.uri?.let { Uri.parse(it) }
        try {
            app.startActivity(EmulatorLauncher.buildIntent(app, game, platform, emulator, treeUri))
            startPlaySession(game)
        } catch (e: LaunchProblem) {
            DebugLog.add("Launch stopped: ${emulator.name}: ${e.message}")
            say(e.message.orEmpty())
        } catch (e: ActivityNotFoundException) {
            DebugLog.add("Launch failed: ${emulator.name} not found for ${game.title}")
            say("${emulator.name} isn't installed or can't open this game")
        } catch (e: Exception) {
            DebugLog.add("Launch failed: ${emulator.name}: ${e.message}")
            say("Couldn't start ${emulator.name}: ${e.message}")
        }
    }

    /** Opens an Android app or one of its shortcuts. */
    private fun launchAndroid(game: Game) {
        val packageName = game.packageName ?: return
        try {
            if (game.kind == GameKind.SHORTCUT) {
                val shortcutId = game.shortcutId ?: return
                app.getSystemService(LauncherApps::class.java)
                    .startShortcut(packageName, shortcutId, null, null, Process.myUserHandle())
            } else {
                val intent = app.packageManager.getLaunchIntentForPackage(packageName)
                if (intent == null) {
                    say("${game.title} can't be opened")
                    return
                }
                app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            startPlaySession(game)
        } catch (e: Exception) {
            say(
                if (game.kind == GameKind.SHORTCUT) {
                    "Couldn't open the shortcut. Shortcuts only work while Sunset is the default home app"
                } else {
                    "Couldn't open ${game.title}"
                },
            )
        }
    }

    /** A game or app was started: it is played from now until Sunset is back. */
    private fun startPlaySession(game: Game) {
        graph.playTracker.started(game.id)
        graph.scope.launch { graph.dao.markPlayed(game.id, System.currentTimeMillis()) }
    }

    /** Back from a game: its session is over. */
    fun finishPlaySession() {
        val session = graph.playTracker.finish() ?: return
        DebugLog.add("Played game ${session.gameId} for ${formatPlayTime(session.durationMs)}")
        // Achievements may have been earned meanwhile.
        graph.achievements.invalidate(session.gameId)
        graph.scope.launch { graph.dao.addPlayTime(session.gameId, session.durationMs) }
    }
}
