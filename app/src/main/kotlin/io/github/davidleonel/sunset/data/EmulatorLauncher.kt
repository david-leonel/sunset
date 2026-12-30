package io.github.davidleonel.sunset.data

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import java.io.File

object EmulatorLauncher {

    fun isInstalled(pm: PackageManager, packageName: String): Boolean =
        try {
            pm.getPackageInfo(packageName, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }

    fun buildIntent(game: Game, platform: Platform, emulator: Emulator, treeUri: Uri? = null): Intent {
        val path = requireNotNull(game.path) { "Game has no file path" }
        val file = File(path)
        val baseValues = mapOf(
            "path" to path,
            "uri" to Uri.fromFile(file).toString(),
            "safuri" to (safUri(path, treeUri) ?: Uri.fromFile(file)).toString(),
            "name" to file.nameWithoutExtension,
            "core" to "/data/data/${emulator.packageName}/cores/${platform.retroArchCore.orEmpty()}",
            "config" to "/storage/emulated/0/Android/data/${emulator.packageName}/files/retroarch.cfg",
        )

        // PS Vita "games" are small .psvita files that hold the title id, which Vita3K starts by.
        val titleId = if (emulator.arrayExtras.any { (_, list) -> list.any { "{titleid}" in it } }) {
            runCatching { file.useLines { lines -> lines.map { it.trim() }.firstOrNull { it.isNotEmpty() } } }
                .getOrNull() ?: file.nameWithoutExtension
        } else {
            ""
        }
        val values = baseValues + ("titleid" to titleId)

        fun fill(template: String): String =
            values.entries.fold(template) { text, (key, value) -> text.replace("{$key}", value) }

        if (emulator.opensOnly) {
            // No known way to hand over a game: open the emulator's own screen.
            DebugLog.add("Opening ${emulator.name} (no game launch known for it)")
            return Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                setPackage(emulator.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        val intent = Intent(emulator.action).apply {
            component = ComponentName(emulator.packageName, emulator.activity)
            emulator.arrayExtras.forEach { (key, list) -> putExtra(key, list.map { fill(it) }.toTypedArray()) }
            emulator.data?.let { data = Uri.parse(fill(it)) }
            emulator.extras.forEach { (key, value) -> putExtra(key, fill(value)) }
            // CLEAR_TASK starts the emulator from scratch, so a leftover instance from an earlier
            // launch can't swallow the new game.
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            if (emulator.data?.contains("{safuri}") == true) addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        // Visible in Android Studio's Logcat (search for "Sunset") when debugging launches.
        DebugLog.add("Launching: " + intent.toUri(Intent.URI_INTENT_SCHEME))
        return intent
    }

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
