package io.github.davidleonel.sunset.data

import android.content.Context
import android.os.Build
import android.util.JsonReader
import android.util.JsonToken
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Game ports installed by Recompa (recompa.app, github.com/kalasyan/recompa), a store for native
 * Android ports of games (recompilations, decompilations, source ports). Each port it installs is an
 * ordinary Android app, so it is already among Sunset's apps; this decides which of them are ports.
 *
 * An app counts when Recompa installed it (Android records the installer of every app) and it is a
 * port in Recompa's public catalog. The catalog check keeps the emulators and tools Recompa also
 * installs (NetherSX2, Winlator, Peanuts Native...) on the Apps page, since the catalog lists those
 * apart from its ports. The catalog also gives each port its name and cover.
 *
 * The catalog (https://recompa.app/index.json, about 2 MB compressed) is only downloaded while
 * Recompa is installed, at most once a day, and only the few fields used here are kept.
 */
class Recompa(private val context: Context) {

    /** A port from the catalog: the name Recompa shows for it and its cover, if the catalog has one. */
    data class Port(val name: String, val cover: String?)

    private val savedFile = File(context.filesDir, "recompa-catalog.json")

    /** The ports by package name, read from [savedFile] once; null until a catalog was downloaded. */
    @Volatile private var ports: Map<String, Port>? = null
    @Volatile private var loaded = false

    fun isInstalled(): Boolean = EmulatorLauncher.isInstalled(context.packageManager, PACKAGE)

    /** The port [packageName] is, when Recompa installed it and its catalog lists it; null otherwise. */
    fun portFor(packageName: String): Port? {
        val port = catalog()?.get(packageName) ?: return null
        return port.takeIf { installerOf(packageName) == PACKAGE }
    }

    /**
     * Downloads the catalog when Recompa is installed and the saved copy is missing or a day old.
     * Returns true when the list of ports changed. Network problems are ignored: the saved copy stays.
     */
    suspend fun refreshIfStale(): Boolean = withContext(Dispatchers.IO) {
        if (!isInstalled()) return@withContext false
        // Sunset coming back to the foreground twice in a row must not download it twice.
        if (!refreshing.tryLock()) return@withContext false
        try {
            download()
        } finally {
            refreshing.unlock()
        }
    }

    private val refreshing = Mutex()

    private fun download(): Boolean {
        val saved = readSaved()
        if (saved != null && System.currentTimeMillis() - saved.fetchedAt < MAX_AGE_MS) return false
        val connection = URL(CATALOG_URL).openConnection() as HttpURLConnection
        return try {
            connection.setRequestProperty("User-Agent", "Sunset/${AppInfo.VERSION}")
            saved?.etag?.let { connection.setRequestProperty("If-None-Match", it) }
            connection.connectTimeout = 10_000
            connection.readTimeout = 30_000
            when (connection.responseCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> {
                    if (saved != null) write(saved.copy(fetchedAt = System.currentTimeMillis()))
                    false
                }
                in 200..299 -> {
                    val parsed = connection.inputStream.use { parse(it) }
                    if (parsed.isEmpty()) return false
                    write(Saved(connection.getHeaderField("ETag"), System.currentTimeMillis(), parsed))
                    val changed = parsed != saved?.ports
                    ports = parsed
                    loaded = true
                    DebugLog.add("Recompa catalog: ${parsed.size} port packages")
                    changed
                }
                else -> {
                    DebugLog.add("Recompa catalog: HTTP ${connection.responseCode}")
                    false
                }
            }
        } catch (e: IOException) {
            DebugLog.add("Recompa catalog: ${e.message}")
            false
        } catch (e: IllegalStateException) {
            // Malformed JSON: keep the copy we have.
            DebugLog.add("Recompa catalog: ${e.message}")
            false
        } finally {
            connection.disconnect()
        }
    }

    private fun catalog(): Map<String, Port>? {
        if (!loaded) {
            ports = readSaved()?.ports
            loaded = true
        }
        return ports
    }

    /** The app that installed [packageName], as Android recorded it. */
    private fun installerOf(packageName: String): String? = runCatching {
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pm.getInstallSourceInfo(packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            pm.getInstallerPackageName(packageName)
        }
    }.getOrNull()

    // ---- reading the catalog ----

    /**
     * Reads `index.json` as a stream and keeps, for every package of every port, the port's name
     * (or its version's own name) and cover. Everything else in the 14 MB file is skipped.
     */
    private fun parse(input: InputStream): Map<String, Port> {
        val result = HashMap<String, Port>()
        JsonReader(InputStreamReader(input.buffered(), Charsets.UTF_8)).use { reader ->
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    // Pages whose game is only in a collection now are listed apart, as in Recompa.
                    "ports", "linked_pages" -> {
                        reader.beginArray()
                        while (reader.hasNext()) readPort(reader, result)
                        reader.endArray()
                    }
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
        }
        return result
    }

    private fun readPort(reader: JsonReader, into: MutableMap<String, Port>) {
        var id: String? = null
        var name: String? = null
        var cover: String? = null
        var forks: List<Pair<String, String?>> = emptyList()
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = reader.stringOrNull()
                "name" -> name = reader.stringOrNull()
                "art" -> cover = readCover(reader)
                "forks" -> forks = readForks(reader)
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        val portName = name?.takeIf { it.isNotBlank() } ?: return
        if (id == SELF_PORT_ID) return
        for ((packageName, forkName) in forks) {
            into.putIfAbsent(packageName, Port(forkName?.takeIf { it.isNotBlank() } ?: portName, cover))
        }
    }

    /** The cover of a port's `art`, else its IGDB cover. */
    private fun readCover(reader: JsonReader): String? {
        if (reader.peek() != JsonToken.BEGIN_OBJECT) {
            reader.skipValue()
            return null
        }
        var cover: String? = null
        var igdb: String? = null
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "cover" -> cover = reader.stringOrNull()
                "igdb_cover" -> igdb = reader.stringOrNull()
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return cover?.takeIf { it.startsWith("https://") } ?: igdb?.takeIf { it.startsWith("https://") }
    }

    /** Each version's package, with the version's own name when it has one. */
    private fun readForks(reader: JsonReader): List<Pair<String, String?>> {
        if (reader.peek() != JsonToken.BEGIN_ARRAY) {
            reader.skipValue()
            return emptyList()
        }
        val forks = mutableListOf<Pair<String, String?>>()
        reader.beginArray()
        while (reader.hasNext()) {
            var packageName: String? = null
            var name: String? = null
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "package" -> packageName = reader.stringOrNull()
                    "name" -> name = reader.stringOrNull()
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
            if (!packageName.isNullOrBlank()) forks += packageName to name
        }
        reader.endArray()
        return forks
    }

    private fun JsonReader.stringOrNull(): String? =
        if (peek() == JsonToken.STRING) nextString() else { skipValue(); null }

    // ---- the saved copy ----

    private data class Saved(val etag: String?, val fetchedAt: Long, val ports: Map<String, Port>)

    private fun readSaved(): Saved? = runCatching {
        if (!savedFile.exists()) return null
        val json = JSONObject(savedFile.readText())
        val list = json.getJSONObject("ports")
        val ports = list.keys().asSequence().associateWith { key ->
            val item = list.getJSONArray(key)
            Port(item.getString(0), item.optString(1).ifEmpty { null })
        }
        Saved(json.optString("etag").ifEmpty { null }, json.optLong("fetched_at"), ports)
    }.getOrNull()

    private fun write(saved: Saved) {
        val list = JSONObject()
        saved.ports.forEach { (packageName, port) -> list.put(packageName, JSONArray().put(port.name).put(port.cover.orEmpty())) }
        val json = JSONObject()
            .put("etag", saved.etag.orEmpty())
            .put("fetched_at", saved.fetchedAt)
            .put("ports", list)
        val temp = File(savedFile.path + ".tmp")
        temp.writeText(json.toString())
        if (!temp.renameTo(savedFile)) {
            savedFile.delete()
            temp.renameTo(savedFile)
        }
    }

    companion object {
        const val PLATFORM_ID = "recompa"
        const val PACKAGE = "io.github.kalasyan.recompa"
        private const val CATALOG_URL = "https://recompa.app/index.json"
        private const val MAX_AGE_MS = 24L * 60 * 60 * 1000

        /** Recompa lists itself as a port, so that its old versions update it. It is not a game. */
        private const val SELF_PORT_ID = "recompa-app"
    }
}
