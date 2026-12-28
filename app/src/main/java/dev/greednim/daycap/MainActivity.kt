package dev.greednim.daycap

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.greednim.daycap.ui.screens.TodayScreen
import dev.greednim.daycap.ui.theme.DaycapTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DaycapTheme {
                TodayScreen()
            }
        }
    }
}
