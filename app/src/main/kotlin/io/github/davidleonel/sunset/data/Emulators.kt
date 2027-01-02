package io.github.davidleonel.sunset.data

import android.content.Intent

/**
 * One way of handing a game to an emulator: the intent's action, categories, data and extras.
 *
 * Templates (used in [data] and the extras) are filled in at launch time:
 *   {path}     full path of the game file, or of the game folder   /storage/emulated/0/ROMs/psp/Game.iso
 *   {safuri}   content:// URI for the file, through the ROM folder picked in Settings (ES-DE's %ROMSAF%).
 *              Emulators read the game this way without needing access to all files
 *   {provider} content:// URI for the file, served by Sunset itself (ES-DE's %ROMPROVIDER%). Only the one
 *              file can be read through it, so it doesn't suit a .cue with separate tracks
 *   {name}     file name without extension
 *   {content}  the file's first line: the title id in a .psvita file, the app id in a .steam file
 *   {store}    the store a Windows game file is from, by its extension: STEAM, EPIC, GOG, AMAZON or
 *              CUSTOM_GAME (.pcgame)
 *   {package}  the emulator's package name
 *   {core}     RetroArch core path for the game's platform
 *   {config}   RetroArch config path
 * content:// URIs are shared with the emulator for reading, wherever they are in the intent.
 */
data class Launch(
    /** null starts the activity without an action. */
    val action: String? = Intent.ACTION_MAIN,
    val categories: List<String> = emptyList(),
    val data: String? = null,
    val extras: List<Pair<String, String>> = emptyList(),
    val boolExtras: List<Pair<String, Boolean>> = emptyList(),
    /** Whole-number extras: the template has to fill in to a number (GameNative's app id). */
    val intExtras: List<Pair<String, String>> = emptyList(),
    /** Extras that are a list of strings (Vita3K wants its command line as one). */
    val arrayExtras: List<Pair<String, List<String>>> = emptyList(),
) {
    /** Every template in this launch. */
    val templates: List<String>
        get() = listOfNotNull(data) + extras.map { it.second } + intExtras.map { it.second } +
            arrayExtras.flatMap { it.second }
}

/** A kind of game: files with one of [extensions] (lowercase), or game folders when [folders]. */
data class GameFiles(val extensions: Set<String> = emptySet(), val folders: Boolean = false) {
    fun matches(extension: String, isFolder: Boolean): Boolean =
        if (isFolder) folders else extension.lowercase() in extensions
}

/**
 * How to start an emulator with a game. This is the file to edit when an emulator refuses to
 * launch a game or when you want to add another emulator.
 *
 * The launches follow the commands ES-DE uses on Android (resources/systems/android/es_systems.xml
 * and es_find_rules.xml in its repository), which its team tests on devices. Sunset always starts
 * the emulator in a fresh task (NEW_TASK and CLEAR_TASK), which covers ES-DE's CLEAR_TOP too.
 */
data class Emulator(
    val id: String,
    val name: String,
    val packageName: String,
    /** Fully-qualified activity class name. */
    val activity: String,
    val launch: Launch = Launch(),
    /**
     * Other launches for some kinds of game, tried in order before [launch]. aPS3e, for one, is
     * handed a game folder, a game id file and an ISO in three different ways.
     */
    val launchesFor: List<Pair<GameFiles, Launch>> = emptyList(),
    /**
     * The file extensions it can start, or null for every file of its platforms. On Windows,
     * Winlator starts .desktop shortcuts and GameNative store files like .steam.
     */
    val accepts: Set<String>? = null,
    /** Activities of older versions, tried when the installed version doesn't have [activity]. */
    val oldActivities: List<String> = emptyList(),
    val needsCore: Boolean = false,
    /**
     * For emulators with no known way to start a game from outside: [activity] is empty and
     * Sunset just opens the emulator, where you pick the game yourself.
     */
    val opensOnly: Boolean = activity.isEmpty(),
) {
    fun accepts(extension: String): Boolean = accepts == null || extension.lowercase() in accepts

    /** The launch for a game file with [extension] (or a game folder). */
    fun launchFor(extension: String, isFolder: Boolean): Launch =
        launchesFor.firstOrNull { (files, _) -> files.matches(extension, isFolder) }?.second ?: launch
}

object Emulators {
    private const val RETROARCH_ACTIVITY = "com.retroarch.browser.retroactivity.RetroActivityFuture"
    private const val VIEW = Intent.ACTION_VIEW

    private fun retroArch(id: String, name: String, packageName: String) = Emulator(
        id = id,
        name = name,
        packageName = packageName,
        activity = RETROARCH_ACTIVITY,
        launch = Launch(
            extras = listOf(
                "ROM" to "{path}",
                "LIBRETRO" to "{core}",
                "CONFIGFILE" to "{config}",
            ),
        ),
        needsCore = true,
    )

    /** Azahar and the other Citra forks share Citra's activity and take the game as the data. */
    private fun citra(id: String, name: String, packageName: String, activity: String = "org.citra.citra_emu.activities.EmulationActivity") =
        Emulator(id, name, packageName, activity, Launch(action = null, data = "{safuri}"))

    private fun armsx2(id: String, name: String, packageName: String, oldActivities: List<String> = emptyList()) =
        Emulator(id, name, packageName, "com.armsx2.MainActivity", Launch(VIEW, data = "{safuri}"), oldActivities = oldActivities)

    private fun netherSx2(id: String, name: String, packageName: String) = Emulator(
        id, name, packageName, "xyz.aethersx2.android.EmulationActivity",
        Launch(extras = listOf("bootPath" to "{safuri}")),
    )

    private fun xenDroid(id: String, name: String, packageName: String) =
        Emulator(id, name, packageName, "xendroid.compose.EmulatorHostActivity", Launch(action = null, data = "{safuri}"))

    /** aPS3e takes a game folder as a path, a game id file as the folder aPS3e installed it to, and an ISO as a URI. */
    private fun aps3e(id: String, name: String, packageName: String) = Emulator(
        id, name, packageName, "aenu.aps3e.EmulatorActivity",
        launch = Launch("aenu.intent.action.APS3E", extras = listOf("iso_uri" to "{safuri}")),
        launchesFor = listOf(
            GameFiles(folders = true) to Launch("aenu.intent.action.APS3E", extras = listOf("game_dir" to "{path}")),
            GameFiles(setOf("ps3")) to Launch(
                "aenu.intent.action.APS3E",
                extras = listOf("game_dir" to "/storage/emulated/0/Android/data/{package}/files/aps3e/config/dev_hdd0/game/{content}"),
            ),
        ),
    )

    /** Winlator and its forks start the .desktop shortcuts their "Export for Frontend" writes. */
    private val WINDOWS_SHORTCUTS = setOf("desktop")

    private fun winlator(id: String, name: String, packageName: String, activity: String) = Emulator(
        id, name, packageName, activity,
        Launch(action = null, extras = listOf("shortcut_path" to "{path}")),
        accepts = WINDOWS_SHORTCUTS,
    )

    /** GameHub Lite starts Steam games by their app id, the content of a .steam file. */
    private fun gameHubLite(id: String, name: String, packageName: String) = Emulator(
        id, name, packageName, "com.xj.landscape.launcher.ui.gamedetail.GameDetailActivity",
        Launch(
            "gamehub.lite.LAUNCH_GAME",
            extras = listOf("steamAppId" to "{content}", "localGameId" to "{content}"),
            boolExtras = listOf("autoStartGame" to true),
        ),
        accepts = setOf("steam"),
    )

    val all: List<Emulator> = listOf(
        retroArch("retroarch64", "RetroArch (64-bit)", "com.retroarch.aarch64"),
        retroArch("retroarch", "RetroArch", "com.retroarch"),
        Emulator(
            id = "dolphin",
            name = "Dolphin",
            packageName = "org.dolphinemu.dolphinemu",
            activity = "org.dolphinemu.dolphinemu.ui.main.TvMainActivity",
            launch = Launch(
                categories = listOf(Intent.CATEGORY_LEANBACK_LAUNCHER),
                extras = listOf("AutoStartFile" to "{safuri}"),
            ),
        ),
        Emulator(
            id = "eden",
            name = "Eden",
            packageName = "dev.eden.eden_emulator",
            activity = "org.yuzu.yuzu_emu.activities.EmulationActivity",
            launch = Launch("android.nfc.action.TECH_DISCOVERED", data = "{provider}"),
        ),
        Emulator("yuzu", "Yuzu", "org.yuzu.yuzu_emu", "org.yuzu.yuzu_emu.activities.EmulationActivity", Launch(VIEW, data = "{safuri}")),
        Emulator("yuzuea", "Yuzu Early Access", "org.yuzu.yuzu_emu.ea", "org.yuzu.yuzu_emu.activities.EmulationActivity", Launch(VIEW, data = "{safuri}")),
        Emulator("sudachi", "Sudachi", "org.sudachi.sudachi_emu", "org.sudachi.sudachi_emu.activities.EmulationActivity", Launch(VIEW, data = "{safuri}")),
        Emulator(
            "ppsspp", "PPSSPP", "org.ppsspp.ppsspp", "org.ppsspp.ppsspp.PpssppActivity",
            Launch(VIEW, categories = listOf(Intent.CATEGORY_DEFAULT), data = "{safuri}"),
        ),
        Emulator(
            "ppssppgold", "PPSSPP Gold", "org.ppsspp.ppssppgold", "org.ppsspp.ppsspp.PpssppActivity",
            Launch(VIEW, categories = listOf(Intent.CATEGORY_DEFAULT), data = "{safuri}"),
        ),
        armsx2("armsx2", "ARMSX2", "com.armsx2"),
        armsx2("armsx2play", "ARMSX2 (Play Store)", "come.nanodata.armsx2", oldActivities = listOf("kr.co.iefriends.pcsx2.MainActivity")),
        armsx2("armsx2nightly", "ARMSX2 Nightly", "com.armsx2.nightly"),
        Emulator(
            "vita3k", "Vita3K", "org.vita3k.emulator", "org.vita3k.emulator.Emulator",
            Launch(action = null, arrayExtras = listOf("AppStartParameters" to listOf("-r", "{content}"))),
        ),
        Emulator("hakux", "hakuX", "com.rfandango.haku_x", "com.rfandango.haku_x.LauncherActivity", Launch(VIEW, data = "{safuri}")),
        Emulator("x1box", "X1 BOX", "com.izzy2lost.x1box", "com.izzy2lost.x1box.LauncherActivity", Launch(VIEW, data = "{safuri}")),
        Emulator("xenra", "Xenra", "Ali.Xanite", "Ali.Xanite.LauncherActivity", Launch(action = null, data = "{safuri}")),
        xenDroid("xendroidplus", "Xendroid Plus", "xendroid.compose.fork"),
        xenDroid("xendroid", "Xendroid", "xendroid.compose"),
        Emulator(
            "ax360e", "aX360e", "aenu.ax360e", "aenu.ax360e.EmulatorActivity",
            Launch("aenu.intent.action.AX360E", extras = listOf("game_uri" to "{safuri}")),
        ),
        Emulator(
            "ax360efree", "aX360e (free)", "aenu.ax360e.free", "aenu.ax360e.EmulatorActivity",
            Launch("aenu.intent.action.AX360E", extras = listOf("game_uri" to "{safuri}")),
        ),
        netherSx2("nethersx2", "NetherSX2 / AetherSX2", "xyz.aethersx2.android"),
        netherSx2("nethersx2turnip", "NetherSX2 Turnip", "xyz.aethersx2.tturnip"),
        netherSx2("nethersx2classic", "NetherSX2 Turnip Classic", "xyz.aethersx2.cturnip"),
        Emulator(
            "duckstation", "DuckStation", "com.github.stenzek.duckstation", "com.github.stenzek.duckstation.EmulationActivity",
            Launch(action = null, extras = listOf("bootPath" to "{safuri}"), boolExtras = listOf("resumeState" to false)),
        ),
        Emulator(
            "melonds", "melonDS", "me.magnum.melonds", "me.magnum.melonds.ui.emulator.EmulatorActivity",
            Launch("me.magnum.melonds.LAUNCH_ROM", extras = listOf("uri" to "{safuri}")),
        ),
        Emulator("drastic", "DraStic", "com.dsemu.drastic", "com.dsemu.drastic.DraSticActivity", Launch(action = null, data = "{safuri}")),
        Emulator("flycast", "Flycast", "com.flycast.emulator", "com.flycast.emulator.MainActivity", Launch(VIEW, data = "{safuri}")),
        Emulator("redream", "Redream", "io.recompiled.redream", "io.recompiled.redream.MainActivity", Launch(VIEW, data = "{safuri}")),
        // Peanuts Native and Banana Native share a launch alias for frontends, "<application id>.Launch".
        // It has no intent filters on purpose and takes the game file's path in the extra "game"; a game
        // that needs something first (a build, a key) opens the app on that game instead.
        // Peanuts Native: peanuts-docs/players/LAUNCHERS.md. Banana Native: android/FRONTENDS.md.
        Emulator(
            "peanutsnative", "Peanuts Native", "dev.nxnative.android.peanuts", "dev.nxnative.android.peanuts.Launch",
            Launch(extras = listOf("game" to "{path}")),
        ),
        Emulator(
            "banananative", "Banana Native", "dev.bananative.android", "dev.bananative.android.Launch",
            Launch(extras = listOf("game" to "{path}")),
        ),
        Emulator(
            "mupen64plusfz", "Mupen64Plus FZ", "org.mupen64plusae.v3.fzurita", "paulscode.android.mupen64plusae.SplashActivity",
            Launch(VIEW, data = "{safuri}"),
        ),
        // Nintendo 3DS.
        citra("azahar", "Azahar", "org.azahar_emu.azahar"),
        citra("lime3ds", "Lime3DS", "io.github.lime3ds.android"),
        citra("azaharplus", "AzaharPlus", "io.github.azaharplus.android"),
        citra("citra", "Citra", "org.citra.citra_emu"),
        citra("mandarine", "Mandarine", "io.github.mandarine3ds.mandarine", "io.github.mandarine3ds.mandarine.activities.EmulationActivity"),
        Emulator("panda3ds", "Panda3DS", "com.panda3ds.pandroid", "com.panda3ds.pandroid.app.MainActivity", Launch(action = null, data = "{provider}")),
        // Wii U: Cemu's package was renamed once.
        Emulator("cemu", "Cemu", "info.cemu.cemu", "info.cemu.cemu.emulation.EmulationActivity", Launch(action = null, data = "{safuri}")),
        Emulator("cemuold", "Cemu (info.cemu.Cemu)", "info.cemu.Cemu", "info.cemu.Cemu.emulation.EmulationActivity", Launch(action = null, data = "{safuri}")),
        // PlayStation 3. A game is a folder named "<game>.ps3", an ISO, or a "<game>.ps3" file that
        // holds the id of a game installed in the emulator (BLUS30443).
        aps3e("aps3epremium", "aPS3e Premium", "aenu.aps3e.premium"),
        aps3e("aps3e", "aPS3e", "aenu.aps3e"),
        Emulator(
            "armsx3", "ARMSX3", "com.armsx3", "com.armsx2.Main",
            launch = Launch(action = null, extras = listOf("path" to "{path}")),
            launchesFor = listOf(GameFiles(setOf("ps3")) to Launch(VIEW, extras = listOf("title_id" to "{content}"))),
        ),
        Emulator("emucorec", "EmuCoreC", "com.sbro.emucorec", "com.sbro.emucorec.core.ps3.Emulator", Launch(action = null, extras = listOf("gamePath" to "{path}"))),
        // Windows games, through Winlator's shortcuts or a store's app id.
        winlator("winlator", "Winlator", "com.winlator", "com.winlator.XServerDisplayActivity"),
        winlator("winlatorcmod", "Winlator Cmod", "com.winlator.cmod", "com.winlator.cmod.XServerDisplayActivity"),
        winlator("winlatorvanilla", "Winlator Cmod (vanilla)", "com.winlator.vanilla", "com.winlator.cmod.XServerDisplayActivity"),
        winlator("winlatorproot", "Winlator Cmod PRoot", "com.cmodded.winlator", "com.winlator.XServerDisplayActivity"),
        winlator("winnative", "WinNative", "com.winnative.cmod", "com.winlator.cmod.runtime.display.XServerDisplayActivity"),
        Emulator(
            "gamenative", "GameNative", "app.gamenative", "app.gamenative.MainActivity",
            Launch("app.gamenative.LAUNCH_GAME", extras = listOf("game_source" to "{store}"), intExtras = listOf("app_id" to "{content}")),
            accepts = setOf("steam", "epic", "gog", "amazon", "pcgame"),
        ),
        gameHubLite("gamehublite", "GameHub Lite", "emuready.gamehub.lite"),
        gameHubLite("gamehublite2", "GameHub Lite (gamehub.lite)", "gamehub.lite"),
    )

    private val byIdMap = all.associateBy { it.id }

    fun byId(id: String): Emulator? = byIdMap[id]

    /** Emulators that make sense for [platform], in preference order. */
    fun candidates(platform: Platform): List<Emulator> =
        platform.emulators.mapNotNull { byId(it) }.filter { !it.needsCore || platform.retroArchCore != null }

    /**
     * The emulator that will be used for [platform]: the user's explicit choice if there is one,
     * otherwise the first installed candidate. With an [extension], only emulators that can start
     * such a file count.
     */
    fun resolve(platform: Platform, choices: Map<String, String>, installed: Set<String>, extension: String? = null): Emulator? {
        val options = candidates(platform).filter { extension == null || it.accepts(extension) }
        val chosen = choices[platform.id]?.let { id -> options.firstOrNull { it.id == id } }
        return chosen ?: options.firstOrNull { it.id in installed }
    }

    /**
     * The emulator that starts [game]: the one picked for this game if it is installed and suits
     * it, otherwise the platform's (see [resolve]).
     */
    fun forGame(game: Game, platform: Platform, choices: Map<String, String>, installed: Set<String>): Emulator? {
        val own = game.emulatorId?.let { byId(it) }?.takeIf { it.id in installed && it in candidates(platform, game) }
        return own ?: resolve(platform, choices, installed, extensionOf(game))
    }

    /** The [candidates] that can start [game]'s file. */
    fun candidates(platform: Platform, game: Game): List<Emulator> {
        val extension = extensionOf(game)
        return candidates(platform).filter { extension == null || it.accepts(extension) }
    }

    private fun extensionOf(game: Game): String? =
        game.path?.substringAfterLast('/')?.substringAfterLast('.', "")?.lowercase()
}
