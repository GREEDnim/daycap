package dev.greednim.daycap.enforcement

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import dev.greednim.daycap.AppContainer
import dev.greednim.daycap.DaycapApplication
import dev.greednim.daycap.MainActivity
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
 * System-bound, event-driven foreground detector.
 *
 * Receives TYPE_WINDOW_STATE_CHANGED only, reads just package/class names,
 * and delegates all policy/UI work to [BlockCoordinator]. Screen on/off/unlock
 * is observed with a dynamically registered receiver; there is no polling
 * loop, foreground service, or boot receiver.
 */
class DaycapAccessibilityService : AccessibilityService() {
    private lateinit var container: AppContainer
    private var coordinator: BlockCoordinator? = null
    private var serviceScope: CoroutineScope? = null
    private var profileId: String? = null
    private var screenReceiverRegistered = false
    private var bootstrapped = false
    private var serviceShutDown = false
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

    override fun onCreate() {
        super.onCreate()
        container = (application as DaycapApplication).container
        serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (coordinator != null || bootstrapped) return
        serviceShutDown = false
        bootstrapped = true
        val scope = serviceScope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            .also { serviceScope = it }

        val overlayController = OverlayController(
            service = this,
            onGoHome = { scope.launch { coordinator?.onGoHome() } },
            onUsePass = { scope.launch { coordinator?.onUsePass() } },
        )
        val coordinator = BlockCoordinator(
            context = this,
            ruleRepository = container.ruleRepository,
            passRepository = container.passRepository,
            overlayIntervalRepository = container.overlayIntervalRepository,
            sessionTracker = container.sessionTracker,
            ruleEngine = container.ruleEngine,
            overlayController = overlayController,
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
        registerScreenReceiver()
        scope.launch {
            try {
                bootstrap(coordinator)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                container.diagnostics.addDegraded(REASON_BOOTSTRAP_FAILED)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val coordinator = coordinator ?: return
        val scope = serviceScope ?: return
        val eventPackage = event.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return
        if (!isInteractiveAndUnlocked()) return
        if (isIgnoredAccessibilityEvent(eventPackage, event.className?.toString())) return
        scope.launch { coordinator.onForeground(eventPackage) }
    }

    override fun onInterrupt() {
        // No ongoing feedback to interrupt; service state is event-driven.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        shutdownService()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        shutdownService()
        super.onDestroy()
    }

    private suspend fun bootstrap(coordinator: BlockCoordinator) {
        val profile = container.profileRepository.getOrCreateActiveProfile()
        profileId = profile.id
        val now = System.currentTimeMillis()
        val initialRules = container.ruleRepository.getActiveRules(profile.id)
        val initialSettings = container.settingsStore.settings.first()

        // Any overlay interval left open by a killed service process is closed at
        // zero duration before new intervals can be recorded.
        container.overlayIntervalRepository.closeStaleOpen(profile.id)
        container.sessionTracker.connect(profile.id, now)
        coordinator.start(profile.id, initialRules, initialSettings, now)
        refreshUsageAccessDiagnostics()
        container.diagnostics.removeDegraded(REASON_BOOTSTRAP_FAILED)

        if (!isInteractiveAndUnlocked()) {
            coordinator.onScreenOff(now)
        } else {
            coordinator.onScreenUnlocked(now) {
                normalizeBootstrapPackage(container.usageStatsRepository.lastForegroundPackage(now))
            }
        }

        val scope = serviceScope ?: return
        scope.launch {
            container.ruleRepository.observeRules(profile.id)
                .distinctUntilChanged()
                .collect { rules -> coordinator.updateRules(rules) }
        }
        scope.launch {
            container.settingsStore.settings
                .distinctUntilChanged()
                .collect { settings -> coordinator.updateSettings(settings) }
        }
    }

    private fun isInteractiveAndUnlocked(): Boolean =
        container.permissionChecker.isInteractive() && !container.permissionChecker.isKeyguardLocked()

    private fun isIgnoredAccessibilityEvent(packageName: String, className: String?): Boolean {
        if (packageName == this.packageName) {
            // MainActivity is a real foreground app switch; the accessibility
            // overlay and strict BlockActivity windows must not reset a block.
            val isMainActivity = className?.endsWith(MainActivity::class.java.simpleName) == true
            return !isMainActivity
        }
        if (packageName == SYSTEM_UI_PACKAGE || packageName == ANDROID_PACKAGE) return true
        return isImePackage(packageName)
    }

    private fun normalizeBootstrapPackage(rawPackage: String?): String? {
        if (rawPackage.isNullOrBlank()) return null
        if (rawPackage == packageName) return rawPackage
        if (rawPackage == SYSTEM_UI_PACKAGE || rawPackage == ANDROID_PACKAGE) return null
        if (isImePackage(rawPackage)) return null
        return rawPackage
    }

    private fun isImePackage(packageName: String): Boolean {
        val imm = getSystemService(InputMethodManager::class.java) ?: return false
        return try {
            imm.enabledInputMethodList.any { it.packageName == packageName }
        } catch (_: RuntimeException) {
            false
        }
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
        // These are protected system actions and cannot be spoofed by apps.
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
        refreshUsageAccessDiagnostics()
        scope.launch {
            coordinator.onScreenUnlocked {
                normalizeBootstrapPackage(container.usageStatsRepository.lastForegroundPackage())
            }
        }
    }

    private fun refreshUsageAccessDiagnostics() {
        if (container.permissionChecker.hasUsageAccess()) {
            container.diagnostics.removeDegraded(REASON_USAGE_ACCESS_MISSING)
        } else {
            container.diagnostics.addDegraded(REASON_USAGE_ACCESS_MISSING)
        }
    }

    private fun performHomeAction(): Boolean {
        val performed = try {
            performGlobalAction(GLOBAL_ACTION_HOME)
        } catch (_: RuntimeException) {
            false
        }
        if (performed) return true
        return try {
            val homeIntent = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(homeIntent)
            true
        } catch (_: RuntimeException) {
            false
        }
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
        if (screenReceiverRegistered) {
            try {
                unregisterReceiver(screenReceiver)
            } catch (_: IllegalArgumentException) {
                // Already unregistered.
            }
            screenReceiverRegistered = false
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
    }

    private companion object {
        const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        const val ANDROID_PACKAGE = "android"
        const val REASON_USAGE_ACCESS_MISSING =
            "Usage access is off, so daily limits may be inaccurate."
        const val REASON_BOOTSTRAP_FAILED =
            "The blocking service couldn't start. Check permissions and reopen Daycap."
        const val UNLOCK_RETRY_MS = 300L
    }
}
