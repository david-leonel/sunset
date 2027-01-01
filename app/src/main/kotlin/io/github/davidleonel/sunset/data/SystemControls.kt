package io.github.davidleonel.sunset.data

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

/**
 * What the status panel can change, and where it sends the user for what an app may not change.
 *
 * - Media volume: any app may set it.
 * - Screen brightness: needs "Modify system settings", which the user grants once in Android's
 *   settings ([writeSettingsAccess]). Adaptive brightness is turned off when it is set, or it would
 *   undo the change at once.
 * - Do not disturb: needs "Do Not Disturb access" ([dndAccess]).
 * - Wi-Fi, Bluetooth, mobile data, airplane mode: apps can't switch them since Android 10, so the
 *   panel opens Android's own panel or page for each.
 */
object SystemControls {
    private fun audio(context: Context) = context.getSystemService(AudioManager::class.java)

    fun volume(context: Context): Int = audio(context)?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0

    fun maxVolume(context: Context): Int = audio(context)?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 0

    fun setVolume(context: Context, value: Int) {
        val manager = audio(context) ?: return
        val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        runCatching { manager.setStreamVolume(AudioManager.STREAM_MUSIC, value.coerceIn(0, max), 0) }
    }

    fun canSetBrightness(context: Context): Boolean = Settings.System.canWrite(context)

    /** 0-255, as Android keeps it. */
    fun brightness(context: Context): Int =
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)

    fun setBrightness(context: Context, value: Int) {
        if (!canSetBrightness(context)) return
        val resolver = context.contentResolver
        runCatching {
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, value.coerceIn(1, 255))
        }
    }

    fun canSetDoNotDisturb(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true

    fun setDoNotDisturb(context: Context, on: Boolean) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (!manager.isNotificationPolicyAccessGranted) return
        runCatching {
            manager.setInterruptionFilter(
                if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL,
            )
        }
    }

    /** The user let Sunset read notifications (see [SunsetNotifications]). */
    fun canReadNotifications(context: Context): Boolean =
        context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

    // ---- Android's pages and panels ----

    fun wifi(): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Intent(Settings.Panel.ACTION_WIFI)
        else Intent(Settings.ACTION_WIFI_SETTINGS)

    fun internet(): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        else Intent(Settings.ACTION_WIRELESS_SETTINGS)

    fun bluetooth(): Intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)

    fun airplaneMode(): Intent = Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)

    fun battery(): Intent = Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)

    fun androidSettings(): Intent = Intent(Settings.ACTION_SETTINGS)

    fun writeSettingsAccess(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))

    fun dndAccess(): Intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)

    fun notificationAccess(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                ComponentName(context, SunsetNotifications::class.java).flattenToString(),
            )
        } else {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }

    /** Opens [intent] from the launcher; false if the device has no such page. */
    fun open(context: Context, intent: Intent): Boolean = runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}
