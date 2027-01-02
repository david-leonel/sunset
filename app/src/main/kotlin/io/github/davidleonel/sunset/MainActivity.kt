package io.github.davidleonel.sunset

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.davidleonel.sunset.data.AppTheme
import io.github.davidleonel.sunset.ui.Feedback
import io.github.davidleonel.sunset.ui.LaunchStage
import io.github.davidleonel.sunset.ui.LocalAnimations
import io.github.davidleonel.sunset.ui.LocalLaunchStage
import io.github.davidleonel.sunset.ui.SunsetRoot
import io.github.davidleonel.sunset.ui.SunsetTheme
import io.github.davidleonel.sunset.viewmodel.RootViewModel

class MainActivity : ComponentActivity() {
    private val vm: RootViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            val theme = settings.appTheme
            val animations = settings.animateBackground
            // The Retro theme is always light (butter yellow), so the status bar needs dark icons even in dark mode.
            LaunchedEffect(theme) {
                Feedback.retro = theme == AppTheme.RETRO
                if (theme == AppTheme.RETRO) {
                    val light = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    enableEdgeToEdge(light, light)
                } else {
                    enableEdgeToEdge()
                }
            }
            // Shared by the carousel and the launch animation: where the selected case is on screen.
            val launchStage = remember { LaunchStage() }
            CompositionLocalProvider(LocalLaunchStage provides launchStage, LocalAnimations provides animations) {
                SunsetTheme(theme) { SunsetRoot(vm) }
            }
        }
    }

    // As the home app, this activity is brought back (singleTask) whenever Home is pressed. Like
    // other launchers, Home then returns to the games view and closes whatever was open.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) vm.onHomePressed()
    }

    // Menu sounds and vibration: every key press that did something gets one (see Feedback). The
    // confirm button is passed on again below as DPAD_CENTER, which comes back through here; only
    // the outer press counts.
    private var keyDepth = 0

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val outer = keyDepth == 0
        if (outer) Feedback.beginKey()
        keyDepth++
        val handled = try {
            super.dispatchKeyEvent(event)
        } finally {
            keyDepth--
        }
        if (outer) Feedback.endKey(event, handled, (application as SunsetApplication).prefs.swapAB)
        return handled
    }

    // The confirm button (A, or B when swapped) clicks the focused item in the setup and settings.
    // Screens that handle it themselves (the games view) consume the key before it gets here.
    private fun confirmKeyCode(): Int {
        val swapped = (application as SunsetApplication).prefs.swapAB
        return if (swapped) KeyEvent.KEYCODE_BUTTON_B else KeyEvent.KEYCODE_BUTTON_A
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == confirmKeyCode()) {
            window.decorView.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER))
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    // The gamepad's "back" button (B, or A when swapped) acts like the Android back button.
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val swapped = (application as SunsetApplication).prefs.swapAB
        val backButton = if (swapped) KeyEvent.KEYCODE_BUTTON_A else KeyEvent.KEYCODE_BUTTON_B
        if (keyCode == backButton) {
            onBackPressedDispatcher.onBackPressed()
            return true
        }
        if (keyCode == confirmKeyCode()) {
            if (event.repeatCount == 0) {
                window.decorView.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
