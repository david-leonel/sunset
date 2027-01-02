package io.github.davidleonel.sunset.data

/**
 * A game system. [folders] are the folder names (lowercase) that are recognised inside the ROM
 * folder, following the naming used by ES-DE / Daijishō ("psx", "gc", "snes", ...).
 * [emulators] is the preference order of emulator ids (see [Emulators]).
 * [recomp] marks games that run natively instead of in an emulator (the Groups menu style lists
 * them under Recomps instead of Emulation).
 * [folderGames] are the extensions of folders that are one game each ("Demon's Souls.ps3"), which
 * the scanner lists instead of looking inside.
 */
data class Platform(
    val id: String,
    val name: String,
    val folders: List<String>,
    val extensions: Set<String>,
    val emulators: List<String>,
    val retroArchCore: String? = null,
    val recomp: Boolean = false,
    val folderGames: Set<String> = emptySet(),
    /** ScreenScraper's id for the system, to look its games up there. */
    val screenScraperId: Int? = null,
)

/**
 * The systems Sunset knows: those in `assets/systems/platforms.json` (which a file of the player's
 * can change, see [Definitions]), then the two whose games aren't files in a system folder.
 */
object Platforms {
    /** Found by their own code, not by folder, so they are defined here and can't be changed. */
    private val BUILT_IN = listOf(
        // Switch games built by Peanuts Native. They have no folder of their own: RomScanner finds the
        // app's ".nutshell" entries wherever they are (see PeanutsNative). Peanuts Native builds Switch
        // games, so ScreenScraper looks them up as Switch games.
        Platform(
            PeanutsNative.PLATFORM_ID, "Peanuts Native", emptyList(), setOf(PeanutsNative.EXTENSION),
            listOf("peanutsnative"), recomp = true, screenScraperId = 225,
        ),
        // Ports that Recompa installed as Android apps. They are found among the installed apps, not
        // in folders, and start like any app (see Recompa).
        Platform(Recompa.PLATFORM_ID, "Recompa", emptyList(), emptySet(), emptyList(), recomp = true),
    )

    private class Known(list: List<Platform>) {
        val all = list.filter { platform -> BUILT_IN.none { it.id == platform.id } } + BUILT_IN
        val byId = all.associateBy { it.id }
    }

    @Volatile
    private var known = Known(emptyList())

    val all: List<Platform> get() = known.all

    fun install(list: List<Platform>) {
        known = Known(list)
    }

    fun byId(id: String?): Platform? = if (id == null) null else known.byId[id]

    fun byFolder(folderName: String): Platform? {
        val name = folderName.lowercase()
        return all.firstOrNull { name in it.folders }
    }
}
