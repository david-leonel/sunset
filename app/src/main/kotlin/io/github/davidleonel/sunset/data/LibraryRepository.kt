package io.github.davidleonel.sunset.data

import java.io.File

/** [unreadable] lists folders that couldn't be read (for example an SD card that was removed). */
data class SyncResult(val added: Int, val removed: Int, val unreadable: List<String>)

/** [arcadeNames] gives the full names of arcade games by their short names (see [ArcadeNames]). */
class LibraryRepository(
    private val dao: GameDao,
    private val arcadeNames: (Set<String>) -> Map<String, String> = { emptyMap() },
) {

    /**
     * Makes the ROM entries in the database match what is on disk in all [rootPaths]. Existing
     * entries keep their edited titles and artwork; only new files are added and vanished files are
     * removed. Games inside a folder that can't be read right now are left alone, so pulling out the
     * SD card doesn't wipe your library.
     *
     * A game whose title is still the one made from its file name gets the scanner's title when that
     * changes (arcade games get their full names this way); a title the player edited stays.
     */
    suspend fun syncRoms(rootPaths: List<String>): SyncResult {
        val found = LinkedHashMap<String, ScannedRom>()
        val unreadable = mutableListOf<String>()
        for (root in rootPaths) {
            val scanned = RomScanner.scan(File(root), arcadeNames)
            if (scanned == null) unreadable += root else scanned.forEach { found.putIfAbsent(it.path, it) }
        }

        val existing = dao.roms()
        val knownPaths = existing.map { it.path.orEmpty() }.toSet()

        val toAdd = found.values
            .filter { it.path !in knownPaths }
            .map { Game(kind = GameKind.ROM, title = it.title, platformId = it.platformId, path = it.path) }
        val toRemove = existing
            .filter { game ->
                val path = game.path.orEmpty()
                path !in found && unreadable.none { path.startsWith("$it/") }
            }
            .map { it.id }
        val toRetitle = existing.mapNotNull { game ->
            val scanned = found[game.path.orEmpty()] ?: return@mapNotNull null
            val fromFileName = RomScanner.cleanTitle(File(scanned.path).name)
            if (game.title == fromFileName && scanned.title != fromFileName) game.id to scanned.title else null
        }

        toAdd.chunked(200).forEach { dao.insertAll(it) }
        toRemove.chunked(500).forEach { dao.deleteByIds(it) }
        toRetitle.forEach { (id, title) -> dao.setTitle(id, title) }
        return SyncResult(added = toAdd.size, removed = toRemove.size, unreadable = unreadable)
    }
}
