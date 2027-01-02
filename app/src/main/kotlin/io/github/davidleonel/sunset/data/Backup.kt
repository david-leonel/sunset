package io.github.davidleonel.sunset.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Saves and restores everything that took effort: the library (edited titles, favorites, chosen
 * emulators, the apps and shortcuts in the games view), the dock, all settings and the artwork
 * files. It is one ZIP file with a backup.json inside.
 *
 * Not included: the SteamGridDB API key, and the permission that lets emulators open files in
 * your ROM folders (Android ties it to the installed app, so the folders are picked again once
 * after restoring on a new device or after a reinstall).
 */
class Backup(
    private val context: Context,
    private val database: AppDatabase,
    private val prefs: Prefs,
) {
    private val dao = database.gameDao()
    private val collectionDao = database.collectionDao()
    private val folder get() = File(context.filesDir, "artwork").apply { mkdirs() }

    /** Writes the backup to [target]. Returns how many library entries were saved. */
    suspend fun write(target: Uri): Int = withContext(Dispatchers.IO) {
        val games = dao.all()
        val files = LinkedHashSet<String>()

        fun fileName(uri: String?): String? {
            val name = uri?.let { Uri.parse(it).lastPathSegment } ?: return null
            if (!File(folder, name).isFile) return null
            files += name
            return name
        }

        val gameArray = JSONArray()
        for (game in games) {
            gameArray.put(
                JSONObject()
                    .put("id", game.id)
                    .put("kind", game.kind.name)
                    .put("title", game.title)
                    .put("platformId", game.platformId ?: JSONObject.NULL)
                    .put("path", game.path ?: JSONObject.NULL)
                    .put("packageName", game.packageName ?: JSONObject.NULL)
                    .put("shortcutId", game.shortcutId ?: JSONObject.NULL)
                    .put("artwork", fileName(game.artworkUri) ?: JSONObject.NULL)
                    .put("hero", fileName(game.heroUri) ?: JSONObject.NULL)
                    .put("lastPlayed", game.lastPlayed)
                    .put("addedAt", game.addedAt)
                    .put("inGames", game.inGames)
                    .put("hidden", game.hidden)
                    .put("favorite", game.favorite)
                    .put("emulatorId", game.emulatorId ?: JSONObject.NULL)
                    .put("playTimeMs", game.playTimeMs)
                    .put("playCount", game.playCount),
            )
        }
        // Collections with the ids of their games (the ids above are kept on restore).
        val gamesByCollection = collectionDao.allEntries().groupBy({ it.collectionId }, { it.gameId })
        val collectionArray = JSONArray()
        for (collection in collectionDao.allCollections()) {
            collectionArray.put(
                JSONObject()
                    .put("id", collection.id)
                    .put("name", collection.name)
                    .put("createdAt", collection.createdAt)
                    .put("games", JSONArray(gamesByCollection[collection.id].orEmpty())),
            )
        }

        val root = JSONObject()
            .put("format", 1)
            .put("app", AppInfo.VERSION)
            .put("prefs", prefs.exportJson())
            .put("games", gameArray)
            .put("collections", collectionArray)

        val output = context.contentResolver.openOutputStream(target, "wt")
            ?: throw IOException("Can't write to that file")
        ZipOutputStream(output.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(root.toString().toByteArray())
            zip.closeEntry()
            for (name in files) {
                zip.putNextEntry(ZipEntry("artwork/$name"))
                File(folder, name).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        games.size
    }

    /** Replaces the library and all settings with the ones in the backup at [source]. */
    suspend fun restore(source: Uri) = withContext(Dispatchers.IO) {
        var json: String? = null
        val restored = HashSet<String>()
        val input = context.contentResolver.openInputStream(source) ?: throw IOException("Can't read that file")
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                when {
                    entry.name == "backup.json" -> json = zip.readBytes().toString(Charsets.UTF_8)
                    entry.name.startsWith("artwork/") && !entry.isDirectory -> {
                        // Only the plain file name is used, so a crafted ZIP can't write elsewhere.
                        val name = entry.name.substringAfterLast('/')
                        if (name.isNotEmpty() && name != "." && name != "..") {
                            File(folder, name).outputStream().use { zip.copyTo(it) }
                            restored += name
                        }
                    }
                }
                zip.closeEntry()
            }
        }
        val jsonText = json ?: throw IOException("This isn't a Sunset backup")
        val root = try {
            JSONObject(jsonText)
        } catch (e: Exception) {
            throw IOException("This isn't a Sunset backup")
        }

        fun JSONObject.str(key: String): String? = if (isNull(key)) null else optString(key).ifEmpty { null }

        fun uriOf(name: String?): String? =
            name?.takeIf { it in restored }?.let { Uri.fromFile(File(folder, it)).toString() }

        val gameArray = root.optJSONArray("games") ?: JSONArray()
        val games = (0 until gameArray.length()).mapNotNull { index ->
            val item = gameArray.getJSONObject(index)
            val kind = runCatching { GameKind.valueOf(item.getString("kind")) }.getOrNull() ?: return@mapNotNull null
            Game(
                id = item.getLong("id"),
                kind = kind,
                title = item.optString("title"),
                platformId = item.str("platformId"),
                path = item.str("path"),
                packageName = item.str("packageName"),
                shortcutId = item.str("shortcutId"),
                artworkUri = uriOf(item.str("artwork")),
                lastPlayed = item.optLong("lastPlayed"),
                addedAt = item.optLong("addedAt"),
                inGames = item.optBoolean("inGames", true),
                hidden = item.optBoolean("hidden", false),
                favorite = item.optBoolean("favorite", false),
                emulatorId = item.str("emulatorId"),
                heroUri = uriOf(item.str("hero")),
                // Older backups have no play time.
                playTimeMs = item.optLong("playTimeMs"),
                playCount = item.optInt("playCount"),
            )
        }

        // Backups made before collections existed simply have none.
        val collectionArray = root.optJSONArray("collections") ?: JSONArray()
        val collections = mutableListOf<GameCollection>()
        val entries = mutableListOf<CollectionEntry>()
        for (index in 0 until collectionArray.length()) {
            val item = collectionArray.optJSONObject(index) ?: continue
            val name = item.optString("name").trim()
            if (name.isEmpty() || !item.has("id")) continue
            val id = item.getLong("id")
            collections += GameCollection(id = id, name = name, createdAt = item.optLong("createdAt", System.currentTimeMillis()))
            val gameIds = item.optJSONArray("games") ?: JSONArray()
            for (g in 0 until gameIds.length()) entries += CollectionEntry(collectionId = id, gameId = gameIds.getLong(g))
        }

        root.optJSONObject("prefs")?.let { prefs.importJson(it) }
        database.withTransaction {
            collectionDao.deleteAll()
            dao.deleteAll()
            games.chunked(200).forEach { dao.insertAll(it) }
            collectionDao.insertCollections(collections)
            // Only link what really exists, otherwise the foreign keys would reject the whole restore.
            val gameIds = dao.all().map { it.id }.toSet()
            val collectionIds = collectionDao.allCollections().map { it.id }.toSet()
            entries
                .filter { it.gameId in gameIds && it.collectionId in collectionIds }
                .chunked(500)
                .forEach { collectionDao.insertEntries(it) }
        }
        // Artwork of the old library that the backup doesn't use any more.
        folder.listFiles()?.filter { it.isFile && it.name !in restored }?.forEach { it.delete() }
        DebugLog.add("Restored a backup: ${games.size} entries, ${collections.size} collections, ${restored.size} images")
        games.size
    }
}
