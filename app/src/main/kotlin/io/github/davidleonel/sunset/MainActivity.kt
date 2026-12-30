package io.github.davidleonel.sunset

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.davidleonel.sunset.ui.SunsetRoot
import io.github.davidleonel.sunset.ui.SunsetTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            SunsetTheme {
                SunsetRoot()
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
