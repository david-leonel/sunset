package io.github.davidleonel.sunset.data

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class RomScannerTest {
    private lateinit var root: File

    @Before
    fun setUp() {
        TestDefinitions.install()
        root = Files.createTempDirectory("roms").toFile()
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun file(path: String, text: String = ""): File =
        File(root, path).apply {
            parentFile?.mkdirs()
            writeText(text)
        }

    private fun games(folder: String): List<String> {
        val platform = requireNotNull(Platforms.byFolder(folder))
        return RomScanner.gamesIn(File(root, folder), platform).map { it.relativeTo(File(root, folder)).invariantSeparatorsPath }
    }

    @Test
    fun playlistStandsForItsDiscs() {
        file("psx/Final Fantasy VII (USA) (Disc 1).cue", "FILE \"Final Fantasy VII (USA) (Disc 1).bin\" BINARY")
        file("psx/Final Fantasy VII (USA) (Disc 2).cue")
        file("psx/Final Fantasy VII (USA) (Disc 3).cue")
        file(
            "psx/Final Fantasy VII (USA).m3u",
            "\uFEFF#EXTM3U\nFinal Fantasy VII (USA) (Disc 1).cue\nfinal fantasy vii (usa) (disc 2).cue\r\n\nFinal Fantasy VII (USA) (Disc 3).cue\n",
        )
        assertEquals(listOf("Final Fantasy VII (USA).m3u"), games("psx"))
    }

    @Test
    fun playlistFindsDiscsInASubfolder() {
        file("saturn/.discs/Panzer Dragoon Saga (Disc 1).chd")
        file("saturn/.discs/Panzer Dragoon Saga (Disc 2).chd")
        file("saturn/Panzer Dragoon Saga.m3u", ".discs\\Panzer Dragoon Saga (Disc 1).chd\n.discs/Panzer Dragoon Saga (Disc 2).chd")
        assertEquals(listOf("Panzer Dragoon Saga.m3u"), games("saturn"))
    }

    @Test
    fun withoutPlaylistOnlyTheFirstDiscIsListed() {
        file("psx/Metal Gear Solid (USA) (Disc 2).chd")
        file("psx/Metal Gear Solid (USA) (Disc 1).chd")
        file("psx/Resident Evil 2 (USA) (Disc B).chd")
        file("psx/Resident Evil 2 (USA) (Disc A).chd")
        file("psx/Riven (USA) (CD 2 of 5).chd")
        file("psx/Riven (USA) (CD 3 of 5).chd")
        file("psx/Crash Bandicoot (USA).chd")
        assertEquals(
            listOf("Crash Bandicoot (USA).chd", "Metal Gear Solid (USA) (Disc 1).chd", "Resident Evil 2 (USA) (Disc A).chd", "Riven (USA) (CD 2 of 5).chd"),
            games("psx"),
        )
    }

    @Test
    fun tracksOfACueSheetAreNotListed() {
        file("psx/Game (USA).cue", "FILE \"Game (USA).iso\" BINARY\n  TRACK 01 MODE2/2352\n")
        file("psx/Game (USA).iso")
        file("psx/Other (USA).iso")
        assertEquals(listOf("Game (USA).cue", "Other (USA).iso"), games("psx"))
    }

    @Test
    fun readsGdiTracks() {
        val gdi = file("dreamcast/Crazy Taxi.gdi", "3\n1 0 4 2352 track01.bin 0\n2 756 0 2352 \"track 02.raw\" 0\n3 45000 4 2352 track03.bin 0\n")
        assertEquals(listOf("track01.bin", "track 02.raw", "track03.bin"), RomScanner.gdiTracks(gdi))
    }

    @Test
    fun ps3GameFoldersAreGamesAndNotLookedInto() {
        file("ps3/Demon's Souls.ps3/PS3_GAME/USRDIR/EBOOT.BIN")
        file("ps3/Demon's Souls.ps3/PS3_GAME/extra.iso")
        file("ps3/Journey.ps3", "NPUA80069")
        file("ps3/Folder/Heavy Rain.iso")
        assertEquals(listOf("Demon's Souls.ps3", "Folder/Heavy Rain.iso", "Journey.ps3"), games("ps3"))
    }

    @Test
    fun otherSystemsDontTakeFolders() {
        file("psx/Game.m3u/Game.cue")
        assertEquals(listOf("Game.m3u/Game.cue"), games("psx"))
    }

    @Test
    fun discNumbers() {
        assertEquals(1, RomScanner.discNumber("Game (Disc 1).cue"))
        assertEquals(2, RomScanner.discNumber("Game (disk B).chd"))
        assertEquals(3, RomScanner.discNumber("Game (CD 3 of 4).chd"))
        assertNull(RomScanner.discNumber("Sonic CD (USA).chd"))
        assertNull(RomScanner.discNumber("Game (CD 32X).chd"))
    }

    @Test
    fun arcadeTitles() {
        assertEquals("Street Fighter II: The World Warrior", RomScanner.arcadeTitle("Street Fighter II: The World Warrior (World 910522)"))
        assertEquals("Puzzle Bobble", RomScanner.arcadeTitle("Puzzle Bobble / Bust-A-Move (Neo-Geo) (NGM-083)"))
        assertEquals("Metal Slug - Super Vehicle-001", RomScanner.arcadeTitle("Metal Slug - Super Vehicle-001"))
    }

    @Test
    fun cleanTitles() {
        assertEquals("The Legend of Zelda", RomScanner.cleanTitle("Legend of Zelda, The (USA) (Rev 1).nes"))
        assertEquals("Final Fantasy VII", RomScanner.cleanTitle("Final Fantasy VII (USA) (Disc 1).cue"))
    }
}
