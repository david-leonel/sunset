package io.github.davidleonel.sunset.data

import android.content.Context
import android.os.Environment
import java.io.File
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject

/**
 * Where [Emulators] and [Platforms] come from: `assets/systems/emulators.json` and
 * `assets/systems/platforms.json`, changed by files of the same names in the `Sunset` folder on
 * internal storage, if there are any. So a launch can be fixed without a new build.
 *
 * A file there only needs the entries to change: an entry with a known id changes only the fields
 * it gives (a `launch` replaces the whole launch), and one with a new id is added. A file that can't
 * be read is left out, and [DefinitionsState.problems] says why. So is a wrong entry: a new one is
 * left out, and a built-in one that a change made wrong stays as built in.
 */
object Definitions {
    private const val ASSETS = "systems"
    const val EMULATORS_FILE = "emulators.json"
    const val PLATFORMS_FILE = "platforms.json"

    private val json = Json { ignoreUnknownKeys = false }

    /** The folder for the player's files: `/storage/emulated/0/Sunset`. */
    val userFolder: File get() = File(Environment.getExternalStorageDirectory(), "Sunset")

    @Volatile
    var state: DefinitionsState = DefinitionsState()
        private set

    /** When the player's files were last read (their times), to read them again only when they change. */
    private var readStamp: List<Long> = emptyList()

    private fun stampOf(folder: File) = listOf(EMULATORS_FILE, PLATFORMS_FILE).map { File(folder, it).lastModified() }

    /** Reads the built-in definitions and the player's, and puts them in use. */
    fun load(context: Context): DefinitionsState {
        val folder = userFolder
        val stamp = stampOf(folder)
        fun asset(name: String) = context.assets.open("$ASSETS/$name").bufferedReader().use { it.readText() }
        fun user(name: String): UserFile? {
            val file = File(folder, name)
            if (!file.isFile) return null
            return UserFile(file.path, runCatching { file.readText() }.getOrElse { return UserFile(file.path, null, "can't be read: ${it.message}") })
        }
        val parsed = parse(asset(EMULATORS_FILE), asset(PLATFORMS_FILE), user(EMULATORS_FILE), user(PLATFORMS_FILE))
        install(parsed)
        readStamp = stamp
        parsed.state.problems.forEach { DebugLog.add("Definitions: $it") }
        return parsed.state
    }

    /** Reads the definitions again if the player's files changed since. True if they did. */
    fun reloadIfChanged(context: Context): Boolean {
        if (stampOf(userFolder) == readStamp) return false
        load(context)
        return true
    }

    fun install(parsed: Parsed) {
        Emulators.install(parsed.emulators)
        Platforms.install(parsed.platforms)
        state = parsed.state
    }

    /** A file of the player's: its path and text (null when it couldn't be read, with [problem]). */
    data class UserFile(val path: String, val text: String?, val problem: String? = null)

    class Parsed(val emulators: List<Emulator>, val platforms: List<Platform>, val state: DefinitionsState)

    /**
     * Builds the definitions from the built-in files' text and the player's ([userEmulators],
     * [userPlatforms], when they have them).
     */
    fun parse(bundledEmulators: String, bundledPlatforms: String, userEmulators: UserFile?, userPlatforms: UserFile?): Parsed {
        val problems = mutableListOf<String>()
        val used = mutableListOf<String>()

        /** Each entry as the player's file leaves it, with the built-in one it changed (null if it is new or unchanged). */
        fun entries(bundled: String, user: UserFile?, key: String): List<Pair<JsonObject, JsonObject?>> {
            val base = (json.parseToJsonElement(bundled).jsonObject[key] as JsonArray).map { it.jsonObject }
            if (user == null) return base.map { it to null }
            val name = File(user.path).name
            if (user.text == null) {
                problems += "$name ${user.problem}"
                return base.map { it to null }
            }
            val changes = runCatching {
                val root = json.parseToJsonElement(user.text) as? JsonObject ?: error("it should be an object with a \"$key\" list")
                val list = root[key] as? JsonArray ?: error("it has no \"$key\" list")
                list.map { it as? JsonObject ?: error("every entry in \"$key\" should be an object") }
            }.getOrElse {
                problems += "$name isn't used: ${it.message}"
                return base.map { it to null }
            }
            used += user.path
            val builtIn = base.associateBy(::idOf)
            val merged = LinkedHashMap<String, JsonObject>()
            base.forEach { merged[idOf(it)] = it }
            for (change in changes) {
                val id = idOf(change)
                if (id.isEmpty()) {
                    problems += "$name: an entry without an \"id\" is left out"
                    continue
                }
                merged[id] = merged[id]?.let { JsonObject(it + change) } ?: change
            }
            return merged.map { (id, entry) -> entry to builtIn[id]?.takeIf { it !== entry } }
        }

        /**
         * Reads one entry. If the player's changes make a built-in entry wrong, the built-in one is
         * used as it was, so a mistake in a fix can't take away an emulator or a system that worked.
         */
        fun <T : Any> decode(kind: String, entry: Pair<JsonObject, JsonObject?>, read: (JsonObject) -> T): T? {
            val (changed, builtIn) = entry
            val error = try {
                return read(changed)
            } catch (e: Exception) {
                e
            }
            val why = error.message?.lineSequence()?.firstOrNull()
            if (builtIn == null) {
                problems += "$kind \"${idOf(changed)}\" is left out: $why"
                return null
            }
            problems += "$kind \"${idOf(changed)}\" stays as built in, the changes to it aren't used: $why"
            return runCatching { read(builtIn) }.getOrNull()
        }

        val emulators = entries(bundledEmulators, userEmulators, "emulators").mapNotNull { entry ->
            decode("Emulator", entry) { json.decodeFromJsonElement<EmulatorJson>(it).toEmulator() }
        }
        val known = emulators.map { it.id }.toSet()
        val platforms = entries(bundledPlatforms, userPlatforms, "platforms").mapNotNull { entry ->
            decode("System", entry) { json.decodeFromJsonElement<PlatformJson>(it) }
        }.map { platform ->
            val unknown = platform.emulators.filter { it !in known }
            if (unknown.isNotEmpty()) problems += "System \"${platform.id}\": no emulator called ${unknown.joinToString { "\"$it\"" }}"
            platform.toPlatform(platform.emulators.filter { it in known })
        }
        return Parsed(emulators, platforms, DefinitionsState(used, problems))
    }

    private fun idOf(entry: JsonObject): String = (entry["id"] as? JsonPrimitive)?.contentOrNull.orEmpty()

    // ---------------------------------------------------------------- the files' shape

    @Serializable
    data class LaunchJson(
        /** null starts the activity without an action; left out, it is MAIN. */
        val action: String? = "android.intent.action.MAIN",
        val categories: List<String> = emptyList(),
        val data: String? = null,
        val extras: Map<String, String> = emptyMap(),
        val boolExtras: Map<String, Boolean> = emptyMap(),
        val intExtras: Map<String, String> = emptyMap(),
        val arrayExtras: Map<String, List<String>> = emptyMap(),
    ) {
        fun toLaunch() = Launch(
            action = action,
            categories = categories,
            data = data,
            extras = extras.toList(),
            boolExtras = boolExtras.toList(),
            intExtras = intExtras.toList(),
            arrayExtras = arrayExtras.toList(),
        )

        companion object {
            fun of(launch: Launch) = LaunchJson(
                action = launch.action,
                categories = launch.categories,
                data = launch.data,
                extras = LinkedHashMap(launch.extras.toMap()),
                boolExtras = LinkedHashMap(launch.boolExtras.toMap()),
                intExtras = LinkedHashMap(launch.intExtras.toMap()),
                arrayExtras = LinkedHashMap(launch.arrayExtras.toMap()),
            )
        }
    }

    @Serializable
    data class FileLaunchJson(
        val extensions: List<String> = emptyList(),
        val folders: Boolean = false,
        val launch: LaunchJson,
    )

    @Serializable
    data class EmulatorJson(
        val id: String,
        val name: String,
        @SerialName("package") val packageName: String,
        /** Empty for an emulator that can only be opened, not handed a game. */
        val activity: String,
        val launch: LaunchJson = LaunchJson(),
        val launchesFor: List<FileLaunchJson> = emptyList(),
        val accepts: List<String>? = null,
        val oldActivities: List<String> = emptyList(),
        val needsCore: Boolean = false,
    ) {
        fun toEmulator(): Emulator {
            require(id.isNotBlank()) { "its id is empty" }
            require(packageName.isNotBlank()) { "its package is empty" }
            return Emulator(
                id = id,
                name = name,
                packageName = packageName,
                activity = activity,
                launch = launch.toLaunch(),
                launchesFor = launchesFor.map { GameFiles(it.extensions.map(String::lowercase).toSet(), it.folders) to it.launch.toLaunch() },
                accepts = accepts?.map(String::lowercase)?.toSet(),
                oldActivities = oldActivities,
                needsCore = needsCore,
            )
        }

        companion object {
            fun of(emulator: Emulator) = EmulatorJson(
                id = emulator.id,
                name = emulator.name,
                packageName = emulator.packageName,
                activity = emulator.activity,
                launch = LaunchJson.of(emulator.launch),
                launchesFor = emulator.launchesFor.map { (files, launch) -> FileLaunchJson(files.extensions.toList(), files.folders, LaunchJson.of(launch)) },
                accepts = emulator.accepts?.toList(),
                oldActivities = emulator.oldActivities,
                needsCore = emulator.needsCore,
            )
        }
    }

    @Serializable
    data class PlatformJson(
        val id: String,
        val name: String,
        val folders: List<String>,
        val extensions: List<String>,
        val emulators: List<String> = emptyList(),
        val retroArchCore: String? = null,
        val screenScraperId: Int? = null,
        val recomp: Boolean = false,
        val folderGames: List<String> = emptyList(),
    ) {
        fun toPlatform(knownEmulators: List<String>): Platform {
            require(id.isNotBlank()) { "its id is empty" }
            return Platform(
                id = id,
                name = name,
                folders = folders.map(String::lowercase),
                extensions = extensions.map(String::lowercase).toSet(),
                emulators = knownEmulators,
                retroArchCore = retroArchCore,
                recomp = recomp,
                folderGames = folderGames.map(String::lowercase).toSet(),
                screenScraperId = screenScraperId,
            )
        }

        companion object {
            fun of(platform: Platform) = PlatformJson(
                id = platform.id,
                name = platform.name,
                folders = platform.folders,
                extensions = platform.extensions.toList(),
                emulators = platform.emulators,
                retroArchCore = platform.retroArchCore,
                screenScraperId = platform.screenScraperId,
                recomp = platform.recomp,
                folderGames = platform.folderGames.toList(),
            )
        }
    }

    @Serializable
    data class EmulatorsFile(val emulators: List<EmulatorJson>)

    @Serializable
    data class PlatformsFile(val platforms: List<PlatformJson>)
}

/** Which files of the player's are in use ([userFiles], their paths), and what was wrong in them. */
data class DefinitionsState(val userFiles: List<String> = emptyList(), val problems: List<String> = emptyList())
