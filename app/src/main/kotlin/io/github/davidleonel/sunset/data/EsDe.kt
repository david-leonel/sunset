package io.github.davidleonel.sunset.data

import android.net.Uri
import android.os.Environment
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What Settings shows about ES-DE: the folder in use (null when none), and what is in it. */
data class EsDeState(
    /** The folder Sunset reads, or null when there is none or ES-DE is off. */
    val folder: String?,
    /** The folder Sunset looks for (the usual one, or the one the player picked); null when off. */
    val wanted: String?,
    val automatic: Boolean,
    /** Systems with a game list. */
    val gameLists: Int = 0,
    /** Systems with downloaded media. */
    val mediaSystems: Int = 0,
)

/**
 * The game lists and media ES-DE keeps, read where they are (nothing is copied):
 *  - `gamelists/<system>/gamelist.xml`: each game's description, release date, developer,
 *    publisher, genre and players;
 *  - `downloaded_media/<system>/<type>/<path of the game without its extension>.<ext>`: covers,
 *    back covers, physical media, fan art, screenshots, videos and manuals.
 * `<system>` is the name of the game's system folder ("psx"), which ES-DE and Sunset share, and the
 * path is the game's path inside that folder ("Multidisc/Game.m3u").
 *
 * ES-DE's data wins over ScreenScraper's: a game ES-DE has details for isn't looked up there.
 */
class EsDe(private val prefs: Prefs) {

    private val usualFolder get() = File(Environment.getExternalStorageDirectory(), "ES-DE")

    /** The folder Sunset looks for, or null when ES-DE is off. */
    private fun wantedFolder(): File? = when (val picked = prefs.esDeFolder) {
        null -> usualFolder
        OFF -> null
        else -> File(picked)
    }

    /** ES-DE's folder if it is there (it has game lists or media) and in use. */
    fun folder(): File? = wantedFolder()?.takeIf { File(it, GAME_LISTS).isDirectory || File(it, MEDIA).isDirectory }

    suspend fun state(): EsDeState = withContext(Dispatchers.IO) {
        val wanted = wantedFolder()
        val folder = folder()
        fun systemsIn(name: String) = folder?.let { File(it, name).listFiles()?.count { dir -> dir.isDirectory } } ?: 0
        EsDeState(
            folder = folder?.path,
            wanted = wanted?.path,
            automatic = prefs.esDeFolder == null,
            gameLists = folder?.let { File(it, GAME_LISTS).listFiles()?.count { dir -> File(dir, "gamelist.xml").isFile } } ?: 0,
            mediaSystems = systemsIn(MEDIA),
        )
    }

    /** Forgets what was read, after the folder changed. */
    fun reset() {
        synchronized(gameLists) { gameLists.clear() }
        synchronized(indexes) { indexes.clear() }
        synchronized(known) { known.clear() }
    }

    // ---------------------------------------------------------------- where a game is

    /** The game's system folder name and its path inside it, or null for games not in one. */
    private data class Place(val system: String, val path: String) {
        /** The path without the file's extension, as media files are named; lowercase. */
        val mediaKey: String
            get() {
                val folder = path.substringBeforeLast('/', "")
                val name = path.substringAfterLast('/').substringBeforeLast('.')
                return (if (folder.isEmpty()) name else "$folder/$name").lowercase()
            }
    }

    private fun placeOf(game: Game): Place? {
        if (game.kind != GameKind.ROM) return null
        val platform = Platforms.byId(game.platformId) ?: return null
        val file = File(game.path ?: return null)
        val parts = ArrayDeque<String>().apply { addFirst(file.name) }
        var folder = file.parentFile
        while (folder != null) {
            if (folder.name.lowercase() in platform.folders) return Place(folder.name, parts.joinToString("/"))
            parts.addFirst(folder.name)
            folder = folder.parentFile
        }
        return null
    }

    // ---------------------------------------------------------------- game lists

    private class GameList(val modified: Long, val games: Map<String, GameDetails>)

    /** The game lists read lately, by system; a list is read again when its file changes. */
    private val gameLists = object : LinkedHashMap<String, GameList>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, GameList>?) = size > KEPT_GAME_LISTS
    }

    /** What ES-DE's game list says about [game], or null when it has nothing to show. */
    suspend fun details(game: Game): GameDetails? = withContext(Dispatchers.IO) {
        val folder = folder() ?: return@withContext null
        val place = placeOf(game) ?: return@withContext null
        val file = File(folder, "$GAME_LISTS/${place.system}/gamelist.xml")
        if (!file.isFile) return@withContext null
        val modified = file.lastModified()
        val key = place.system.lowercase()
        val list = synchronized(gameLists) { gameLists[key]?.takeIf { it.modified == modified } }
            ?: GameList(modified, runCatching { parseGameList(file.readText(), place.system) }.getOrElse {
                DebugLog.add("ES-DE game list ${place.system}: $it")
                emptyMap()
            }).also { synchronized(gameLists) { gameLists[key] = it } }
        list.games[place.path.lowercase()]?.copy(gameId = game.id)
    }

    // ---------------------------------------------------------------- media

    /** A media folder's files by their key (see [Place.mediaKey]), listed once and listed again when it changes. */
    private class Index(val modified: Long, val listedAt: Long, val files: Map<String, File>)

    private val indexes = HashMap<String, Index>()

    /** Media found for games shown before, so the launch can have them without waiting. */
    private val known = HashMap<Pair<Long, GameMedia>, File>()

    private fun index(folder: File, system: String, type: String, extensions: Set<String>): Map<String, File> {
        val dir = File(folder, "$MEDIA/$system/$type")
        val key = "${system.lowercase()}/$type"
        val modified = dir.lastModified()
        val now = System.currentTimeMillis()
        synchronized(indexes) {
            // Files added in subfolders don't change the folder's own time, so it is listed again now and then.
            indexes[key]?.takeIf { it.modified == modified && now - it.listedAt < RELIST_AFTER_MS }?.let { return it.files }
        }
        val files = HashMap<String, File>()
        fun walk(current: File, prefix: String, depth: Int) {
            for (file in current.listFiles().orEmpty()) {
                // Told apart by name first, so only what might be a subfolder is looked at on disk.
                if (file.extension.lowercase() in extensions) {
                    files.putIfAbsent("$prefix${file.nameWithoutExtension}".lowercase(), file)
                } else if (depth < MAX_DEPTH && file.isDirectory) {
                    walk(file, "$prefix${file.name}/", depth + 1)
                }
            }
        }
        if (dir.isDirectory) walk(dir, "", 1)
        synchronized(indexes) { indexes[key] = Index(modified, now, files) }
        return files
    }

    private fun mediaFile(game: Game, type: String, extensions: Set<String>): File? {
        val folder = folder() ?: return null
        val place = placeOf(game) ?: return null
        return index(folder, place.system, type, extensions)[place.mediaKey]
    }

    /** ES-DE's back cover or physical media picture of [game]. */
    suspend fun media(game: Game, media: GameMedia): File? = withContext(Dispatchers.IO) {
        val type = when (media) {
            GameMedia.BACK -> "backcovers"
            GameMedia.DISC -> "physicalmedia"
        }
        mediaFile(game, type, IMAGES)?.also { synchronized(known) { known[game.id to media] = it } }
    }

    /** A picture [media] found before, without looking (for the launch animation). */
    fun cachedMedia(gameId: Long, media: GameMedia): File? =
        synchronized(known) { known[gameId to media] }?.takeIf { it.isFile }

    /** ES-DE's video of [game]. */
    suspend fun video(game: Game): File? = withContext(Dispatchers.IO) { mediaFile(game, "videos", VIDEOS) }

    /** ES-DE's manual of [game], a PDF. */
    suspend fun manual(game: Game): File? = withContext(Dispatchers.IO) { mediaFile(game, "manuals", setOf("pdf")) }

    /**
     * Gives games without a cover ES-DE's cover, and games without a background picture its fan
     * art (or a screenshot). [skip] are the ids of games whose cover the player removed. Returns
     * how many pictures were set.
     */
    suspend fun fillArtwork(dao: GameDao, skip: Set<String>): Int = withContext(Dispatchers.IO) {
        if (folder() == null) return@withContext 0
        var set = 0
        for (game in dao.libraryWithoutArtwork()) {
            if (game.id.toString() in skip) continue
            val cover = mediaFile(game, "covers", IMAGES) ?: continue
            dao.setArtwork(game.id, Uri.fromFile(cover).toString())
            set++
        }
        for (game in dao.libraryWithoutHero()) {
            val picture = mediaFile(game, "fanart", IMAGES) ?: mediaFile(game, "screenshots", IMAGES) ?: continue
            dao.setHero(game.id, Uri.fromFile(picture).toString())
            set++
        }
        set
    }

    /** Takes away the covers and background pictures that came from ES-DE's [folder]. */
    suspend fun forgetArtwork(dao: GameDao, folder: File) = withContext(Dispatchers.IO) {
        val prefix = Uri.fromFile(folder).toString() + "/"
        for (game in dao.all()) {
            if (game.artworkUri?.startsWith(prefix) == true) dao.setArtwork(game.id, null)
            if (game.heroUri?.startsWith(prefix) == true) dao.setHero(game.id, null)
        }
    }

    companion object {
        /** [Prefs.esDeFolder] when ES-DE isn't used. */
        const val OFF = "off"
        private const val GAME_LISTS = "gamelists"
        private const val MEDIA = "downloaded_media"
        private const val KEPT_GAME_LISTS = 4
        private const val MAX_DEPTH = 4
        private const val RELIST_AFTER_MS = 5 * 60_000L
        private val IMAGES = setOf("png", "jpg", "jpeg", "webp")
        private val VIDEOS = setOf("mp4", "mkv", "avi", "wmv", "mov", "webm", "m4v")

        private val GAME = Regex("""<game\b[^>]*>(.*?)</game>""", RegexOption.DOT_MATCHES_ALL)
        private val FIELD = Regex("""<(\w+)>(.*?)</\1>""", RegexOption.DOT_MATCHES_ALL)
        private val ENTITY = Regex("""&(#x[0-9a-fA-F]+|#[0-9]+|amp|lt|gt|quot|apos);""")

        private fun unescape(text: String): String = text.replace(ENTITY) { match ->
            when (val name = match.groupValues[1]) {
                "amp" -> "&"
                "lt" -> "<"
                "gt" -> ">"
                "quot" -> "\""
                "apos" -> "'"
                else -> {
                    val code = if (name.startsWith("#x")) name.drop(2).toIntOrNull(16) else name.drop(1).toIntOrNull()
                    code?.let { String(Character.toChars(it)) } ?: match.value
                }
            }
        }

        /**
         * The games in an ES-DE game list, by their path inside the system folder (lowercase). Read
         * loosely, because ES-DE's files can have two top-level elements (the alternative emulator
         * and the game list), which a strict XML parser refuses. Games with nothing to show are left out.
         */
        internal fun parseGameList(xml: String, system: String): Map<String, GameDetails> {
            val games = HashMap<String, GameDetails>()
            for (game in GAME.findAll(xml)) {
                val fields = FIELD.findAll(game.groupValues[1]).associate { it.groupValues[1] to unescape(it.groupValues[2]).trim() }
                val path = fields["path"]?.let { gamePath(it, system) } ?: continue
                fun field(name: String) = fields[name]?.takeIf { it.isNotEmpty() }
                val details = GameDetails(
                    gameId = 0,
                    found = true,
                    scrapedAt = 0,
                    description = field("desc"),
                    // "19970907T000000"
                    year = field("releasedate")?.take(4)?.takeIf { year -> year.all { it.isDigit() } && year != "1970" },
                    developer = field("developer"),
                    publisher = field("publisher"),
                    genre = field("genre"),
                    players = field("players"),
                )
                val hasSomething = listOf(details.description, details.year, details.developer, details.publisher, details.genre, details.players)
                    .any { it != null }
                if (hasSomething) games[path] = details
            }
            return games
        }

        /** "./Multidisc/Game.m3u" -> "multidisc/game.m3u"; an absolute path is cut after its system folder. */
        private fun gamePath(raw: String, system: String): String? {
            var path = raw.replace('\\', '/')
            if (path.startsWith("/")) {
                val marker = "/${system.lowercase()}/"
                val at = path.lowercase().indexOf(marker)
                if (at < 0) return null
                path = path.substring(at + marker.length)
            }
            return path.removePrefix("./").trim('/').lowercase().ifEmpty { null }
        }
    }
}
