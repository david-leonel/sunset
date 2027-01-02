package io.github.davidleonel.sunset

import android.app.Application
import io.github.davidleonel.sunset.data.AppDatabase
import io.github.davidleonel.sunset.data.Prefs
import io.github.davidleonel.sunset.ui.Feedback

class SunsetApplication : Application() {
    val database: AppDatabase by lazy { AppDatabase.create(this) }
    val prefs: Prefs by lazy { Prefs(this) }

    override fun onCreate() {
        super.onCreate()
        Feedback.init(this, prefs)
    }
}
