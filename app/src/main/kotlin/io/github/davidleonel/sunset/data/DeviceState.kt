package io.github.davidleonel.sunset.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What Android says about Sunset right now, read again each time Sunset comes back (see [refresh]). */
data class Device(
    /** "All files access", which scanning needs. */
    val hasAccess: Boolean = false,
    /** Android only hands out app shortcuts (Peanuts Native etc.) to the default home app. */
    val isDefaultHome: Boolean = false,
    /** Ids of the emulators that are installed. */
    val installedEmulators: Set<String> = emptySet(),
)

class DeviceState(private val context: Context) {
    private val _device = MutableStateFlow(Device())
    val device: StateFlow<Device> = _device.asStateFlow()

    val current: Device get() = _device.value

    fun refresh() {
        val pm = context.packageManager
        _device.value = Device(
            hasAccess = StorageAccess.has(context),
            isDefaultHome = HomeApp.isDefault(context),
            installedEmulators = Emulators.all.filter { EmulatorLauncher.isInstalled(pm, it.packageName) }.map { it.id }.toSet(),
        )
    }
}
