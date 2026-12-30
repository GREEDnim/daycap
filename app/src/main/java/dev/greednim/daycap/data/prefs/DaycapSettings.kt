package dev.greednim.daycap.data.prefs

import dev.greednim.daycap.ui.theme.ThemeMode

/** Small scalar settings kept in DataStore; everything relational lives in Room. */
data class DaycapSettings(
    val activeProfileId: String? = null,
    val strictMode: Boolean = false,
    val strictAutoHome: Boolean = false,
    val pinHash: String? = null,
    val pinSalt: String? = null,
    val pinIterations: Int = PinHasher.DEFAULT_ITERATIONS,
    val onboardingComplete: Boolean = false,
    val lastKnownDay: String? = null,
    val lastUpdateCheckEpochMs: Long? = null,
    val themeMode: String = ThemeMode.SYSTEM,
) {
    val hasPin: Boolean get() = !pinHash.isNullOrBlank() && !pinSalt.isNullOrBlank()

    /** Strict mode always requires a PIN so it cannot be turned off casually. */
    val isStrictArmed: Boolean get() = strictMode && hasPin
}
