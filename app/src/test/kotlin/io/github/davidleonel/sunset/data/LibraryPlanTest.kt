package io.github.davidleonel.sunset.data

import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class LibraryPlanTest {
    @Before
    fun setUp() {
        TestDefinitions.install()
    }

    private fun game(id: Long, path: String, title: String = RomScanner.cleanTitle(path.substringAfterLast('/')), platform: String = "psx") =
        Game(id = id, kind = GameKind.ROM, title = title, platformId = platform, path = path, favorite = true)

    private fun found(vararg paths: Pair<String, String>) =
        paths.associate { (path, platform) -> path to ScannedRom(path, platform, RomScanner.cleanTitle(path.substringAfterLast('/'))) }

    @Test
    fun aCardUnderANewNameKeepsItsGames() {
        val plan = LibraryRepository.plan(
            existing = listOf(game(1, "/storage/AAAA-1111/ROMs/psx/Final Fantasy VII (USA).m3u", title = "FF7, my save")),
            found = found("/storage/BBBB-2222/ROMs/psx/Final Fantasy VII (USA).m3u" to "psx"),
            unreadable = listOf("/storage/AAAA-1111/ROMs"),
        )
        assertEquals(mapOf(1L to "/storage/BBBB-2222/ROMs/psx/Final Fantasy VII (USA).m3u"), plan.move)
        assertEquals(emptyList<ScannedRom>(), plan.add)
        assertEquals(emptyList<Long>(), plan.remove)
        // An edited title stays.
        assertEquals(emptyMap<Long, String>(), plan.retitle)
    }

    @Test
    fun aGameMovedIntoASubfolderKeepsItsRow() {
        val plan = LibraryRepository.plan(
            existing = listOf(game(1, "/storage/emulated/0/ROMs/psx/Vagrant Story (USA).chd")),
            found = found("/storage/emulated/0/ROMs/psx/RPG/Vagrant Story (USA).chd" to "psx"),
            unreadable = emptyList(),
        )
        assertEquals(mapOf(1L to "/storage/emulated/0/ROMs/psx/RPG/Vagrant Story (USA).chd"), plan.move)
        assertEquals(emptyList<Long>(), plan.remove)
    }

    @Test
    fun theSamePathInsideTheSystemFolderWinsOverTheName() {
        val plan = LibraryRepository.plan(
            existing = listOf(
                game(1, "/storage/AAAA-1111/ROMs/psx/USA/Game.chd"),
                game(2, "/storage/AAAA-1111/ROMs/psx/Japan/Game.chd"),
            ),
            found = found(
                "/storage/BBBB-2222/ROMs/psx/Japan/Game.chd" to "psx",
                "/storage/BBBB-2222/ROMs/psx/USA/Game.chd" to "psx",
            ),
            unreadable = emptyList(),
        )
        assertEquals(
            mapOf(1L to "/storage/BBBB-2222/ROMs/psx/USA/Game.chd", 2L to "/storage/BBBB-2222/ROMs/psx/Japan/Game.chd"),
            plan.move,
        )
    }

    @Test
    fun anAmbiguousMatchIsNotGuessed() {
        val plan = LibraryRepository.plan(
            existing = listOf(game(1, "/r/psx/A/Game.chd"), game(2, "/r/psx/B/Game.chd")),
            found = found("/r/psx/C/Game.chd" to "psx"),
            unreadable = emptyList(),
        )
        assertEquals(emptyMap<Long, String>(), plan.move)
        assertEquals(listOf("/r/psx/C/Game.chd"), plan.add.map { it.path })
        assertEquals(listOf(1L, 2L), plan.remove)
    }

    @Test
    fun anotherSystemIsAnotherGame() {
        val plan = LibraryRepository.plan(
            existing = listOf(game(1, "/r/gba/Game.zip", platform = "gba")),
            found = found("/r/gbc/Game.zip" to "gbc"),
            unreadable = emptyList(),
        )
        assertEquals(emptyMap<Long, String>(), plan.move)
        assertEquals(listOf(1L), plan.remove)
    }

    @Test
    fun gamesOnACardThatIsOutStay() {
        val plan = LibraryRepository.plan(
            existing = listOf(game(1, "/storage/AAAA-1111/ROMs/psx/Game.chd"), game(2, "/storage/emulated/0/ROMs/psx/Gone.chd")),
            found = emptyMap(),
            unreadable = listOf("/storage/AAAA-1111/ROMs"),
        )
        assertEquals(listOf(2L), plan.remove)
        assertEquals(emptyMap<Long, String>(), plan.move)
    }

    @Test
    fun untouchedArcadeTitlesTakeTheFullName() {
        val plan = LibraryRepository.plan(
            existing = listOf(game(1, "/r/arcade/sf2.zip", platform = "arcade"), game(2, "/r/arcade/kof98.zip", title = "My KOF", platform = "arcade")),
            found = mapOf(
                "/r/arcade/sf2.zip" to ScannedRom("/r/arcade/sf2.zip", "arcade", "Street Fighter II"),
                "/r/arcade/kof98.zip" to ScannedRom("/r/arcade/kof98.zip", "arcade", "The King of Fighters '98"),
            ),
            unreadable = emptyList(),
        )
        assertEquals(mapOf(1L to "Street Fighter II"), plan.retitle)
    }
}
