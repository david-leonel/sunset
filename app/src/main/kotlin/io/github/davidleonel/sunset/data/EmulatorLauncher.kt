package io.github.davidleonel.sunset.data

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import java.io.File

/** Why a game can't be handed to its emulator, in words for the player. */
class LaunchProblem(message: String) : Exception(message)

object EmulatorLauncher {

    /** The FileProvider that serves game files as content:// URIs ({provider}, see the manifest). */
    private fun providerAuthority(context: Context) = "${context.packageName}.games"

    /** Stores of the Windows game files that name a game by its id in a store (see {store}). */
    private val STORES = mapOf(
        "steam" to "STEAM",
        "epic" to "EPIC",
        "gog" to "GOG",
        "amazon" to "AMAZON",
        "pcgame" to "CUSTOM_GAME",
    )

    /** Files that hold a game's id are a line or two long. Anything much bigger isn't one. */
    private const val MAX_ID_FILE_BYTES = 4096L

    fun isInstalled(pm: PackageManager, packageName: String): Boolean =
        try {
            pm.getPackageInfo(packageName, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }

    /**
     * The intent that starts [game] in [emulator]. [treeUri] is the ROM folder the player picked,
     * needed for {safuri}. Throws [LaunchProblem] when something the launch needs is missing.
     */
    fun buildIntent(context: Context, game: Game, platform: Platform, emulator: Emulator, treeUri: Uri? = null): Intent {
        val path = requireNotNull(game.path) { "Game has no file path" }
        val file = File(path)

        if (emulator.opensOnly) {
            // No known way to hand over a game: open the emulator's own screen.
            DebugLog.add("Opening ${emulator.name} (no game launch known for it)")
            return Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                setPackage(emulator.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        val launch = emulator.launchFor(file.extension, file.isDirectory)
        val templates = launch.templates
        fun uses(key: String) = templates.any { "{$key}" in it }
        // Only what the launch uses is worked out, so a missing folder permission or an unreadable
        // file only matters to the emulators that need them.
        val values = buildMap {
            put("path", path)
            put("name", file.nameWithoutExtension)
            put("package", emulator.packageName)
            put("core", "/data/data/${emulator.packageName}/cores/${platform.retroArchCore.orEmpty()}")
            put("config", "/storage/emulated/0/Android/data/${emulator.packageName}/files/retroarch.cfg")
            if (uses("safuri")) {
                val uri = safUri(path, treeUri)
                    ?: throw LaunchProblem("Add the ROM folder containing this game again in Settings so ${emulator.name} can open it")
                put("safuri", uri.toString())
            }
            if (uses("provider")) {
                val uri = runCatching { FileProvider.getUriForFile(context, providerAuthority(context), file) }.getOrNull()
                    ?: throw LaunchProblem("${emulator.name} can't be handed ${file.name}")
                put("provider", uri.toString())
            }
            if (uses("content")) put("content", firstLine(file) ?: throw LaunchProblem("${file.name} should hold the game's id, but it is empty"))
            if (uses("store")) put("store", STORES[file.extension.lowercase()] ?: file.extension.uppercase())
        }

        fun fill(template: String): String =
            values.entries.fold(template) { text, (key, value) -> text.replace("{$key}", value) }

        val intent = Intent().apply {
            component = ComponentName(emulator.packageName, activityOf(context.packageManager, emulator))
            launch.action?.let { action = it }
            launch.categories.forEach { addCategory(it) }
            launch.data?.let { data = Uri.parse(fill(it)) }
            launch.extras.forEach { (key, value) -> putExtra(key, fill(value)) }
            launch.boolExtras.forEach { (key, value) -> putExtra(key, value) }
            launch.intExtras.forEach { (key, value) ->
                val number = fill(value).toIntOrNull() ?: throw LaunchProblem("${file.name} should hold the game's number for ${emulator.name}")
                putExtra(key, number)
            }
            launch.arrayExtras.forEach { (key, list) -> putExtra(key, list.map { fill(it) }.toTypedArray()) }
            // CLEAR_TASK starts the emulator from scratch, so a leftover instance from an earlier
            // launch can't swallow the new game.
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        shareContentUris(intent, launch, ::fill)
        // Visible in Android Studio's Logcat (search for "Sunset") when debugging launches.
        DebugLog.add("Launching: " + intent.toUri(Intent.URI_INTENT_SCHEME))
        return intent
    }

    /**
     * Lets the emulator read the content:// URIs in the intent. The grant flag covers the data and
     * the clip data only, so URIs that travel in extras (DuckStation's bootPath) go in the clip too.
     */
    private fun shareContentUris(intent: Intent, launch: Launch, fill: (String) -> String) {
        val uris = (listOfNotNull(launch.data) + launch.extras.map { it.second })
            .map { fill(it) }
            .filter { it.startsWith("content://") }
            .map { Uri.parse(it) }
        if (uris.isEmpty()) return
        intent.clipData = ClipData.newRawUri(null, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    /** [Emulator.activity], or an older name for it when that is what the installed version has. */
    private fun activityOf(pm: PackageManager, emulator: Emulator): String {
        if (emulator.oldActivities.isEmpty()) return emulator.activity
        return (listOf(emulator.activity) + emulator.oldActivities).firstOrNull { name ->
            runCatching { pm.getActivityInfo(ComponentName(emulator.packageName, name), 0) }.isSuccess
        } ?: emulator.activity
    }

    /** The first line with something on it, for files that hold a game's id (.psvita, .steam, .ps3). */
    private fun firstLine(file: File): String? = runCatching {
        if (!file.isFile || file.length() > MAX_ID_FILE_BYTES) return null
        file.useLines { lines -> lines.map { it.trim().removePrefix("\uFEFF") }.firstOrNull { it.isNotEmpty() } }
    }.getOrNull()

    /** "/storage/emulated/0/Roms/x.nsp" -> "primary:Roms/x.nsp", "/storage/ABCD-1234/Roms/x.nsp" -> "ABCD-1234:Roms/x.nsp" */
    private fun documentId(path: String): String? {
        val internal = Environment.getExternalStorageDirectory().path
        if (path.startsWith("$internal/")) return "primary:" + path.removePrefix("$internal/")
        val match = Regex("^/storage/([^/]+)/(.+)$").find(path) ?: return null
        return "${match.groupValues[1]}:${match.groupValues[2]}"
    }

    /** A content:// URI for the file, built from the folder the user picked, which this app has access to. */
    private fun safUri(path: String, treeUri: Uri?): Uri? {
        if (treeUri == null) return null
        val id = documentId(path) ?: return null
        return DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
    }
}
