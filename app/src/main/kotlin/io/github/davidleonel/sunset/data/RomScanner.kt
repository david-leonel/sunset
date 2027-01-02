package io.github.davidleonel.sunset.data

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ScannedRom(val path: String, val platformId: String, val title: String)

/** A game's system folder ([system], its name on disk) and its [path] inside it. */
data class SystemPlace(val system: String, val path: String)

object RomScanner {

    /** How many folder levels below a platform folder games are looked for. */
    private const val MAX_DEPTH = 3

    /** Playlists and cue sheets are a few lines. Anything much bigger isn't one. */
    private const val MAX_SHEET_BYTES = 64 * 1024L

    /** Platforms whose files are named like MAME's sets ("sf2.zip") and get the game's full name. */
    private val ARCADE_PLATFORMS = setOf("arcade", "neogeo")

    /**
     * Looks one level down from [root] for folders named after a platform ("psp", "gc", ...) and
     * collects the ROMs inside. Returns null when [root] can't be read at all, so the caller never
     * mistakes an unmounted SD card for an empty library. [arcadeNames] gives the full names of
     * arcade games by their short names, for the ones it knows.
     */
    suspend fun scan(
        root: File,
        arcadeNames: (Set<String>) -> Map<String, String> = { emptyMap() },
    ): List<ScannedRom>? = withContext(Dispatchers.IO) {
        val folders = root.listFiles() ?: return@withContext null
        // Peanuts Native's entries can be in the ROM folder itself or in any folder one level down,
        // whatever its name (often "switch" or "peanutsnative").
        val found = PeanutsNative.entriesIn(root).toMutableList()
        val games = mutableListOf<Pair<File, Platform>>()
        for (folder in folders.sortedBy { it.name }) {
            if (!folder.isDirectory) continue
            found += PeanutsNative.entriesIn(folder)
            val platform = Platforms.byFolder(folder.name) ?: continue
            gamesIn(folder, platform).forEach { games += it to platform }
        }
        val arcade = games.filter { (_, platform) -> platform.id in ARCADE_PLATFORMS }
            .map { (file, _) -> file.nameWithoutExtension.lowercase() }
            .toSet()
        val fullNames = if (arcade.isEmpty()) emptyMap() else arcadeNames(arcade)
        for ((file, platform) in games) {
            val fullName = if (platform.id in ARCADE_PLATFORMS) fullNames[file.nameWithoutExtension.lowercase()] else null
            found += ScannedRom(file.absolutePath, platform.id, fullName?.let { arcadeTitle(it) } ?: cleanTitle(file.name))
        }
        found
    }

    /**
     * The games in a [platform] folder, up to [MAX_DEPTH] levels down: files with one of its
     * extensions, and folders that are one game ([Platform.folderGames]). A game that is several
     * files is listed once:
     *  - an .m3u playlist stands for the discs it lists, which aren't listed themselves;
     *  - the tracks a .cue or .gdi sheet points to aren't listed;
     *  - without a playlist, only the first of "Game (Disc 1)", "Game (Disc 2)"... is listed, and
     *    the emulator changes discs from there.
     */
    fun gamesIn(folder: File, platform: Platform): List<File> {
        val files = mutableListOf<File>()
        val gameFolders = HashSet<File>()
        fun walk(dir: File, depth: Int) {
            for (file in dir.listFiles().orEmpty().sortedBy { it.name.lowercase() }) {
                val extension = file.extension.lowercase()
                if (file.isDirectory) {
                    when {
                        extension in platform.folderGames && !file.name.startsWith(".") -> {
                            files += file
                            gameFolders += file
                        }
                        depth < MAX_DEPTH -> walk(file, depth + 1)
                    }
                } else if (!file.name.startsWith(".") && extension in platform.extensions) {
                    files += file
                }
            }
        }
        walk(folder, 1)

        // Files that are part of another listed file: discs in a playlist, tracks in a cue sheet.
        // A sheet's tracks can only be listed when its folder holds files other than sheets, so the
        // usual folder of .cue files with .bin tracks isn't read on every scan.
        val sheetFiles = files.filter { it !in gameFolders && it.extension.lowercase() in SHEETS }
        val trackFolders = files.filter { it !in gameFolders && it.extension.lowercase() !in SHEETS }
            .map { folderKey(it) }
            .toSet()
        val parts = HashSet<String>()
        for (file in sheetFiles) {
            val referenced = when (file.extension.lowercase()) {
                "m3u" -> playlistEntries(file)
                "cue" -> if (folderKey(file) in trackFolders) cueTracks(file) else emptyList()
                else -> if (folderKey(file) in trackFolders) gdiTracks(file) else emptyList()
            }
            referenced.forEach { parts += key(File(file.parentFile, it.replace('\\', '/'))) }
        }
        val games = files.filter { key(it) !in parts }

        // Later discs of a game without a playlist: keep the lowest disc number of each game.
        val firstDiscs = games
            .mapNotNull { file -> discNumber(file.name)?.let { disc -> file to disc } }
            .groupBy { (file, _) -> key(File(file.parentFile, file.name.replace(DISC, ""))) }
            .values
            .map { discs -> discs.minBy { it.second }.first }
            .toSet()
        return games.filter { discNumber(it.name) == null || it in firstDiscs }
    }

    /**
     * Where the game at [path] is in its system folder: the folder's name as it is on disk ("psx")
     * and the game's path inside it ("Multidisc/Game.m3u"). The system folder is the nearest one up
     * whose name is one of [platform]'s folders; null when there is none.
     */
    fun placeOf(path: String, platform: Platform): SystemPlace? {
        val file = File(path)
        val parts = ArrayDeque<String>().apply { addFirst(file.name) }
        var folder = file.parentFile
        while (folder != null) {
            if (folder.name.lowercase() in platform.folders) return SystemPlace(folder.name, parts.joinToString("/"))
            parts.addFirst(folder.name)
            folder = folder.parentFile
        }
        return null
    }

    /** Playlists and cue sheets: files that point to the other files of a game. */
    private val SHEETS = setOf("m3u", "cue", "gdi")

    /** Paths as compared: absolute, without "." and "..", and in one case (Android's storage ignores case). */
    private fun key(file: File): String = file.absoluteFile.normalize().path.lowercase()

    /** [key] of the folder [file] is in. */
    private fun folderKey(file: File): String = key(file.absoluteFile.parentFile ?: file)

    /** "Game (Disc 2).cue", "Game (Disk B)", "Game (CD 1 of 3)". */
    private val DISC = Regex("""\s*\((?:disc|disk|cd)\s*([0-9]+|[a-z])(?:\s*of\s*[0-9]+)?\)""", RegexOption.IGNORE_CASE)

    /** The disc number in a file name (letters count as 1, 2, ...), or null when it names no disc. */
    internal fun discNumber(fileName: String): Int? {
        val value = DISC.find(fileName)?.groupValues?.get(1) ?: return null
        return value.toIntOrNull() ?: (value.lowercase()[0] - 'a' + 1)
    }

    private fun sheetLines(file: File): List<String> =
        if (file.length() > MAX_SHEET_BYTES) {
            emptyList()
        } else {
            runCatching { file.readLines() }.getOrDefault(emptyList()).map { it.removePrefix("\uFEFF").trim() }
        }

    /** The files an .m3u playlist lists, relative to its folder (or absolute). */
    internal fun playlistEntries(file: File): List<String> =
        sheetLines(file).filter { it.isNotEmpty() && !it.startsWith("#") }

    private val CUE_FILE = Regex("""^FILE\s+(?:"([^"]+)"|(\S+))""", RegexOption.IGNORE_CASE)

    /** The track files a .cue sheet points to: `FILE "Game (Track 1).bin" BINARY`. */
    internal fun cueTracks(file: File): List<String> =
        sheetLines(file).mapNotNull { line -> CUE_FILE.find(line)?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } } }

    private val GDI_TRACK = Regex("""^\d+\s+\d+\s+\d+\s+\d+\s+(?:"([^"]+)"|(\S+))""")

    /** The track files a Dreamcast .gdi sheet points to: `1 0 4 2352 track01.bin 0`. */
    internal fun gdiTracks(file: File): List<String> =
        sheetLines(file).mapNotNull { line -> GDI_TRACK.find(line)?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } } }

    private val tags = Regex("""\s*[(\[][^)\]]*[)\]]""")
    private val trailingArticle = Regex("""^(.*), (The|A|An)$""")

    /** "Legend of Zelda, The (USA) (Rev 1).nes" -> "The Legend of Zelda" */
    fun cleanTitle(fileName: String): String = cleanName(fileName.substringBeforeLast('.')).ifEmpty { fileName }

    /** A name without its tags, with a trailing article moved to the front. */
    private fun cleanName(name: String): String {
        var title = name.replace(tags, "").replace('_', ' ').replace(Regex("""\s+"""), " ").trim()
        trailingArticle.find(title)?.let { title = "${it.groupValues[2]} ${it.groupValues[1]}" }
        return title
    }

    /**
     * An arcade game's title from MAME's full name: without the version and region in brackets, and
     * only the first of the names a game was sold under ("Puzzle Bobble / Bust-A-Move (Neo-Geo)" ->
     * "Puzzle Bobble").
     */
    internal fun arcadeTitle(fullName: String): String? =
        cleanName(fullName.substringBefore(" / ")).ifEmpty { null }
}
