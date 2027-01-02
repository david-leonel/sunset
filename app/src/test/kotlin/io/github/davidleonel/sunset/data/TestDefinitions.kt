package io.github.davidleonel.sunset.data

import java.io.File

/** The built-in definitions, read from the source tree (unit tests run in the app module's folder). */
object TestDefinitions {
    private val folder = File("src/main/assets/systems")

    val emulators: String get() = File(folder, Definitions.EMULATORS_FILE).readText()
    val platforms: String get() = File(folder, Definitions.PLATFORMS_FILE).readText()

    /** Puts the built-in definitions in use, as the app does at start. */
    fun install(): Definitions.Parsed = Definitions.parse(emulators, platforms, null, null).also { Definitions.install(it) }
}
