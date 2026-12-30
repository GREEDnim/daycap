package dev.greednim.daycap.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.greednim.daycap.ui.theme.ThemeMode
import dev.greednim.daycap.ui.theme.applySystemNightMode
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.daycapSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "daycap_settings",
)

class DaycapSettingsStore(private val context: Context) {
    private val dataStore = context.daycapSettingsDataStore

    private object Keys {
        val ACTIVE_PROFILE_ID = stringPreferencesKey("active_profile_id")
        val STRICT_MODE = booleanPreferencesKey("strict_mode")
        val STRICT_AUTO_HOME = booleanPreferencesKey("strict_auto_home")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val PIN_ITERATIONS = intPreferencesKey("pin_iterations")
        val ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
        val LAST_KNOWN_DAY = stringPreferencesKey("last_known_day")
        val LAST_UPDATE_CHECK_EPOCH_MS = longPreferencesKey("last_update_check_epoch_ms")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val settings: Flow<DaycapSettings> = dataStore.data
        .catch { error ->
            // A corrupt/unreadable file should not crash enforcement startup.
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            DaycapSettings(
                activeProfileId = prefs[Keys.ACTIVE_PROFILE_ID],
                strictMode = prefs[Keys.STRICT_MODE] ?: false,
                strictAutoHome = prefs[Keys.STRICT_AUTO_HOME] ?: false,
                pinHash = prefs[Keys.PIN_HASH],
                pinSalt = prefs[Keys.PIN_SALT],
                pinIterations = prefs[Keys.PIN_ITERATIONS] ?: PinHasher.DEFAULT_ITERATIONS,
                onboardingComplete = prefs[Keys.ONBOARDING_COMPLETE] ?: false,
                lastKnownDay = prefs[Keys.LAST_KNOWN_DAY],
                lastUpdateCheckEpochMs = prefs[Keys.LAST_UPDATE_CHECK_EPOCH_MS],
                themeMode = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM,
            )
        }

    suspend fun setActiveProfileId(profileId: String) {
        require(profileId.isNotBlank()) { "Active profile id must not be blank" }
        dataStore.edit { it[Keys.ACTIVE_PROFILE_ID] = profileId }
    }

    suspend fun setStrictMode(enabled: Boolean) {
        dataStore.edit { it[Keys.STRICT_MODE] = enabled }
    }

    suspend fun setStrictAutoHome(enabled: Boolean) {
        dataStore.edit { it[Keys.STRICT_AUTO_HOME] = enabled }
    }

    suspend fun setOnboardingComplete(complete: Boolean) {
        dataStore.edit { it[Keys.ONBOARDING_COMPLETE] = complete }
    }

    suspend fun setLastKnownDay(day: String) {
        require(day.isNotBlank()) { "Day key must not be blank" }
        dataStore.edit { it[Keys.LAST_KNOWN_DAY] = day }
    }

    suspend fun setLastUpdateCheckEpochMs(epochMs: Long) {
        dataStore.edit { it[Keys.LAST_UPDATE_CHECK_EPOCH_MS] = epochMs }
    }

    suspend fun setThemeMode(mode: String) {
        val normalized = when (mode) {
            ThemeMode.LIGHT, ThemeMode.DARK -> mode
            else -> ThemeMode.SYSTEM
        }
        dataStore.edit { it[Keys.THEME_MODE] = normalized }
        applySystemNightMode(context, normalized)
    }

    suspend fun setPin(pin: String, iterations: Int = PinHasher.DEFAULT_ITERATIONS) {
        require(PinHasher.isValidPin(pin)) { "PIN must be 4-6 ASCII digits" }
        require(iterations > 0) { "Iterations must be positive" }
        val salt = PinHasher.generateSalt()
        // PBKDF2 is intentionally expensive; never run it on the main thread.
        val hash = withContext(Dispatchers.Default) { PinHasher.hash(pin, salt, iterations) }
        val encodedSalt = PinHasher.encode(salt)
        val encodedHash = PinHasher.encode(hash)
        dataStore.edit { prefs ->
            prefs[Keys.PIN_HASH] = encodedHash
            prefs[Keys.PIN_SALT] = encodedSalt
            prefs[Keys.PIN_ITERATIONS] = iterations
        }
    }

    suspend fun clearPin() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.PIN_HASH)
            prefs.remove(Keys.PIN_SALT)
            prefs.remove(Keys.PIN_ITERATIONS)
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        val current = settings.first()
        val encodedHash = current.pinHash ?: return false
        val encodedSalt = current.pinSalt ?: return false
        return try {
            withContext(Dispatchers.Default) {
                PinHasher.verify(
                    pin = pin,
                    salt = PinHasher.decode(encodedSalt),
                    expectedHash = PinHasher.decode(encodedHash),
                    iterations = current.pinIterations,
                )
            }
        } catch (_: IllegalArgumentException) {
            false
        }
    }
}
