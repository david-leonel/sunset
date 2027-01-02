package io.github.davidleonel.sunset.data

import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

/** What Android's status bar shows (apart from notifications), read on demand for the bottom info bar. */
data class SystemStatus(
    /** 0-100, or null on a device without a battery. */
    val batteryPercent: Int? = null,
    /** Plugged in and filling up. */
    val charging: Boolean = false,
    /** Plugged in and full. */
    val full: Boolean = false,
    val batterySaver: Boolean = false,
    val wifi: WifiState = WifiState.OFF,
    /** Wi-Fi signal, 0-4, while connected. */
    val wifiLevel: Int = 0,
    /** The network in use reaches the internet (Android checked it). */
    val internet: Boolean = false,
    /** Null on a device without a mobile radio (the Odin 3 has none). */
    val mobile: MobileState? = null,
    /** Null on a device without Bluetooth. */
    val bluetoothOn: Boolean? = null,
    val airplaneMode: Boolean = false,
    val doNotDisturb: Boolean = false,
    val vpn: Boolean = false,
    /** Media volume, 0 to [maxVolume]. */
    val volume: Int = 0,
    val maxVolume: Int = 0,
    /** Screen brightness, 0-255. */
    val brightness: Int = 128,
    /** What the user has let Sunset do (see [SystemControls]). */
    val canSetBrightness: Boolean = false,
    val canSetDoNotDisturb: Boolean = false,
    val canReadNotifications: Boolean = false,
)

enum class WifiState { OFF, DISCONNECTED, CONNECTED }

data class MobileState(
    val simReady: Boolean,
    /** The network's name, such as "T-Mobile", or null while there is none. */
    val operator: String?,
    /** Signal, 0-4, or null if unknown. */
    val level: Int?,
    /** Mobile data is what the device is using right now. */
    val inUse: Boolean,
)

/**
 * Reads [SystemStatus]. Everything here is allowed without asking the user: battery, connectivity,
 * Wi-Fi and Bluetooth state are install-time permissions, and the rest needs none. The Wi-Fi network's
 * name is left out, since reading it needs the location permission.
 *
 * The battery comes from the sticky battery broadcast. Registering for it (even without a receiver)
 * is a call into the system, which throws if the system is restarting; that read then keeps the
 * last status (see rememberSystemStatus).
 */
object SystemStatusReader {
    fun read(context: Context): SystemStatus {
        val battery = ContextCompat.registerReceiver(
            context,
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        val present = battery?.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true) ?: false
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val plugged = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val percent = if (present && level >= 0 && scale > 0) (level * 100 / scale).coerceIn(0, 100) else null
        val full = plugged && (status == BatteryManager.BATTERY_STATUS_FULL || percent == 100)

        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val caps = runCatching { connectivity?.getNetworkCapabilities(connectivity.activeNetwork) }.getOrNull()
        val onWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val wifiManager = context.applicationContext.getSystemService(WifiManager::class.java)
        val wifiOn = runCatching { wifiManager?.isWifiEnabled }.getOrNull() == true

        return SystemStatus(
            batteryPercent = percent,
            charging = plugged && !full,
            full = full,
            batterySaver = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true,
            wifi = when {
                onWifi -> WifiState.CONNECTED
                wifiOn -> WifiState.DISCONNECTED
                else -> WifiState.OFF
            },
            wifiLevel = if (onWifi) wifiLevel(wifiManager, caps) else 0,
            internet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
            mobile = mobile(context, caps),
            bluetoothOn = runCatching {
                context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled
            }.getOrNull(),
            airplaneMode = Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1,
            doNotDisturb = context.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter.let {
                it != null && it != NotificationManager.INTERRUPTION_FILTER_ALL && it != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
            },
            vpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true,
            volume = SystemControls.volume(context),
            maxVolume = SystemControls.maxVolume(context),
            brightness = SystemControls.brightness(context),
            canSetBrightness = SystemControls.canSetBrightness(context),
            canSetDoNotDisturb = SystemControls.canSetDoNotDisturb(context),
            canReadNotifications = SystemControls.canReadNotifications(context),
        )
    }

    private fun wifiLevel(wifi: WifiManager?, caps: NetworkCapabilities?): Int {
        val rssi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            caps?.signalStrength ?: Int.MIN_VALUE
        } else {
            @Suppress("DEPRECATION")
            runCatching { wifi?.connectionInfo?.rssi }.getOrNull() ?: Int.MIN_VALUE
        }
        if (rssi == Int.MIN_VALUE || rssi == NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED) return 0
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wifi != null) {
            val max = wifi.maxSignalLevel.coerceAtLeast(1)
            (wifi.calculateSignalLevel(rssi) * 4 + max / 2) / max
        } else {
            @Suppress("DEPRECATION")
            WifiManager.calculateSignalLevel(rssi, 5)
        }
    }

    private fun mobile(context: Context, caps: NetworkCapabilities?): MobileState? {
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) return null
        val phone = context.getSystemService(TelephonyManager::class.java) ?: return null
        return runCatching {
            MobileState(
                simReady = phone.simState == TelephonyManager.SIM_STATE_READY,
                operator = phone.networkOperatorName?.takeIf { it.isNotBlank() },
                level = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) phone.signalStrength?.level else null,
                inUse = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true,
            )
        }.getOrNull()
    }
}
