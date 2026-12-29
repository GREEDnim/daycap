package dev.greednim.daycap

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dev.greednim.daycap.ui.AppViewModel
import dev.greednim.daycap.ui.DaycapApp
import dev.greednim.daycap.ui.SplashReveal
import dev.greednim.daycap.ui.theme.DaycapTheme

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var showReveal by rememberSaveable { mutableStateOf(!revealShown) }
            LaunchedEffect(Unit) { revealShown = true }
            DaycapTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    DaycapApp(viewModel)
                    if (showReveal) {
                        SplashReveal(onFinished = { showReveal = false })
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onResume()
    }

    companion object {
        /** Brand reveal plays once per process (cold start), not on rotation or resume. */
        private var revealShown = false
    }
}
