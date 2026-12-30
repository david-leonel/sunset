package io.github.davidleonel.sunset

import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.lifecycleScope
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameKind
import io.github.davidleonel.sunset.data.ShortcutIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Android sends "add this shortcut to the home screen" requests here when Sunset is the default
 * home app (for example when Peanuts Native creates a shortcut to a game). The shortcut is accepted
 * without any dialog and appears on the Apps page.
 */
class PinShortcutActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val launcherApps = getSystemService(LauncherApps::class.java)
        val request = launcherApps?.getPinItemRequest(intent)
        val info = request?.shortcutInfo
        if (launcherApps == null || request == null || info == null ||
            !request.isValid || request.requestType != LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT
        ) {
            finish()
            return
        }

        val dao = (application as SunsetApplication).database.gameDao()
        val appContext = applicationContext
        lifecycleScope.launch {
            val label = (info.shortLabel ?: info.longLabel ?: info.id).toString()
            if (request.accept()) {
                withContext(Dispatchers.IO) {
                    saveIcon(launcherApps, info)
                    if (dao.shortcutCount(info.`package`, info.id) == 0) {
                        dao.insert(
                            Game(
                                kind = GameKind.SHORTCUT,
                                title = label,
                                packageName = info.`package`,
                                shortcutId = info.id,
                                inGames = false,
                            ),
                        )
                    }
                }
                Toast.makeText(appContext, "Added \"$label\" to Apps", Toast.LENGTH_SHORT).show()
            }
            finish()
        }
    }

    private fun saveIcon(launcherApps: LauncherApps, info: ShortcutInfo) {
        try {
            val drawable = launcherApps.getShortcutIconDrawable(info, 0) ?: return
            val bitmap = drawable.toBitmap(192, 192)
            ShortcutIcons.file(this, info.`package`, info.id).outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        } catch (e: Exception) {
            // Without an icon the app's own icon is shown instead.
        }
    }
}
