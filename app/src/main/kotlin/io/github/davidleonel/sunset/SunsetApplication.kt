package io.github.davidleonel.sunset

import android.app.Application
import android.os.StrictMode
import io.github.davidleonel.sunset.data.AppDatabase
import io.github.davidleonel.sunset.data.Prefs
import io.github.davidleonel.sunset.ui.Feedback

class SunsetApplication : Application() {
    val database: AppDatabase by lazy { AppDatabase.create(this) }
    val prefs: Prefs by lazy { Prefs(this) }

    override fun onCreate() {
        super.onCreate()
        // Several emulators are started with a plain file:// URI. Without this, Android throws a
        // FileUriExposedException as soon as such an intent is sent.
        StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().build())
        Feedback.init(this, prefs)
    }
}
