package com.akshayashokcode.pockettoys

import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import com.akshayashokcode.pockettoys.platform.PlatformServices
import com.akshayashokcode.pockettoys.platform.androidServices

/**
 * The one activity every Android app uses: full screen, screen kept on, sensors and audio
 * only while visible, back handled by the game first. Each app subclasses it with its
 * content, e.g. `class MainActivity : GameActivity({ services, _ -> RingTossApp(services) })`.
 *
 * Debug launch extras: `--ez unlockAll true` opens every level, `--ei level 7` starts on
 * level 8, `--ez touchTilt true` tilts by dragging, `--ez logTilt true` logs the sensors,
 * `--ei dayShift 1` pretends it is tomorrow (daily puzzle and streak testing).
 * The content gets the extras too, for its own switches.
 */
open class GameActivity(
    private val content: @Composable (services: PlatformServices, extras: Bundle?) -> Unit,
    /** Whether the game's background is dark, so the clock and battery icons must be light. */
    private val darkBackdrop: Boolean = false,
) : ComponentActivity() {
    private lateinit var services: PlatformServices

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = if (darkBackdrop) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        // A tilt game: the screen must not dim while the phone is held still.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // The switches below are for testing: a published app ignores them.
        val x = intent.extras?.takeIf { applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 }
        services = androidServices(
            this,
            touchTilt = x?.getBoolean("touchTilt", false) ?: false,
            logTilt = x?.getBoolean("logTilt", false) ?: false,
            unlockAll = x?.getBoolean("unlockAll", false) ?: false,
            startLevel = x?.getInt("level", -1) ?: -1,
            dayShift = x?.getInt("dayShift", 0) ?: 0,
        )
        setContent { content(services, x) }
        // Back goes to the game first (close the level list, leave a game for the menu);
        // when the game doesn't want it, the app closes.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (services.onBack?.invoke() == true) return
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
                isEnabled = true
            }
        })
    }

    // Sensors and audio run only while the game is on screen.
    override fun onResume() {
        super.onResume()
        services.resume()
    }

    override fun onPause() {
        services.pause()
        super.onPause()
    }
}
