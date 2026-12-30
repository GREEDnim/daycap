package dev.greednim.daycap

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.greednim.daycap.ui.AppViewModel
import dev.greednim.daycap.ui.DaycapApp
import dev.greednim.daycap.ui.theme.DaycapTheme
import dev.greednim.daycap.ui.theme.ThemeMode
import dev.greednim.daycap.ui.theme.applySystemNightMode

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashStartMs = SystemClock.uptimeMillis()
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Hold the splash until settings are loaded AND the locking animation has
        // had time to finish. Android 12+ dismisses splash as soon as the first
        // frame is drawn, ignoring windowSplashScreenAnimationDuration, so the
        // minimum hold is enforced here to avoid cutting the animation short.
        val holdForIntro = savedInstanceState == null
        splashScreen.setKeepOnScreenCondition {
            viewModel.settings.value == null ||
                (holdForIntro && SystemClock.uptimeMillis() - splashStartMs < SPLASH_MIN_DURATION_MS)
        }
        enableEdgeToEdge()
        viewModel.handleIntent(intent)
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val mode = settings?.themeMode ?: ThemeMode.SYSTEM
            val darkTheme = when (mode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                else -> isSystemInDarkTheme()
            }
            LaunchedEffect(mode) { applySystemNightMode(applicationContext, mode) }
            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                )
            }
            DaycapTheme(darkTheme = darkTheme) {
                DaycapApp(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.onResume()
    }

    companion object {
        const val ACTION_ADD_RULE = "dev.greednim.daycap.action.ADD_RULE"

        /** Matches the splash AVD length (~720ms) plus a short settle beat. */
        private const val SPLASH_MIN_DURATION_MS = 740L
    }
}
