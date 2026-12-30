package io.github.davidleonel.sunset.data

import android.content.Context
import java.io.File

/** Where the icon of a pinned shortcut is stored (saved when the shortcut is created). */
object ShortcutIcons {
    fun file(context: Context, packageName: String, shortcutId: String): File {
        val folder = File(context.filesDir, "shortcut_icons").apply { mkdirs() }
        return File(folder, "${"$packageName/$shortcutId".hashCode()}.png")
    }
}
