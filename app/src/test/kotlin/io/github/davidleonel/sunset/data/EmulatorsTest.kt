package io.github.davidleonel.sunset.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class EmulatorsTest {
    @Before
    fun setUp() {
        TestDefinitions.install()
    }

    private fun game(path: String, platform: String, emulatorId: String? = null) =
        Game(id = 1, kind = GameKind.ROM, title = "Game", platformId = platform, path = path, emulatorId = emulatorId)

    private val psx get() = Platforms.byId("psx")!!
    private val windows get() = Platforms.byId("windows")!!

    @Test
    fun theFirstInstalledOneInTheSystemsOrder() {
        assertEquals("retroarch64", Emulators.resolve(psx, emptyMap(), setOf("retroarch", "retroarch64"))?.id)
        assertEquals("duckstation", Emulators.resolve(psx, emptyMap(), setOf("retroarch64", "duckstation"))?.id)
        assertNull(Emulators.resolve(psx, emptyMap(), emptySet()))
    }

    @Test
    fun aChoiceForTheSystemWins() {
        val installed = setOf("retroarch64", "duckstation")
        assertEquals("retroarch64", Emulators.resolve(psx, mapOf("psx" to "retroarch64"), installed)?.id)
        // A choice that doesn't suit the system is ignored.
        assertEquals("duckstation", Emulators.resolve(psx, mapOf("psx" to "dolphin"), installed)?.id)
    }

    @Test
    fun aChoiceForTheGameWinsWhileItIsInstalled() {
        val installed = setOf("retroarch64", "duckstation")
        assertEquals("retroarch64", Emulators.forGame(game("/r/psx/a.chd", "psx", "retroarch64"), psx, emptyMap(), installed)?.id)
        assertEquals("duckstation", Emulators.forGame(game("/r/psx/a.chd", "psx", "retroarch"), psx, emptyMap(), installed)?.id)
    }

    @Test
    fun windowsFilesGoToAnEmulatorThatTakesThem() {
        val installed = setOf("winlator", "gamenative")
        val choices = mapOf("windows" to "winlator")
        assertEquals("winlator", Emulators.forGame(game("/r/windows/Hollow Knight.desktop", "windows"), windows, choices, installed)?.id)
        assertEquals("gamenative", Emulators.forGame(game("/r/windows/Broforce.steam", "windows"), windows, choices, installed)?.id)
        // Nothing installed takes .steam files.
        assertNull(Emulators.forGame(game("/r/windows/Broforce.steam", "windows"), windows, emptyMap(), setOf("winlator")))
        assertEquals(listOf("gamenative", "gamehublite", "gamehublite2"), Emulators.candidates(windows, game("/r/windows/x.steam", "windows")).map { it.id })
    }

    @Test
    fun retroArchNeedsACore() {
        val noCore = Platform("x", "X", listOf("x"), setOf("x"), listOf("retroarch64", "vita3k"), retroArchCore = null)
        assertEquals(listOf("vita3k"), Emulators.candidates(noCore).map { it.id })
        assertEquals(listOf("retroarch64", "vita3k"), Emulators.candidates(noCore.copy(retroArchCore = "core.so")).map { it.id })
    }
}
