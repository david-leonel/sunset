package io.github.davidleonel.sunset.data

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Keeps the database in step with the apps installed on the device: new apps show up on the Apps
 * page, uninstalled apps (and their shortcuts) disappear. Titles and other edits are never
 * overwritten.
 *
 * Game ports installed by Recompa are the exception: they go to the games view (under Recomps in the
 * Groups menu style), named as in Recompa's catalog.
 */
class AppSync(private val context: Context, private val dao: GameDao, private val recompa: Recompa) {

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
                val port = recompa.portFor(packageName)
                if (port != null) {
                    Game(kind = GameKind.APP, title = port.name, packageName = packageName, platformId = Recompa.PLATFORM_ID)
                } else {
                    Game(kind = GameKind.APP, title = label, packageName = packageName, inGames = false)
                }
            }
        // Apps that turn out to be Recompa ports after Sunset first saw them (the catalog arrived later,
        // or they were installed before this version of Sunset) move to the games view once. Their
        // platformId stays set, so moving one back to the Apps page sticks.
        val promoted = existing.mapNotNull { app ->
            val packageName = app.packageName ?: return@mapNotNull null
            if (app.platformId != null || packageName !in installed) return@mapNotNull null
            val port = recompa.portFor(packageName) ?: return@mapNotNull null
            // A title the user changed is kept.
            val title = if (app.title == installed[packageName]) port.name else app.title
            app.copy(platformId = Recompa.PLATFORM_ID, inGames = true, title = title)
        }
        val goneApps = existing.filter { it.packageName.orEmpty() !in installed.keys }.map { it.id }
        val goneShortcuts = dao.shortcuts()
            .filter { !EmulatorLauncher.isInstalled(pm, it.packageName.orEmpty()) }
            .map { it.id }

        toAdd.chunked(200).forEach { dao.insertAll(it) }
        promoted.forEach { dao.update(it) }
        (goneApps + goneShortcuts).chunked(500).forEach { dao.deleteByIds(it) }
        if (toAdd.any { it.platformId != null } || promoted.isNotEmpty()) {
            DebugLog.add("Recompa ports: ${toAdd.count { it.platformId != null }} added, ${promoted.size} moved to the games view")
        }
    }
}
