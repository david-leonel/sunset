package io.github.davidleonel.sunset.data

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Keeps the database in step with the apps installed on the device: new apps show up on the Apps
 * page, uninstalled apps (and their shortcuts) disappear. Titles and other edits are never
 * overwritten.
 */
class AppSync(private val context: Context, private val dao: GameDao) {

    suspend fun sync() = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val installed: Map<String, String> = pm.queryIntentActivities(launcherIntent, 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .distinctBy { it.activityInfo.packageName }
            .associate { it.activityInfo.packageName to it.loadLabel(pm).toString() }

        val existing = dao.apps()
        val known = existing.mapNotNull { it.packageName }.toSet()

        val toAdd = installed
            .filterKeys { it !in known }
            .map { (packageName, label) ->
                Game(kind = GameKind.APP, title = label, packageName = packageName, inGames = false)
            }
        val goneApps = existing.filter { it.packageName.orEmpty() !in installed.keys }.map { it.id }
        val goneShortcuts = dao.shortcuts()
            .filter { !EmulatorLauncher.isInstalled(pm, it.packageName.orEmpty()) }
            .map { it.id }

        toAdd.chunked(200).forEach { dao.insertAll(it) }
        (goneApps + goneShortcuts).chunked(500).forEach { dao.deleteByIds(it) }
    }
}
