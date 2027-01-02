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
)

object Platforms {
    private val RA = listOf("retroarch64", "retroarch")
    private val ZIP = setOf("zip", "7z")

    val all: List<Platform> = listOf(
        Platform("nes", "Nintendo Entertainment System", listOf("nes", "famicom"), setOf("nes", "unf", "unif") + ZIP, RA, "fceumm_libretro_android.so"),
        Platform("snes", "Super Nintendo", listOf("snes", "sfc", "superfamicom"), setOf("sfc", "smc", "fig", "swc") + ZIP, RA, "snes9x_libretro_android.so"),
        Platform("n64", "Nintendo 64", listOf("n64"), setOf("n64", "z64", "v64") + ZIP, listOf("mupen64plusfz") + RA, "mupen64plus_next_gles3_libretro_android.so"),
        Platform("gb", "Game Boy", listOf("gb", "gameboy"), setOf("gb") + ZIP, RA, "gambatte_libretro_android.so"),
        Platform("gbc", "Game Boy Color", listOf("gbc"), setOf("gbc") + ZIP, RA, "gambatte_libretro_android.so"),
        Platform("gba", "Game Boy Advance", listOf("gba"), setOf("gba") + ZIP, RA, "mgba_libretro_android.so"),
        Platform("nds", "Nintendo DS", listOf("nds", "ds"), setOf("nds", "dsi"), listOf("melonds", "drastic")),
        Platform(
            "n3ds", "Nintendo 3DS", listOf("n3ds", "3ds"),
            setOf("3ds", "3dsx", "app", "axf", "cci", "cxi", "elf", "z3dsx", "zcci", "zcxi") + ZIP,
            listOf("azahar", "lime3ds", "azaharplus", "citra", "mandarine", "panda3ds") + RA,
            // The name RetroArch gives the Azahar core it downloads (as in ES-DE).
            "azahar_libretro.so",
        ),
        Platform("gc", "Nintendo GameCube", listOf("gc", "gamecube"), setOf("iso", "gcm", "rvz", "ciso", "gcz", "wia", "tgc", "m3u"), listOf("dolphin")),
        Platform("wii", "Nintendo Wii", listOf("wii"), setOf("iso", "rvz", "wbfs", "wia", "ciso", "gcz"), listOf("dolphin")),
        Platform("wiiu", "Nintendo Wii U", listOf("wiiu"), setOf("elf", "rpx", "tmd", "wua", "wud", "wuhb", "wux"), listOf("cemu", "cemuold")),
        Platform("switch", "Nintendo Switch", listOf("switch", "nsw"), setOf("nsp", "xci", "nro"), listOf("eden", "yuzu", "yuzuea", "sudachi")),
        Platform("psx", "PlayStation", listOf("psx", "ps1", "psone", "playstation"), setOf("cue", "chd", "iso", "pbp", "m3u"), listOf("duckstation") + RA, "pcsx_rearmed_libretro_android.so"),
        Platform(
            "ps2", "PlayStation 2", listOf("ps2"), setOf("iso", "chd", "cso", "gz", "m3u"),
            listOf("armsx2", "armsx2play", "armsx2nightly", "nethersx2", "nethersx2turnip", "nethersx2classic"),
        ),
        // A PS3 game is a folder named "<game>.ps3", an ISO, or a "<game>.ps3" file with the id of a
        // game installed in the emulator.
        Platform(
            "ps3", "PlayStation 3", listOf("ps3"), setOf("iso", "ps3"),
            listOf("aps3epremium", "aps3e", "armsx3", "emucorec"), folderGames = setOf("ps3"),
        ),
        Platform("psvita", "PlayStation Vita", listOf("psvita", "vita"), setOf("psvita"), listOf("vita3k")),
        Platform("psp", "PlayStation Portable", listOf("psp"), setOf("iso", "cso", "pbp", "chd"), listOf("ppsspp", "ppssppgold") + RA, "ppsspp_libretro_android.so"),
        Platform("genesis", "Sega Genesis / Mega Drive", listOf("genesis", "megadrive", "md"), setOf("md", "gen", "smd", "bin") + ZIP, RA, "genesis_plus_gx_libretro_android.so"),
        Platform("mastersystem", "Sega Master System", listOf("mastersystem", "sms"), setOf("sms") + ZIP, RA, "genesis_plus_gx_libretro_android.so"),
        Platform("gamegear", "Sega Game Gear", listOf("gamegear", "gg"), setOf("gg") + ZIP, RA, "genesis_plus_gx_libretro_android.so"),
        Platform("saturn", "Sega Saturn", listOf("saturn"), setOf("cue", "chd", "iso", "mdf", "m3u"), RA, "yabasanshiro_libretro_android.so"),
        Platform("dreamcast", "Sega Dreamcast", listOf("dreamcast", "dc"), setOf("cdi", "gdi", "chd", "cue", "m3u"), listOf("flycast", "redream") + RA, "flycast_libretro_android.so"),
        Platform("pcengine", "PC Engine / TurboGrafx-16", listOf("pcengine", "tg16", "pce"), setOf("pce", "sgx") + ZIP, RA, "mednafen_pce_fast_libretro_android.so"),
        Platform("neogeo", "Neo Geo", listOf("neogeo"), ZIP, RA, "fbneo_libretro_android.so"),
        Platform("arcade", "Arcade", listOf("arcade", "mame", "fbneo", "fba"), ZIP, RA, "fbneo_libretro_android.so"),
        Platform("xbox", "Xbox", listOf("xbox"), setOf("iso", "xiso"), listOf("hakux", "x1box", "xenra")),
        Platform("xbox360", "Xbox 360", listOf("xbox360"), setOf("iso", "zar", "xex"), listOf("xendroidplus", "xendroid", "ax360e", "ax360efree", "xenra")),
        Platform("atari2600", "Atari 2600", listOf("atari2600"), setOf("a26", "bin") + ZIP, RA, "stella_libretro_android.so"),
        // Windows games: the .desktop shortcuts Winlator exports, or store files that hold a game's
        // id (.steam, as GameNative exports them). ES-DE's "windows" and "steam" folders both count.
        Platform(
            "windows", "Windows", listOf("windows", "steam"), setOf("desktop", "steam", "epic", "gog", "amazon", "pcgame"),
            listOf("winlator", "winlatorcmod", "winlatorvanilla", "winlatorproot", "winnative", "gamenative", "gamehublite", "gamehublite2"),
        ),
        // Switch games built by Peanuts Native. They have no folder of their own: RomScanner finds the
        // app's ".nutshell" entries wherever they are (see PeanutsNative).
        Platform(
            PeanutsNative.PLATFORM_ID, "Peanuts Native", emptyList(), setOf(PeanutsNative.EXTENSION),
            listOf("peanutsnative"), recomp = true,
        ),
        // Switch 2 games for Banana Native, as the .nup files frontends list for it (its own docs put
        // them in ROMs/banananative). Banana Native starts a game whose build is ready, and opens
        // itself on that game otherwise.
        Platform("banananative", "Banana Native", listOf("banananative"), setOf("nup"), listOf("banananative"), recomp = true),
        // Ports that Recompa installed as Android apps. They are found among the installed apps, not
        // in folders, and start like any app (see Recompa).
        Platform(Recompa.PLATFORM_ID, "Recompa", emptyList(), emptySet(), emptyList(), recomp = true),
    )

    private val byIdMap = all.associateBy { it.id }

    fun byId(id: String?): Platform? = if (id == null) null else byIdMap[id]

    fun byFolder(folderName: String): Platform? {
        val name = folderName.lowercase()
        return all.firstOrNull { name in it.folders }
    }
}
