package io.github.davidleonel.sunset.data

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings

/** Helpers for being the device's home app, which Android requires before it hands out app shortcuts. */
object HomeApp {
    /** Android 10 and up keep the home app as a role; older versions have a preferred Home activity. */
    private fun roles(context: Context): RoleManager? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.getSystemService(RoleManager::class.java)?.takeIf { it.isRoleAvailable(RoleManager.ROLE_HOME) }
        } else {
            null
        }

    fun isDefault(context: Context): Boolean {
        roles(context)?.let { return it.isRoleHeld(RoleManager.ROLE_HOME) }
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return info?.activityInfo?.packageName == context.packageName
    }

    /**
     * What to open to change the home app. While Sunset isn't the home app (Android 10 and up),
     * Android's own "Set Sunset as your default home app?" dialog, which answers back; otherwise
     * the system's home app settings, where it can also be given to another app.
     */
    fun changeIntent(context: Context): Intent {
        val roles = roles(context)
        if (roles != null && !roles.isRoleHeld(RoleManager.ROLE_HOME)) return roles.createRequestRoleIntent(RoleManager.ROLE_HOME)
        return settingsIntent()
    }

    fun settingsIntent(): Intent = Intent(Settings.ACTION_HOME_SETTINGS)
}
