package io.github.davidleonel.sunset

import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.davidleonel.sunset.data.AppTheme
import io.github.davidleonel.sunset.ui.LaunchStage
import io.github.davidleonel.sunset.ui.LocalLaunchStage
import io.github.davidleonel.sunset.ui.SunsetRoot
import io.github.davidleonel.sunset.ui.SunsetTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val vm: MainViewModel = viewModel()
            val theme by vm.appTheme.collectAsStateWithLifecycle()
            // The Retro theme is always light (butter yellow), so the status bar needs dark icons even in dark mode.
            LaunchedEffect(theme) {
                if (theme == AppTheme.RETRO) {
                    val light = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    enableEdgeToEdge(light, light)
                } else {
                    enableEdgeToEdge()
                }
            }
            // Shared by the carousel and the launch animation: where the selected case is on screen.
            val launchStage = remember { LaunchStage() }
            SunsetTheme(theme) {
                CompositionLocalProvider(LocalLaunchStage provides launchStage) {
                    SunsetRoot(vm)
                }
            }
        }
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
