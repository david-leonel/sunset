package io.github.davidleonel.sunset.data

import java.io.File

/**
 * [unreadable] lists folders that couldn't be read (for example an SD card that was removed);
 * [moved] counts games found under a new path, which kept everything saved for them.
 */
data class SyncResult(val added: Int, val removed: Int, val moved: Int, val unreadable: List<String>)

/** What a scan changes in the library: see [LibraryRepository.plan]. */
data class SyncPlan(
    val add: List<ScannedRom>,
    val remove: List<Long>,
    /** Games whose file is now at another path, by game id. */
    val move: Map<Long, String>,
    /** Games whose title follows the scanner's, by game id. */
    val retitle: Map<Long, String>,
)

/** [arcadeNames] gives the full names of arcade games by their short names (see [ArcadeNames]). */
class LibraryRepository(
    private val dao: GameDao,
    private val arcadeNames: (Set<String>) -> Map<String, String> = { emptyMap() },
) {

    /**
     * Makes the ROM entries in the database match what is on disk in all [rootPaths] (see [plan]).
     * Existing entries keep their edited titles and artwork.
     */
    suspend fun syncRoms(rootPaths: List<String>): SyncResult {
        val found = LinkedHashMap<String, ScannedRom>()
        val unreadable = mutableListOf<String>()
        for (root in rootPaths) {
            val scanned = RomScanner.scan(File(root), arcadeNames)
            if (scanned == null) unreadable += root else scanned.forEach { found.putIfAbsent(it.path, it) }
        }
        val plan = plan(dao.roms(), found, unreadable)
        plan.move.forEach { (id, path) -> dao.setPath(id, path) }
        plan.add.map { Game(kind = GameKind.ROM, title = it.title, platformId = it.platformId, path = it.path) }
            .chunked(200).forEach { dao.insertAll(it) }
        plan.remove.chunked(500).forEach { dao.deleteByIds(it) }
        plan.retitle.forEach { (id, title) -> dao.setTitle(id, title) }
        return SyncResult(added = plan.add.size, removed = plan.remove.size, moved = plan.move.size, unreadable = unreadable)
    }

    companion object {
        /**
         * What a scan that [found] these files changes in the library ([existing] ROM entries):
         *  - A file at a path the library doesn't have is a new game, unless a game that is gone
         *    from its path is the same one moved: same system and the same path inside the system
         *    folder ("psx/Game.chd" on an SD card that now has another name), or else the same file
         *    name, and only when exactly one game and one file match. That game keeps its row, so
         *    its title, favorite, covers, play time and collections stay.
         *  - A game whose file is gone is removed, unless its folder can't be read right now
         *    ([unreadable]), so pulling out the SD card doesn't wipe the library.
         *  - A game whose title is still the one made from its file name gets the scanner's title
         *    when that changes (arcade games get their full names this way); an edited title stays.
         */
        fun plan(existing: List<Game>, found: Map<String, ScannedRom>, unreadable: List<String>): SyncPlan {
            val knownPaths = existing.mapNotNull { it.path }.toSet()
            val gone = existing.filter { it.path != null && it.path !in found }
            val fresh = found.values.filter { it.path !in knownPaths }

            val move = LinkedHashMap<Long, String>()
            fun matchBy(key: (platformId: String?, path: String) -> String?) {
                val movedTo = move.values.toSet()
                val games = gone.filter { it.id !in move }.groupBy { key(it.platformId, it.path!!) }
                val files = fresh.filter { it.path !in movedTo }.groupBy { key(it.platformId, it.path) }
                for ((k, rows) in games) {
                    if (k == null) continue
                    val candidates = files[k] ?: continue
                    if (rows.size == 1 && candidates.size == 1) move[rows.single().id] = candidates.single().path
                }
            }
            matchBy { platformId, path ->
                val platform = Platforms.byId(platformId) ?: return@matchBy null
                RomScanner.placeOf(path, platform)?.let { "$platformId|${it.path.lowercase()}" }
            }
            matchBy { platformId, path -> "$platformId|${File(path).name.lowercase()}" }

            val movedTo = move.values.toSet()
            val add = fresh.filter { it.path !in movedTo }
            val remove = gone
                .filter { game -> game.id !in move && unreadable.none { game.path!!.startsWith("$it/") } }
                .map { it.id }
            val retitle = LinkedHashMap<Long, String>()
            for (game in existing) {
                val path = move[game.id] ?: game.path ?: continue
                val scanned = found[path] ?: continue
                val fromFileName = RomScanner.cleanTitle(File(scanned.path).name)
                val oldFromFileName = game.path?.let { RomScanner.cleanTitle(File(it).name) }
                // Untouched: the title is still the one the old or the new file name gives.
                val untouched = game.title == fromFileName || game.title == oldFromFileName
                if (untouched && scanned.title != game.title) retitle[game.id] = scanned.title
            }
            return SyncPlan(add = add, remove = remove, move = move, retitle = retitle)
        }
    }
}
