import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// Sunset's ScreenScraper developer credentials. They are kept out of git: put them in local.properties
// (screenscraper.devid / screenscraper.devpassword) or in the environment variables of the same name in
// capitals (SCREENSCRAPER_DEVID, ...). Without them, game descriptions and videos are off.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}
fun secret(name: String): String =
    (localProperties.getProperty(name) ?: System.getenv(name.uppercase().replace('.', '_')) ?: "")
        .replace("\\", "\\\\").replace("\"", "\\\"")

android {
    namespace = "io.github.davidleonel.sunset"
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "io.github.davidleonel.sunset"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"

        // "new String(...)" on purpose: a plain string would be a compile-time constant, copied into
        // the classes that use it, and an incremental build could keep the old value after
        // local.properties changes.
        buildConfigField("String", "SS_DEV_ID", "new String(\"${secret("screenscraper.devid")}\")")
        buildConfigField("String", "SS_DEV_PASSWORD", "new String(\"${secret("screenscraper.devpassword")}\")")
        buildConfigField("String", "SS_API_BASE", "new String(\"https://api.screenscraper.fr/api2/\")")
        buildConfigField("String", "RA_API_BASE", "new String(\"https://retroachievements.org/API/\")")
        buildConfigField("String", "RA_MEDIA_BASE", "new String(\"https://media.retroachievements.org\")")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
        debug {
            // Debug builds can talk to a stand-in ScreenScraper for testing (screenscraper.apibase,
            // for example http://localhost:8080/api2/ with "adb reverse"). Release builds never can.
            val testBase = secret("screenscraper.apibase")
            if (testBase.isNotEmpty()) buildConfigField("String", "SS_API_BASE", "new String(\"$testBase\")")
            // The same for RetroAchievements (retroachievements.apibase, for example http://localhost:8081/API/).
            val raTestBase = secret("retroachievements.apibase")
            if (raTestBase.isNotEmpty()) buildConfigField("String", "RA_API_BASE", "new String(\"$raTestBase\")")
            val raTestMedia = secret("retroachievements.mediabase")
            if (raTestMedia.isNotEmpty()) buildConfigField("String", "RA_MEDIA_BASE", "new String(\"$raTestMedia\")")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    jvmToolchain(17)
}

// Each database version's schema is saved here and committed, so migrations can be generated and checked.
room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.work.runtime.ktx)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
}
