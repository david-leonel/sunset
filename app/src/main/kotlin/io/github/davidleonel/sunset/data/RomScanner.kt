package io.github.davidleonel.sunset.data

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ScannedRom(val path: String, val platformId: String, val title: String)

object RomScanner {

    /**
     * Looks one level down from [root] for folders named after a platform ("psp", "gc", ...) and
     * collects the ROMs inside. Returns null when [root] can't be read at all, so the caller never
     * mistakes an unmounted SD card for an empty library.
     */
    suspend fun scan(root: File): List<ScannedRom>? = withContext(Dispatchers.IO) {
        val folders = root.listFiles() ?: return@withContext null
        // Peanuts Native's entries can be in the ROM folder itself or in any folder one level down,
        // whatever its name (often "switch" or "peanutsnative").
        val found = PeanutsNative.entriesIn(root).toMutableList()
        for (folder in folders) {
            if (!folder.isDirectory) continue
            found += PeanutsNative.entriesIn(folder)
            val platform = Platforms.byFolder(folder.name) ?: continue
            folder.walkTopDown()
                .maxDepth(3)
                .filter { it.isFile && !it.name.startsWith(".") && it.extension.lowercase() in platform.extensions }
                .forEach { found += ScannedRom(it.absolutePath, platform.id, cleanTitle(it.name)) }
        }
        found
    }

    private val tags = Regex("""\s*[(\[][^)\]]*[)\]]""")
    private val trailingArticle = Regex("""^(.*), (The|A|An)$""")

    /** "Legend of Zelda, The - Ocarina of Time (USA) (Rev 1).z64" -> "The Legend of Zelda - Ocarina of Time" */
    fun cleanTitle(fileName: String): String {
        var title = fileName.substringBeforeLast('.')
        title = title.replace(tags, "").replace('_', ' ').replace(Regex("""\s+"""), " ").trim()
        trailingArticle.find(title)?.let { title = "${it.groupValues[2]} ${it.groupValues[1]}" }
        return title.ifEmpty { fileName }
    }
}
