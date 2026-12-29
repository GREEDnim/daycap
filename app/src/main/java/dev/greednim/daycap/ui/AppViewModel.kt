package dev.greednim.daycap.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.greednim.daycap.DaycapApplication
import dev.greednim.daycap.data.prefs.DaycapSettings
import dev.greednim.daycap.data.usage.DayUsage
import dev.greednim.daycap.enforcement.DiagnosticsSnapshot
import dev.greednim.daycap.enforcement.PermissionStatus
import dev.greednim.daycap.domain.TimeMath
import dev.greednim.daycap.domain.model.EmergencyPass
import dev.greednim.daycap.domain.model.Rule
import dev.greednim.daycap.domain.model.ScheduleDraft
import dev.greednim.daycap.platform.InstalledApp
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * App-level state holder shared by the Compose screens. It wraps the
 * repositories, exposes lifecycle-refreshed state, and keeps all persistence
 * and PIN work off the main thread.
 */
class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as DaycapApplication).container

    val settings: StateFlow<DaycapSettings?> = container.settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _rulesLoaded = MutableStateFlow(false)
    val rulesLoaded: StateFlow<Boolean> = _rulesLoaded.asStateFlow()

    val rules: StateFlow<List<Rule>> = flow {
        val profile = container.profileRepository.getOrCreateActiveProfile()
        emitAll(container.ruleRepository.observeRules(profile.id))
    }
        .onEach { _rulesLoaded.value = true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _permissions = MutableStateFlow(container.permissionChecker.status())
    val permissions: StateFlow<PermissionStatus> = _permissions.asStateFlow()

    val diagnostics: StateFlow<DiagnosticsSnapshot> = container.diagnostics.snapshot

    private val _todayUsage = MutableStateFlow<DayUsage?>(null)
    val todayUsage: StateFlow<DayUsage?> = _todayUsage.asStateFlow()

    private val _todayPasses = MutableStateFlow<List<EmergencyPass>>(emptyList())
    val todayPasses: StateFlow<List<EmergencyPass>> = _todayPasses.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledApp>?>(null)
    val installedApps: StateFlow<List<InstalledApp>?> = _installedApps.asStateFlow()

    fun onResume() {
        _permissions.value = container.permissionChecker.status()
        refreshToday()
    }

    fun refreshPermissions() {
        _permissions.value = container.permissionChecker.status()
    }

    fun refreshToday() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val today = TimeMath.localDateAt(now, ZoneId.systemDefault())
            val profileId = container.profileRepository.getOrCreateActiveProfile().id
            refreshTodayInternal(profileId, today, now)
        }
    }

    fun loadInstalledApps(force: Boolean = false) {
        if (!force && _installedApps.value != null) return
        viewModelScope.launch {
            val apps = withContext(Dispatchers.Default) {
                container.installedAppsCatalog.launchableApps()
            }
            _installedApps.value = apps
        }
    }

    fun appLabel(packageName: String): String =
        container.installedAppsCatalog.labelForPackage(packageName)

    fun settingsIntent(target: PermissionTarget): Intent = when (target) {
        PermissionTarget.USAGE_ACCESS -> container.permissionChecker.usageAccessSettingsIntent()
        PermissionTarget.ACCESSIBILITY -> container.permissionChecker.accessibilitySettingsIntent()
        PermissionTarget.OVERLAY -> container.permissionChecker.overlaySettingsIntent()
        PermissionTarget.BATTERY -> container.permissionChecker.batteryOptimizationSettingsIntent()
        PermissionTarget.APP_DETAILS -> container.permissionChecker.appDetailsSettingsIntent()
    }

    fun completeOnboarding() {
        viewModelScope.launch { container.settingsStore.setOnboardingComplete(true) }
    }

    fun saveRule(
        packageName: String,
        appName: String,
        enabled: Boolean,
        dailyLimitMinutes: Int,
        schedule: ScheduleDraft?,
        onResult: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val ok = runCatching {
                val now = System.currentTimeMillis()
                val today = TimeMath.localDateAt(now, ZoneId.systemDefault())
                val profileId = container.profileRepository.getOrCreateActiveProfile().id
                container.ruleRepository.saveRule(
                    profileId = profileId,
                    packageName = packageName,
                    appName = appName,
                    enabled = enabled,
                    dailyLimitMinutes = dailyLimitMinutes,
                    schedule = schedule,
                    today = today,
                    nowMs = now,
                )
                refreshTodayInternal(profileId, today, now)
            }.isSuccess
            onResult(ok)
        }
    }

    fun deleteRule(ruleId: String, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = runCatching {
                val now = System.currentTimeMillis()
                val today = TimeMath.localDateAt(now, ZoneId.systemDefault())
                val profileId = container.profileRepository.getOrCreateActiveProfile().id
                container.ruleRepository.deleteRule(profileId, ruleId, today, now)
                refreshTodayInternal(profileId, today, now)
            }.isSuccess
            onResult(ok)
        }
    }

    fun verifyPin(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch { onResult(container.settingsStore.verifyPin(pin)) }
    }

    fun setPin(pin: String, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = runCatching { container.settingsStore.setPin(pin) }.isSuccess
            onResult(ok)
        }
    }

    fun changePin(currentPin: String, newPin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            if (!container.settingsStore.verifyPin(currentPin)) {
                onResult(false)
                return@launch
            }
            val ok = runCatching { container.settingsStore.setPin(newPin) }.isSuccess
            onResult(ok)
        }
    }

    fun removePin(currentPin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            if (!container.settingsStore.verifyPin(currentPin)) {
                onResult(false)
                return@launch
            }
            container.settingsStore.clearPin()
            onResult(true)
        }
    }

    fun setStrictMode(enabled: Boolean, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            container.settingsStore.setStrictMode(enabled)
            onDone()
        }
    }

    fun setStrictAutoHome(enabled: Boolean) {
        viewModelScope.launch { container.settingsStore.setStrictAutoHome(enabled) }
    }

    private suspend fun refreshTodayInternal(profileId: String, day: LocalDate, now: Long) {
        val usage = container.usageStatsRepository.refreshDayUsage(profileId, day, now)
        val passes = container.passRepository.passesForDay(profileId, day)
        _todayUsage.value = usage
        _todayPasses.value = passes
        _permissions.value = container.permissionChecker.status()
    }
}
