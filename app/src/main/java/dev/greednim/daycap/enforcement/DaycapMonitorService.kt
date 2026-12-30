package dev.greednim.daycap.enforcement

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.inputmethod.InputMethodManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.greednim.daycap.AppContainer
import dev.greednim.daycap.DaycapApplication
import dev.greednim.daycap.MainActivity
import dev.greednim.daycap.R
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Always-on foreground service that polls UsageStats once per second while the
 * screen is interactive and unlocked. It drives the same [BlockCoordinator]
 * state machine the old accessibility service did, without requiring
 * AccessibilityService (so UPI/payment apps do not flag Daycap).
 */
class DaycapMonitorService : Service() {
    private lateinit var container: AppContainer
    private var coordinator: BlockCoordinator? = null
    private var serviceScope: CoroutineScope? = null
    private var poller: ForegroundAppPoller? = null
    private var profileId: String? = null
    private var screenReceiverRegistered = false
    private var blockActionReceiverRegistered = false
    private var bootstrapped = false
    private var serviceShutDown = false

    @Volatile
    private var imePackages: Set<String> = emptySet()

    @Volatile
    private var activeEnforcement = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val unlockRetry = Runnable { recheckForeground() }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> onScreenOffBroadcast()
                Intent.ACTION_SCREEN_ON -> recheckForeground()
                Intent.ACTION_USER_PRESENT -> recheckForeground(retryIfLocked = true)
            }
        }
    }

    private val blockActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val scope = serviceScope ?: return
            when (intent?.action) {
                BlockActivity.ACTION_BLOCK_FINISHED ->
                    scope.launch { coordinator?.onBlockActivityFinished() }

                BlockActivity.ACTION_BLOCK_HIDDEN ->
                    scope.launch { coordinator?.onBlockHidden() }

                BlockActivity.ACTION_USE_PASS ->
                    scope.launch { coordinator?.onUsePass() }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        container = (application as DaycapApplication).container
        serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!enterForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!container.permissionChecker.status().blockingReady) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (coordinator == null && !bootstrapped) {
            bootstrapped = true
            setupCoordinator()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        shutdownService()
        super.onDestroy()
    }

    private fun setupCoordinator() {
        val scope = serviceScope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            .also { serviceScope = it }
        imePackages = currentImePackages()

        val coordinator = BlockCoordinator(
            context = this,
            ruleRepository = container.ruleRepository,
            passRepository = container.passRepository,
            overlayIntervalRepository = container.overlayIntervalRepository,
            sessionTracker = container.sessionTracker,
            ruleEngine = container.ruleEngine,
            permissionChecker = container.permissionChecker,
            diagnostics = container.diagnostics,
            performHomeAction = this::performHomeAction,
            launchBlockActivity = this::launchBlockActivity,
            dismissBlockActivity = { sendBroadcast(BlockActivity.dismissIntent(this)) },
            launchBlockedApp = this::launchBlockedApp,
            scope = scope,
            onDayChanged = { day: LocalDate -> container.settingsStore.setLastKnownDay(day.toString()) },
            zoneId = { ZoneId.systemDefault() },
            clock = System::currentTimeMillis,
        )
        this.coordinator = coordinator

        val poller = ForegroundAppPoller(
            usageStatsManager = getSystemService(UsageStatsManager::class.java),
            ownPackage = packageName,
            isImePackage = { it in imePackages },
            onForeground = { pkg ->
                mainHandler.post {
                    val activeCoordinator = this.coordinator ?: return@post
                    val activeScope = serviceScope ?: return@post
                    if (serviceShutDown) return@post
                    activeScope.launch { activeCoordinator.onForeground(pkg) }
                }
            },
        )
        this.poller = poller
        registerScreenReceiver()
        registerBlockActionReceiver()
        scope.launch {
            try {
                bootstrap(coordinator, poller)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                container.diagnostics.addDegraded(REASON_BOOTSTRAP_FAILED)
            }
        }
    }

    private suspend fun bootstrap(coordinator: BlockCoordinator, poller: ForegroundAppPoller) {
        val profile = container.profileRepository.getOrCreateActiveProfile()
        profileId = profile.id
        val now = System.currentTimeMillis()
        val initialRules = container.ruleRepository.getActiveRules(profile.id)
        val initialSettings = container.settingsStore.settings.first()

        // Any overlay interval left open by a killed service process is closed at
        // zero duration before new intervals can be recorded.
        container.overlayIntervalRepository.closeStaleOpen(profile.id)
        container.sessionTracker.connect(profile.id, now)
        activeEnforcement = initialRules.any { it.hasActiveEnforcement }
        coordinator.start(profile.id, initialRules, initialSettings, now)
        refreshPermissionDiagnostics()
        container.diagnostics.removeDegraded(REASON_BOOTSTRAP_FAILED)

        if (!isInteractiveAndUnlocked()) {
            coordinator.onScreenOff(now)
        } else {
            updatePollingState()
            coordinator.onScreenUnlocked(now) {
                normalizeBootstrapPackage(container.usageStatsRepository.lastForegroundPackage(now))
            }
        }

        val scope = serviceScope ?: return
        scope.launch {
            container.ruleRepository.observeRules(profile.id)
                .distinctUntilChanged()
                .collect { rules ->
                    coordinator.updateRules(rules)
                    activeEnforcement = rules.any { it.hasActiveEnforcement }
                    updatePollingState()
                }
        }
        scope.launch {
            container.settingsStore.settings
                .distinctUntilChanged()
                .collect { settings -> coordinator.updateSettings(settings) }
        }
    }

    private fun isInteractiveAndUnlocked(): Boolean =
        container.permissionChecker.isInteractive() && !container.permissionChecker.isKeyguardLocked()

    private fun currentImePackages(): Set<String> {
        val imm = getSystemService(InputMethodManager::class.java) ?: return emptySet()
        return try {
            imm.enabledInputMethodList.map { it.packageName }.toSet()
        } catch (_: RuntimeException) {
            emptySet()
        }
    }

    private fun normalizeBootstrapPackage(rawPackage: String?): String? {
        if (rawPackage.isNullOrBlank()) return null
        if (rawPackage == packageName) return rawPackage
        if (rawPackage == ForegroundEventReducer.SYSTEM_UI_PACKAGE ||
            rawPackage == ForegroundEventReducer.ANDROID_PACKAGE
        ) {
            return null
        }
        if (rawPackage in imePackages) return null
        return rawPackage
    }

    private fun registerBlockActionReceiver() {
        if (blockActionReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BlockActivity.ACTION_BLOCK_FINISHED)
            addAction(BlockActivity.ACTION_BLOCK_HIDDEN)
            addAction(BlockActivity.ACTION_USE_PASS)
        }
        ContextCompat.registerReceiver(
            this,
            blockActionReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        blockActionReceiverRegistered = true
    }

    private fun registerScreenReceiver() {
        if (screenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        // USER_PRESENT is sent by SystemUI's app process on some OEM builds
        // (including Nothing OS), so a NOT_EXPORTED receiver never sees it.
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED,
        )
        screenReceiverRegistered = true
    }

    private fun onScreenOffBroadcast() {
        mainHandler.removeCallbacks(unlockRetry)
        poller?.stop()
        val coordinator = coordinator ?: return
        val scope = serviceScope ?: return
        scope.launch { coordinator.onScreenOff() }
    }

    private fun recheckForeground(retryIfLocked: Boolean = false) {
        if (!isInteractiveAndUnlocked()) {
            if (retryIfLocked && container.permissionChecker.isInteractive()) {
                mainHandler.removeCallbacks(unlockRetry)
                mainHandler.postDelayed(unlockRetry, UNLOCK_RETRY_MS)
            }
            return
        }
        mainHandler.removeCallbacks(unlockRetry)
        val coordinator = coordinator ?: return
        val scope = serviceScope ?: return
        imePackages = currentImePackages()
        refreshPermissionDiagnostics()
        updatePollingState()
        scope.launch {
            coordinator.onScreenUnlocked {
                normalizeBootstrapPackage(container.usageStatsRepository.lastForegroundPackage())
            }
        }
    }

    private fun updatePollingState() {
        val shouldPoll = activeEnforcement &&
            isInteractiveAndUnlocked() &&
            container.permissionChecker.hasUsageAccess()
        if (shouldPoll) poller?.start() else poller?.stop()
    }

    private fun refreshPermissionDiagnostics() {
        val permissions = container.permissionChecker.status()
        if (permissions.usageAccessGranted) {
            container.diagnostics.removeDegraded(REASON_USAGE_ACCESS_MISSING)
        } else {
            container.diagnostics.addDegraded(REASON_USAGE_ACCESS_MISSING)
        }
        if (permissions.overlayGranted) {
            container.diagnostics.removeDegraded(REASON_OVERLAY_MISSING)
        } else {
            container.diagnostics.addDegraded(REASON_OVERLAY_MISSING)
        }
    }

    private fun performHomeAction(): Boolean = try {
        val homeIntent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(homeIntent)
        true
    } catch (_: RuntimeException) {
        false
    }

    private fun launchBlockActivity(content: BlockContent): Boolean = try {
        startActivity(BlockActivity.createIntent(this, content))
        true
    } catch (_: RuntimeException) {
        false
    }

    private fun launchBlockedApp(packageName: String): Boolean = try {
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        startActivity(intent)
        true
    } catch (_: RuntimeException) {
        false
    }

    private fun shutdownService() {
        if (serviceShutDown) return
        serviceShutDown = true
        bootstrapped = false
        mainHandler.removeCallbacks(unlockRetry)
        poller?.destroy()
        poller = null
        if (screenReceiverRegistered) {
            try {
                unregisterReceiver(screenReceiver)
            } catch (_: IllegalArgumentException) {
                // Already unregistered.
            }
            screenReceiverRegistered = false
        }
        if (blockActionReceiverRegistered) {
            try {
                unregisterReceiver(blockActionReceiver)
            } catch (_: IllegalArgumentException) {
                // Already unregistered.
            }
            blockActionReceiverRegistered = false
        }
        val now = System.currentTimeMillis()
        coordinator?.destroy(now)
        coordinator = null
        val activeProfile = profileId
        if (activeProfile != null) {
            val repository = container.overlayIntervalRepository
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    repository.closeOpen(activeProfile, now)
                } catch (_: Throwable) {
                    // Best-effort; stale rows are closed safely on the next connect.
                }
            }
        }
        serviceScope?.cancel()
        serviceScope = null
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.monitor_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.monitor_channel_description)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        manager.createNotificationChannel(channel)
    }

    private fun enterForeground(): Boolean = try {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        true
    } catch (_: RuntimeException) {
        false
    }

    private fun buildNotification(): android.app.Notification {
        val openIntent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_daycap)
            .setContentTitle(getString(R.string.monitor_notification_title))
            .setContentText(getString(R.string.monitor_notification_text))
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "daycap_monitor"
        private const val NOTIFICATION_ID = 4101
        private const val UNLOCK_RETRY_MS = 300L
        private const val REASON_USAGE_ACCESS_MISSING =
            "Usage access is off, so Daycap can't see which app is open."
        private const val REASON_OVERLAY_MISSING =
            "Display over other apps is off, so Daycap can't show the block screen."
        private const val REASON_BOOTSTRAP_FAILED =
            "The blocking service couldn't start. Check permissions and reopen Daycap."

        fun start(context: Context) {
            val appContext = context.applicationContext
            try {
                ContextCompat.startForegroundService(
                    appContext,
                    Intent(appContext, DaycapMonitorService::class.java),
                )
            } catch (_: RuntimeException) {
                // Android can refuse a background FGS start; opening Daycap retries it.
            }
        }

        fun stop(context: Context) {
            val appContext = context.applicationContext
            try {
                appContext.stopService(Intent(appContext, DaycapMonitorService::class.java))
            } catch (_: RuntimeException) {
                // Already stopped.
            }
        }
    }
}
