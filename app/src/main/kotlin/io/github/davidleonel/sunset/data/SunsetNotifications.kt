package io.github.davidleonel.sunset.data

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One notification as the status panel lists it. */
data class PanelNotification(
    val key: String,
    /** The app's name, as the notification shade shows it. */
    val app: String,
    val title: String,
    val text: String,
    val postedAt: Long,
    val clearable: Boolean,
    internal val intent: PendingIntent?,
    internal val autoCancel: Boolean,
)

/**
 * Reads the notifications for the status panel, once the user has turned on notification access for
 * Sunset in Android's settings (Android asks there, with its own warning; an app can't grant it to
 * itself). Nothing is stored or sent anywhere: the list only lives in [notifications] while Android
 * keeps this service connected.
 *
 * Ongoing notifications (music players, downloads, system services) and group summaries are left
 * out, so the list holds what the user would want to read or clear.
 */
class SunsetNotifications : NotificationListenerService() {
    override fun onListenerConnected() {
        instance = this
        refresh()
    }

    override fun onListenerDisconnected() {
        instance = null
        _notifications.value = emptyList()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()

    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

    private fun refresh() {
        val active = runCatching { activeNotifications }.getOrNull().orEmpty()
        _notifications.value = active
            .filter { !it.isOngoing && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
            .mapNotNull { it.toPanel(this) }
            .sortedByDescending { it.postedAt }
    }

    companion object {
        private val _notifications = MutableStateFlow<List<PanelNotification>>(emptyList())
        val notifications: StateFlow<List<PanelNotification>> = _notifications.asStateFlow()

        @Volatile private var instance: SunsetNotifications? = null

        /** Clears a notification, as swiping it away in the shade would. */
        fun dismiss(notification: PanelNotification) {
            if (!notification.clearable) return
            try {
                instance?.cancelNotification(notification.key)
            } catch (e: Exception) {
                // The service was just disconnected; the notification stays, as it would in the shade.
            }
        }

        /** Opens what the notification points at (usually its app). False if it has nowhere to go. */
        fun open(context: Context, notification: PanelNotification): Boolean {
            val intent = notification.intent ?: return false
            val sent = runCatching {
                // Sunset is in front when this runs, so it may start the app the notification opens.
                val options = when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA -> ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE)
                        .toBundle()
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(
                            @Suppress("DEPRECATION") ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                        )
                        .toBundle()
                    else -> null
                }
                intent.send(context, 0, null, null, null, null, options)
            }.isSuccess
            if (sent && notification.autoCancel) dismiss(notification)
            return sent
        }
    }
}

private fun StatusBarNotification.toPanel(context: Context): PanelNotification? {
    val extras = notification.extras
    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
    val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))
        ?.toString()?.trim().orEmpty()
    if (title.isEmpty() && text.isEmpty()) return null
    // The app's name. Notifications carry their app's info ("android.appInfo", which the shade reads
    // too), so this works even for apps Sunset can't otherwise see; the package name is the fallback.
    val pm = context.packageManager
    val app = runCatching {
        @Suppress("DEPRECATION")
        val info = extras.getParcelable<ApplicationInfo>("android.appInfo") ?: pm.getApplicationInfo(packageName, 0)
        pm.getApplicationLabel(info).toString()
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: packageName
    return PanelNotification(
        key = key,
        app = app,
        title = title.ifEmpty { app },
        text = text,
        postedAt = postTime,
        clearable = isClearable,
        intent = notification.contentIntent,
        autoCancel = notification.flags and Notification.FLAG_AUTO_CANCEL != 0,
    )
}
