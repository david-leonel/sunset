package io.github.davidleonel.sunset.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class EsDeTest {
    // ES-DE writes the alternative emulator and the game list side by side, two top-level elements.
    private val gameList = """
        <?xml version="1.0"?>
        <alternativeEmulator>
            <label>DuckStation (Standalone)</label>
        </alternativeEmulator>
        <gameList>
            <game>
                <path>./Final Fantasy VII (USA).m3u</path>
                <name>Final Fantasy VII</name>
                <desc>Cloud &amp; friends fight &lt;Shinra&gt;.&#10;Part two&#x21;</desc>
                <releasedate>19970907T000000</releasedate>
                <developer>Square</developer>
                <publisher>Sony Computer Entertainment</publisher>
                <genre>Role Playing Game</genre>
                <players>1</players>
            </game>
            <game id="123" source="ScreenScraper.fr">
                <path>./Multidisc/Legend of Dragoon, The (USA) (Disc 1).chd</path>
                <releasedate>19700101T000000</releasedate>
                <genre>RPG</genre>
            </game>
            <game>
                <path>./Only Favorite.chd</path>
                <favorite>true</favorite>
            </game>
            <game>
                <path>/storage/emulated/0/ROMs/psx/Sub/Absolute.chd</path>
                <desc>Written with an absolute path.</desc>
            </game>
            <folder>
                <path>./Multidisc</path>
                <desc>A folder, not a game.</desc>
            </folder>
        </gameList>
    """.trimIndent()

    @Test
    fun readsGames() {
        val games = EsDe.parseGameList(gameList, "psx")
        val ff7 = games.getValue("final fantasy vii (usa).m3u")
        assertEquals("Cloud & friends fight <Shinra>.\nPart two!", ff7.description)
        assertEquals("1997", ff7.year)
        assertEquals("Square", ff7.developer)
        assertEquals("Sony Computer Entertainment", ff7.publisher)
        assertEquals("Role Playing Game", ff7.genre)
        assertEquals("1", ff7.players)
    }

    @Test
    fun keepsSubfoldersAndDropsTheUnixEpoch() {
        val dragoon = EsDe.parseGameList(gameList, "psx").getValue("multidisc/legend of dragoon, the (usa) (disc 1).chd")
        assertNull(dragoon.year)
        assertEquals("RPG", dragoon.genre)
    }

    @Test
    fun leavesOutGamesWithNothingToShowAndFolders() {
        val games = EsDe.parseGameList(gameList, "psx")
        assertFalse("only favorite.chd" in games)
        assertFalse("multidisc" in games)
    }

    @Test
    fun cutsAbsolutePathsAfterTheSystemFolder() {
        assertEquals("Written with an absolute path.", EsDe.parseGameList(gameList, "psx").getValue("sub/absolute.chd").description)
    }
}
