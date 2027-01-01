package io.github.davidleonel.sunset.data

import android.content.Context
import android.os.SystemClock
import android.provider.Settings

/** One timed session: which game, and for how long the device was awake while it ran. */
data class PlaySession(val gameId: Long, val durationMs: Long)

/**
 * Play time without any permission: a session starts when Sunset starts a game and ends when Sunset
 * comes back to the front (the game closed, or Home was pressed in it).
 *
 * The length is measured in uptime, which stops while the device sleeps, so a game left paused with
 * the screen off doesn't count the night. The open session is saved, so it is still finished if
 * Android ended the launcher while the game ran. A restart in between leaves its length unknown, and
 * the session is dropped. So are sessions shorter than [MIN_SESSION_MS] (a game that didn't start,
 * or was left at once).
 */
class PlayTracker(context: Context) {
    private val sp = context.getSharedPreferences("play_session", Context.MODE_PRIVATE)
    private val resolver = context.contentResolver

    fun started(gameId: Long) {
        sp.edit()
            .putLong(GAME, gameId)
            .putLong(UPTIME, SystemClock.uptimeMillis())
            .putInt(BOOT, bootCount())
            .commit()
    }

    /** Ends the open session, if there is one, and returns it when it counts. */
    fun finish(): PlaySession? {
        if (!sp.contains(GAME)) return null
        val gameId = sp.getLong(GAME, 0L)
        val startUptime = sp.getLong(UPTIME, 0L)
        val startBoot = sp.getInt(BOOT, -1)
        sp.edit().clear().commit()
        val now = SystemClock.uptimeMillis()
        if (startBoot != bootCount() || now < startUptime) return null
        val duration = now - startUptime
        return if (duration >= MIN_SESSION_MS) PlaySession(gameId, duration) else null
    }

    private fun bootCount(): Int = Settings.Global.getInt(resolver, Settings.Global.BOOT_COUNT, -1)

    private companion object {
        const val GAME = "game"
        const val UPTIME = "uptime"
        const val BOOT = "boot"
        const val MIN_SESSION_MS = 30_000L
    }
}

/** Play time for people: "45 min", "3 h 20 min". Under a minute counts as one. */
fun formatPlayTime(ms: Long): String {
    val minutes = (ms / 60_000L).coerceAtLeast(1L)
    val hours = minutes / 60
    return when {
        hours == 0L -> "$minutes min"
        minutes % 60 == 0L -> "$hours h"
        else -> "$hours h ${minutes % 60} min"
    }
}
