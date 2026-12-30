package io.github.davidleonel.sunset.data

import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A short in-memory log (launches, scans, artwork lookups, errors) that "Copy debug info" in the
 * settings includes. Also written to Logcat under the tag "Sunset". It is not saved to disk.
 */
object DebugLog {
    private const val MAX_LINES = 120
    private val lines = ArrayDeque<String>()

    @Synchronized
    fun add(message: String) {
        Log.i("Sunset", message)
        val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        lines.addLast("$time  $message")
        while (lines.size > MAX_LINES) lines.removeFirst()
    }

    @Synchronized
    fun text(): String = if (lines.isEmpty()) "(nothing logged yet)" else lines.joinToString("\n")
}
