package io.github.davidleonel.sunset.data

import android.content.Context

/**
 * The full names of arcade games by their MAME short names ("sf2" -> "Street Fighter II: The World
 * Warrior (World 910522)"), from assets/arcade-names.tsv (2 MB, compressed in the APK).
 * tools/make-arcade-names.js makes that file from ES-DE's mamenames.xml (MIT license, see
 * assets/licenses/ES-DE-MIT.txt).
 */
class ArcadeNames(private val context: Context) {

    /**
     * The full names of the [shortNames] (lowercase) it knows. The list has about 42,000 names, so
     * it is read through each time instead of being kept in memory.
     */
    fun lookup(shortNames: Set<String>): Map<String, String> {
        val found = HashMap<String, String>()
        runCatching {
            context.assets.open(ASSET).bufferedReader().useLines { lines ->
                for (line in lines) {
                    val tab = line.indexOf('\t')
                    if (tab <= 0) continue
                    val shortName = line.substring(0, tab)
                    if (shortName in shortNames) {
                        found[shortName] = line.substring(tab + 1)
                        if (found.size == shortNames.size) break
                    }
                }
            }
        }.onFailure { DebugLog.add("Arcade names: ${it.message}") }
        return found
    }

    private companion object {
        const val ASSET = "arcade-names.tsv"
    }
}
