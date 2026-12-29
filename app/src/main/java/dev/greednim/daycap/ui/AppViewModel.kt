package dev.greednim.daycap.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.greednim.daycap.DaycapApplication
import dev.greednim.daycap.data.prefs.DaycapSettings
import dev.greednim.daycap.data.usage.DayUsage
import dev.greednim.daycap.data.usage.RangeUsage
import dev.greednim.daycap.domain.StreakCalculator
import dev.greednim.daycap.domain.UsageFilter
import dev.greednim.daycap.enforcement.DiagnosticsSnapshot
import dev.greednim.daycap.enforcement.PermissionStatus
import dev.greednim.daycap.enforcement.ProtectionStatus
import dev.greednim.daycap.domain.TimeMath
import dev.greednim.daycap.domain.model.DailyLimitSnapshot
import dev.greednim.daycap.domain.model.EmergencyPass
import dev.greednim.daycap.domain.model.Rule
import dev.greednim.daycap.domain.model.ScheduleDraft
import dev.greednim.daycap.platform.InstalledApp
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

    val protection: StateFlow<ProtectionStatus> = combine(
        permissions,
        diagnostics,
        settings,
    ) { permissions, diagnostics, settings ->
        ProtectionStatus(
            permissions = permissions,
            runtime = diagnostics,
            strictArmed = settings?.isStrictArmed == true,
            strictAutoHome = settings?.strictAutoHome == true,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        ProtectionStatus(
            permissions = container.permissionChecker.status(),
            runtime = container.diagnostics.snapshot.value,
        ),
    )

    private val _todayUsage = MutableStateFlow<DayUsage?>(null)
    val todayUsage: StateFlow<DayUsage?> = _todayUsage.asStateFlow()

    private val _todayPasses = MutableStateFlow<List<EmergencyPass>>(emptyList())
    val todayPasses: StateFlow<List<EmergencyPass>> = _todayPasses.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledApp>?>(null)
    val installedApps: StateFlow<List<InstalledApp>?> = _installedApps.asStateFlow()

    private val _installedAppsFailed = MutableStateFlow(false)
    val installedAppsFailed: StateFlow<Boolean> = _installedAppsFailed.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    fun showMessage(message: String) {
        _messages.tryEmit(message)
    }

    private val _insights = MutableStateFlow<InsightsData?>(null)
    val insights: StateFlow<InsightsData?> = _insights.asStateFlow()

    private val _insightsFailed = MutableStateFlow(false)
    val insightsFailed: StateFlow<Boolean> = _insightsFailed.asStateFlow()

    private val insightsRefreshMutex = Mutex()
    private var lastInsightsRefreshAtMs = 0L

    fun onResume() {
        _permissions.value = container.permissionChecker.status()
        refreshToday()
        refreshInsights()
    }

    /**
     * Loads the trailing 60-day usage/snapshot history used by Today's streak
     * and the 7/30-day Insights screens. [force] bypasses the small debounce so
     * returning to the app or editing a rule always recomputes.
     */
    fun refreshInsights(force: Boolean = true) {
        viewModelScope.launch {
            try {
                insightsRefreshMutex.withLock {
                    val startedAt = System.currentTimeMillis()
                    val zone = ZoneId.systemDefault()
                    val today = TimeMath.localDateAt(startedAt, zone)
                    val startDay = today.minusDays((StreakCalculator.BEST_STREAK_WINDOW_DAYS - 1).toLong())
                    val profileId = container.profileRepository.getOrCreateActiveProfile().id
                    val permissions = container.permissionChecker.status()
                    _permissions.value = permissions
                    container.ruleRepository.ensureDailySnapshots(profileId, today, startedAt)
                    val rules = container.ruleRepository.getActiveRules(profileId)
                    val snapshots = container.ruleRepository.getSnapshots(profileId, startDay, today)

                    // Seed from the Room cache immediately on cold start so Insights
                    // and Today's streak never wait for the 60-day UsageStats scan.
                    if (_insights.value == null) {
                        val cached = container.usageStatsRepository.cachedRangeUsage(
                            profileId = profileId,
                            startDay = startDay,
                            endDay = today,
                        )
                        _insights.value = buildInsightsData(
                            today = today,
                            rangeUsage = cached,
                            snapshots = snapshots,
                            rules = rules,
                            usageAccessGranted = permissions.usageAccessGranted,
                            refreshedAtMs = startedAt,
                        )
                        _insightsFailed.value = false
                    }

                    if (!force &&
                        startedAt - lastInsightsRefreshAtMs < INSIGHTS_MIN_REFRESH_INTERVAL_MS
                    ) {
                        return@withLock
                    }

                    val rangeUsage = if (permissions.usageAccessGranted) {
                        container.usageStatsRepository.refreshRangeUsage(
                            profileId = profileId,
                            startDay = startDay,
                            endDay = today,
                            nowMs = startedAt,
                        )
                    } else {
                        container.usageStatsRepository.cachedRangeUsage(profileId, startDay, today)
                    }
                    _insights.value = buildInsightsData(
                        today = today,
                        rangeUsage = rangeUsage,
                        snapshots = snapshots,
                        rules = rules,
                        usageAccessGranted = permissions.usageAccessGranted,
                        refreshedAtMs = startedAt,
                    )
                    _insightsFailed.value = false
                    lastInsightsRefreshAtMs = System.currentTimeMillis()
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _insightsFailed.value = true
            }
        }
    }

    private suspend fun buildInsightsData(
        today: LocalDate,
        rangeUsage: RangeUsage,
        snapshots: List<DailyLimitSnapshot>,
        rules: List<Rule>,
        usageAccessGranted: Boolean,
        refreshedAtMs: Long,
    ): InsightsData {
        val excludedPackages = withContext(Dispatchers.Default) {
            container.installedAppsCatalog.nonBlockablePackages()
        }
        val usageByDay = LinkedHashMap<LocalDate, Map<String, Long>>()
        for (dayUsage in rangeUsage.days) {
            usageByDay[dayUsage.day] = UsageFilter.visibleUsage(
                dayUsage.usageByPackage,
                excludedPackages,
            )
        }
        val packages = buildSet {
            usageByDay.values.forEach { addAll(it.keys) }
            rules.forEach { add(it.packageName) }
            snapshots.forEach { add(it.packageName) }
        }
        val labels = withContext(Dispatchers.Default) {
            buildMap {
                rules.forEach { put(it.packageName, it.appName) }
                packages.forEach { packageName ->
                    if (packageName !in this) {
                        put(
                            packageName,
                            container.installedAppsCatalog.labelForPackage(packageName),
                        )
                    }
                }
            }
        }
        return InsightsData(
            today = today,
            usageByDay = usageByDay,
            snapshots = snapshots,
            rules = rules,
            appLabels = labels,
            usageAccessGranted = usageAccessGranted,
            refreshedAtMs = refreshedAtMs,
        )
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
        if (!force && (_installedApps.value != null || _installedAppsFailed.value)) return
        viewModelScope.launch {
            _installedAppsFailed.value = false
            try {
                val apps = withContext(Dispatchers.Default) {
                    container.installedAppsCatalog.launchableApps()
                }
                _installedApps.value = apps
            } catch (_: Throwable) {
                _installedApps.value = null
                _installedAppsFailed.value = true
            }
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
        startFromNow: Boolean = false,
        onResult: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val ok = runCatching {
                val zone = ZoneId.systemDefault()
                val now = System.currentTimeMillis()
                val today = TimeMath.localDateAt(now, zone)
                val profileId = container.profileRepository.getOrCreateActiveProfile().id
                val currentUsageMs = if (startFromNow && dailyLimitMinutes > 0) {
                    container.usageStatsRepository
                        .refreshDayUsage(profileId, today, now)
                        .usageByPackage[packageName] ?: 0L
                } else {
                    0L
                }
                container.ruleRepository.saveRule(
                    profileId = profileId,
                    packageName = packageName,
                    appName = appName,
                    enabled = enabled,
                    dailyLimitMinutes = dailyLimitMinutes,
                    schedule = schedule,
                    today = today,
                    nowMs = now,
                    startFromNow = startFromNow,
                    currentUsageMs = currentUsageMs,
                    zoneId = zone,
                )
                refreshTodayInternal(profileId, today, now)
                refreshInsights()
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
                refreshInsights()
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
        val excludedPackages = withContext(Dispatchers.Default) {
            container.installedAppsCatalog.nonBlockablePackages()
        }
        val displayUsage = usage.copy(
            usageByPackage = UsageFilter.visibleUsage(usage.usageByPackage, excludedPackages),
        )
        val passes = container.passRepository.passesForDay(profileId, day)
        _todayUsage.value = displayUsage
        _todayPasses.value = passes
        val permissions = container.permissionChecker.status()
        _permissions.value = permissions
        val current = _insights.value
        if (current != null && current.today == day && permissions.usageAccessGranted) {
            _insights.value = current.copy(
                usageByDay = current.usageByDay + (day to displayUsage.usageByPackage),
            )
        }
    }

    private companion object {
        const val INSIGHTS_MIN_REFRESH_INTERVAL_MS = 30_000L
    }
}
