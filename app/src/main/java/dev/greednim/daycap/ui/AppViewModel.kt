package dev.greednim.daycap.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.greednim.daycap.DaycapApplication
import dev.greednim.daycap.BuildConfig
import dev.greednim.daycap.data.prefs.DaycapSettings
import dev.greednim.daycap.data.usage.DayUsage
import dev.greednim.daycap.data.usage.RangeUsage
import dev.greednim.daycap.domain.StreakCalculator
import dev.greednim.daycap.domain.UsageFilter
import dev.greednim.daycap.enforcement.DaycapMonitorService
import dev.greednim.daycap.enforcement.DiagnosticsSnapshot
import dev.greednim.daycap.enforcement.PermissionStatus
import dev.greednim.daycap.enforcement.ProtectionStatus
import dev.greednim.daycap.domain.TimeMath
import dev.greednim.daycap.domain.model.DailyLimitSnapshot
import dev.greednim.daycap.domain.model.EmergencyPass
import dev.greednim.daycap.domain.model.Rule
import dev.greednim.daycap.domain.model.ScheduleDraft
import dev.greednim.daycap.platform.InstalledApp
import dev.greednim.daycap.update.UpdateState
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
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

    private val _todayHourly = MutableStateFlow<List<Long>>(emptyList())
    val todayHourly: StateFlow<List<Long>> = _todayHourly.asStateFlow()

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

    val updateState: StateFlow<UpdateState> = container.updateManager.state

    fun setThemeMode(mode: String) {
        viewModelScope.launch { container.settingsStore.setThemeMode(mode) }
    }

    fun checkForUpdates() = container.updateManager.checkForUpdate()

    fun downloadUpdate() = container.updateManager.downloadLatest()

    fun updateInstallIntent(): Intent? = container.updateManager.installIntent()

    fun canRequestInstall(): Boolean = container.updateManager.canRequestInstall()

    fun unknownSourcesIntent(): Intent = container.updateManager.unknownSourcesIntent()

    private val _shortcutAction = MutableStateFlow<String?>(null)
    val shortcutAction: StateFlow<String?> = _shortcutAction.asStateFlow()

    fun handleIntent(intent: Intent?) {
        if (intent?.action == dev.greednim.daycap.MainActivity.ACTION_ADD_RULE) {
            _shortcutAction.value = dev.greednim.daycap.MainActivity.ACTION_ADD_RULE
        }
    }

    fun clearShortcutAction() {
        _shortcutAction.value = null
    }

    private val _insights = MutableStateFlow<InsightsData?>(null)
    val insights: StateFlow<InsightsData?> = _insights.asStateFlow()

    private val _insightsFailed = MutableStateFlow(false)
    val insightsFailed: StateFlow<Boolean> = _insightsFailed.asStateFlow()

    private val insightsRefreshMutex = Mutex()
    private var lastInsightsRefreshAtMs = 0L

    fun onResume() {
        val status = container.permissionChecker.status()
        _permissions.value = status
        syncMonitor(status)
        refreshToday()
        // force=false uses the 30s debounce so re-opening the app doesn't kick
        // off a 60-day UsageStats rescan on every resume.
        refreshInsights(force = false)
        container.updateManager.maybeCheckForUpdates()
    }

    private fun syncMonitor(status: PermissionStatus = container.permissionChecker.status()) {
        if (status.blockingReady) {
            DaycapMonitorService.start(getApplication())
        } else {
            DaycapMonitorService.stop(getApplication())
        }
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
        PermissionTarget.OVERLAY -> container.permissionChecker.overlaySettingsIntent()
        PermissionTarget.NOTIFICATIONS -> container.permissionChecker.notificationSettingsIntent()
        PermissionTarget.BATTERY -> container.permissionChecker.batteryOptimizationSettingsIntent()
        PermissionTarget.APP_DETAILS -> container.permissionChecker.appDetailsSettingsIntent()
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            container.settingsStore.setOnboardingComplete(true)
            syncMonitor()
        }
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

    /** Writes a local JSON snapshot (rules, schedules, snapshots, cached usage) to a SAF URI. */
    fun exportData(uri: Uri, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = runCatching {
                val now = System.currentTimeMillis()
                val today = TimeMath.localDateAt(now, ZoneId.systemDefault())
                val startDay = today.minusDays((StreakCalculator.BEST_STREAK_WINDOW_DAYS - 1).toLong())
                val profile = container.profileRepository.getOrCreateActiveProfile()
                val activeRules = container.ruleRepository.getActiveRules(profile.id)
                val snapshots = container.ruleRepository.getSnapshots(profile.id, startDay, today)
                val usage = container.usageStatsRepository.cachedRangeUsage(profile.id, startDay, today)
                val json = withContext(Dispatchers.Default) {
                    JSONObject().apply {
                        put("app", "Daycap")
                        put("version", BuildConfig.VERSION_NAME)
                        put("exportedAtEpochMs", now)
                        put(
                            "rules",
                            JSONArray().apply {
                                activeRules.forEach { rule ->
                                    put(
                                        JSONObject().apply {
                                            put("packageName", rule.packageName)
                                            put("appName", rule.appName)
                                            put("enabled", rule.enabled)
                                            put("dailyLimitMinutes", rule.dailyLimitMinutes)
                                            put("freshStartAtEpochMs", rule.freshStartAtEpochMs ?: JSONObject.NULL)
                                            put("freshStartUsageMs", rule.freshStartUsageMs)
                                            put(
                                                "schedules",
                                                JSONArray().apply {
                                                    rule.schedules.forEach { schedule ->
                                                        put(
                                                            JSONObject().apply {
                                                                put("enabled", schedule.enabled)
                                                                put("startMinute", schedule.startMinute)
                                                                put("endMinute", schedule.endMinute)
                                                                put("daysMask", schedule.daysMask)
                                                            },
                                                        )
                                                    }
                                                },
                                            )
                                        },
                                    )
                                }
                            },
                        )
                        put(
                            "snapshots",
                            JSONArray().apply {
                                snapshots.forEach { snapshot ->
                                    put(
                                        JSONObject().apply {
                                            put("day", snapshot.day.toString())
                                            put("packageName", snapshot.packageName)
                                            put("limitMinutes", snapshot.limitMinutes)
                                            put("enabled", snapshot.enabled)
                                            put("baselineUsageMs", snapshot.baselineUsageMs)
                                        },
                                    )
                                }
                            },
                        )
                        put(
                            "usageDaily",
                            JSONArray().apply {
                                usage.days.forEach { dayUsage ->
                                    dayUsage.usageByPackage.forEach { (packageName, usageMs) ->
                                        put(
                                            JSONObject().apply {
                                                put("day", dayUsage.day.toString())
                                                put("packageName", packageName)
                                                put("usageMs", usageMs)
                                            },
                                        )
                                    }
                                }
                            },
                        )
                    }.toString(2)
                }
                withContext(Dispatchers.IO) {
                    val stream = getApplication<Application>().contentResolver.openOutputStream(uri)
                        ?: error("Unable to open export destination")
                    stream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                }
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
        val excludedPackages = withContext(Dispatchers.Default) {
            container.installedAppsCatalog.nonBlockablePackages()
        }
        // One UsageEvents pass yields both per-app totals and the hourly ribbon.
        val usage = container.usageStatsRepository.refreshDayUsage(
            profileId = profileId,
            day = day,
            nowMs = now,
            hourlyExclusions = excludedPackages,
        )
        val displayUsage = usage.copy(
            usageByPackage = UsageFilter.visibleUsage(usage.usageByPackage, excludedPackages),
        )
        val passes = container.passRepository.passesForDay(profileId, day)
        _todayUsage.value = displayUsage
        _todayHourly.value = usage.hourlyMs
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
