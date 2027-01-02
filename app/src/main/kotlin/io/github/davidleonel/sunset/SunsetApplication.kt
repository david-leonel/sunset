package io.github.davidleonel.sunset

import android.app.Application
import io.github.davidleonel.sunset.data.AppDatabase
import io.github.davidleonel.sunset.data.Definitions
import io.github.davidleonel.sunset.data.Prefs
import io.github.davidleonel.sunset.ui.Feedback

class SunsetApplication : Application() {
    val database: AppDatabase by lazy { AppDatabase.create(this) }
    val prefs: Prefs by lazy { Prefs(this) }

    /** What the screens and the background work share (see [AppGraph]). Made on first use. */
    val graph: AppGraph by lazy { AppGraph(this) }

    override fun onCreate() {
        super.onCreate()
        // The emulators and systems, before anything looks one up.
        Definitions.load(this)
        Feedback.init(this, prefs)
    }
}
