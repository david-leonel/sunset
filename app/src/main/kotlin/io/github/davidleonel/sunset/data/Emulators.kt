package io.github.davidleonel.sunset.data

import android.content.Intent

/**
 * How to start an emulator with a game. This is the file to edit when an emulator refuses to
 * launch a game or when you want to add another emulator.
 *
 * Templates (used in [data] and [extras]) are filled in at launch time:
 *   {path}   full file path          /storage/emulated/0/Roms/psp/Game.iso
 *   {uri}    the same as file:// URI file:///storage/emulated/0/Roms/psp/Game.iso
 *   {safuri} content:// URI for the file (needs the ROM folder to be picked in Settings). Used by the Switch emulators.
 *   {name}   file name without extension
 *   {core}   RetroArch core path for the game's platform
 *   {config} RetroArch config path
 *   {titleid} first line of the game file (for PS Vita ".psvita" files, which just hold the title id)
 *
 * NOTE: the activity names and extras below follow what ES-DE and Daijishō use and have not been
 * tested on a device yet. If one doesn't launch, this is the place to fix it.
 */
data class Emulator(
    val id: String,
    val name: String,
    val packageName: String,
    /** Fully-qualified activity class name. */
    val activity: String,
    val action: String = Intent.ACTION_MAIN,
    val data: String? = null,
    val extras: List<Pair<String, String>> = emptyList(),
    val needsCore: Boolean = false,
    /** Extras that are a list of strings (Vita3K wants its command line as one). Templates work here too. */
    val arrayExtras: List<Pair<String, List<String>>> = emptyList(),
    /**
     * For emulators with no known way to start a game from outside: [activity] is empty and
     * Sunset just opens the emulator, where you pick the game yourself.
     */
    val opensOnly: Boolean = activity.isEmpty(),
)

object Emulators {
    private const val RETROARCH_ACTIVITY = "com.retroarch.browser.retroactivity.RetroActivityFuture"

    private fun retroArch(id: String, name: String, packageName: String) = Emulator(
        id = id,
        name = name,
        packageName = packageName,
        activity = RETROARCH_ACTIVITY,
        extras = listOf(
            "ROM" to "{path}",
            "LIBRETRO" to "{core}",
            "CONFIGFILE" to "{config}",
        ),
        needsCore = true,
    )

    val all: List<Emulator> = listOf(
        retroArch("retroarch64", "RetroArch (64-bit)", "com.retroarch.aarch64"),
        retroArch("retroarch", "RetroArch", "com.retroarch"),
        Emulator(
            id = "dolphin",
            name = "Dolphin",
            packageName = "org.dolphinemu.dolphinemu",
            activity = "org.dolphinemu.dolphinemu.ui.main.MainActivity",
            action = Intent.ACTION_VIEW,
            extras = listOf("AutoStartFile" to "{path}"),
        ),
        Emulator(
            id = "eden",
            name = "Eden",
            packageName = "dev.eden.eden_emulator",
            activity = "org.yuzu.yuzu_emu.activities.EmulationActivity",
            action = Intent.ACTION_VIEW,
            data = "{safuri}",
        ),
        Emulator(
            id = "yuzu",
            name = "Yuzu",
            packageName = "org.yuzu.yuzu_emu",
            activity = "org.yuzu.yuzu_emu.activities.EmulationActivity",
            action = Intent.ACTION_VIEW,
            data = "{safuri}",
        ),
        Emulator(
            id = "yuzuea",
            name = "Yuzu Early Access",
            packageName = "org.yuzu.yuzu_emu.ea",
            activity = "org.yuzu.yuzu_emu.activities.EmulationActivity",
            action = Intent.ACTION_VIEW,
            data = "{safuri}",
        ),
        Emulator(
            id = "sudachi",
            name = "Sudachi",
            packageName = "org.sudachi.sudachi_emu",
            activity = "org.sudachi.sudachi_emu.activities.EmulationActivity",
            action = Intent.ACTION_VIEW,
            data = "{safuri}",
        ),
        Emulator(
            id = "ppsspp",
            name = "PPSSPP",
            packageName = "org.ppsspp.ppsspp",
            activity = "org.ppsspp.ppsspp.PpssppActivity",
            action = Intent.ACTION_VIEW,
            data = "{uri}",
        ),
        Emulator(
            id = "ppssppgold",
            name = "PPSSPP Gold",
            packageName = "org.ppsspp.ppssppgold",
            activity = "org.ppsspp.ppsspp.PpssppActivity",
            action = Intent.ACTION_VIEW,
            data = "{uri}",
        ),
        Emulator(
            id = "armsx2",
            name = "ARMSX2",
            packageName = "com.armsx2",
            activity = "",
        ),
        Emulator(
            id = "armsx2play",
            name = "ARMSX2 (Play Store)",
            packageName = "come.nanodata.armsx2",
            activity = "",
        ),
        Emulator(
            id = "vita3k",
            name = "Vita3K",
            packageName = "org.vita3k.emulator",
            activity = "org.vita3k.emulator.Emulator",
            arrayExtras = listOf("AppStartParameters" to listOf("-r", "{titleid}")),
        ),
        Emulator(
            id = "hakux",
            name = "hakuX",
            packageName = "com.rfandango.haku_x",
            activity = "",
        ),
        Emulator(
            id = "xendroidplus",
            name = "Xendroid Plus",
            packageName = "xendroid.compose.fork",
            activity = "xendroid.compose.EmulatorHostActivity",
            action = Intent.ACTION_VIEW,
            extras = listOf("game_uri" to "{path}"),
        ),
        Emulator(
            id = "xendroid",
            name = "Xendroid",
            packageName = "xendroid.compose",
            activity = "xendroid.compose.EmulatorHostActivity",
            action = Intent.ACTION_VIEW,
            extras = listOf("game_uri" to "{path}"),
        ),
        Emulator(
            id = "nethersx2",
            name = "NetherSX2 / AetherSX2",
            packageName = "xyz.aethersx2.android",
            activity = "xyz.aethersx2.android.EmulationActivity",
            extras = listOf("bootPath" to "{path}"),
        ),
        Emulator(
            id = "duckstation",
            name = "DuckStation",
            packageName = "com.github.stenzek.duckstation",
            activity = "com.github.stenzek.duckstation.EmulationActivity",
            extras = listOf("bootPath" to "{path}"),
        ),
        Emulator(
            id = "melonds",
            name = "melonDS",
            packageName = "me.magnum.melonds",
            activity = "me.magnum.melonds.ui.emulator.EmulatorActivity",
            action = "me.magnum.melonds.LAUNCH_ROM",
            extras = listOf("uri" to "{uri}"),
        ),
        Emulator(
            id = "drastic",
            name = "DraStic",
            packageName = "com.dsemu.drastic",
            activity = "com.dsemu.drastic.DraSticActivity",
            action = Intent.ACTION_VIEW,
            data = "{path}",
        ),
        Emulator(
            id = "flycast",
            name = "Flycast",
            packageName = "com.flycast.emulator",
            activity = "com.flycast.emulator.MainActivity",
            action = Intent.ACTION_VIEW,
            data = "{uri}",
        ),
        // Peanuts Native and Banana Native share a launch alias for frontends, "<application id>.Launch".
        // It has no intent filters on purpose and takes the game file's path in the extra "game"; a game
        // that needs something first (a build, a key) opens the app on that game instead.
        // Peanuts Native: peanuts-docs/players/LAUNCHERS.md. Banana Native: android/FRONTENDS.md.
        Emulator(
            id = "peanutsnative",
            name = "Peanuts Native",
            packageName = "dev.nxnative.android.peanuts",
            activity = "dev.nxnative.android.peanuts.Launch",
            extras = listOf("game" to "{path}"),
        ),
        Emulator(
            id = "banananative",
            name = "Banana Native",
            packageName = "dev.bananative.android",
            activity = "dev.bananative.android.Launch",
            extras = listOf("game" to "{path}"),
        ),
        Emulator(
            id = "mupen64plusfz",
            name = "Mupen64Plus FZ",
            packageName = "org.mupen64plusae.v3.fzurita",
            activity = "paulscode.android.mupen64plusae.SplashActivity",
            action = Intent.ACTION_VIEW,
            data = "{uri}",
        ),
    )

    private val byIdMap = all.associateBy { it.id }

    fun byId(id: String): Emulator? = byIdMap[id]

    /** Emulators that make sense for [platform], in preference order. */
    fun candidates(platform: Platform): List<Emulator> =
        platform.emulators.mapNotNull { byId(it) }.filter { !it.needsCore || platform.retroArchCore != null }

    /**
     * The emulator that will be used for [platform]: the user's explicit choice if there is one,
     * otherwise the first installed candidate.
     */
    fun resolve(platform: Platform, choices: Map<String, String>, installed: Set<String>): Emulator? {
        val options = candidates(platform)
        val chosen = choices[platform.id]?.let { id -> options.firstOrNull { it.id == id } }
        return chosen ?: options.firstOrNull { it.id in installed }
    }
}
