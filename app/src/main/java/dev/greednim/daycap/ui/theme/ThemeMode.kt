package dev.greednim.daycap.ui.theme

import android.content.Context
import android.os.Build
import android.app.UiModeManager

/** Appearance preference values stored in DataStore. */
object ThemeMode {
    const val SYSTEM = "system"
    const val LIGHT = "light"
    const val DARK = "dark"
}

/**
 * Applies the in-app appearance choice to the platform uiMode so XML surfaces
 * (the block screen) follow the same light/dark choice as Compose screens.
 * API 31+ can override night mode per app; older releases follow the system.
 */
@Suppress("NewApi")
fun applySystemNightMode(context: Context, mode: String) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val manager = context.getSystemService(UiModeManager::class.java) ?: return
    val nightMode = when (mode) {
        ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
        ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
        else -> UiModeManager.MODE_NIGHT_AUTO
    }
    runCatching { manager.setApplicationNightMode(nightMode) }
}
