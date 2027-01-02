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
 * How to start an emulator with a game. The emulators are defined in
 * `assets/systems/emulators.json`, which a file of the player's can change (see [Definitions]).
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

/** The emulators Sunset knows, as [Definitions] read them. */
object Emulators {
    private class Known(val all: List<Emulator>) {
        val byId = all.associateBy { it.id }
    }

    @Volatile
    private var known = Known(emptyList())

    val all: List<Emulator> get() = known.all

    fun install(list: List<Emulator>) {
        known = Known(list)
    }

    fun byId(id: String): Emulator? = known.byId[id]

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
