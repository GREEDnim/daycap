package dev.greednim.daycap.enforcement

import android.content.Context
import android.os.Handler
import android.os.Looper
import dev.greednim.daycap.data.prefs.DaycapSettings
import dev.greednim.daycap.data.repository.EmergencyPassRepository
import dev.greednim.daycap.data.repository.OverlayIntervalRepository
import dev.greednim.daycap.data.repository.RuleRepository
import dev.greednim.daycap.data.usage.SessionTracker
import dev.greednim.daycap.domain.BoundaryInput
import dev.greednim.daycap.domain.BoundaryScheduler
import dev.greednim.daycap.domain.EvaluationInput
import dev.greednim.daycap.domain.RuleEngine
import dev.greednim.daycap.domain.TimeMath
import dev.greednim.daycap.domain.UsageBaseline
import dev.greednim.daycap.domain.model.BlockDecision
import dev.greednim.daycap.domain.model.BlockPresentation
import dev.greednim.daycap.domain.model.EmergencyPass
import dev.greednim.daycap.domain.model.Rule
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Enforcement state machine owned by [DaycapAccessibilityService].
 *
 * Serializes foreground, rule/settings, timer, screen, and button events with
 * one mutex, evaluates the pure [RuleEngine], presents either the normal
 * accessibility overlay or strict BlockActivity/auto-Home, and arms a single
 * exact Handler timer for the next decision boundary.
 */
class BlockCoordinator(
    private val context: Context,
    private val ruleRepository: RuleRepository,
    private val passRepository: EmergencyPassRepository,
    private val overlayIntervalRepository: OverlayIntervalRepository,
    private val sessionTracker: SessionTracker,
    private val ruleEngine: RuleEngine,
    private val overlayController: OverlayController,
    private val permissionChecker: PermissionChecker,
    private val diagnostics: Diagnostics,
    private val performHomeAction: () -> Boolean,
    private val launchBlockActivity: (BlockContent) -> Boolean,
    private val dismissBlockActivity: () -> Unit,
    private val launchBlockedApp: (String) -> Boolean = { false },
    private val scope: CoroutineScope,
    private val onDayChanged: suspend (LocalDate) -> Unit = {},
    private val zoneId: () -> ZoneId = ZoneId::systemDefault,
    private val clock: () -> Long = System::currentTimeMillis,
    private val handler: Handler = Handler(Looper.getMainLooper()),
) {
    private val mutex = Mutex()

    private var profileId: String? = null
    private var rules: List<Rule> = emptyList()
    private var settings = DaycapSettings()
    private var lastHandledDay: LocalDate? = null

    private var blockedPackage: String? = null
    private var blockedDecision: BlockDecision? = null
    private var presentation: BlockPresentation? = null
    private var currentContent: BlockContent? = null
    private var overlayIntervalId: Long? = null
    private var strictActivityActive = false
    private var overlayPinned = false
    private var screenOff = false
    private var lastKnownForegroundPackage: String? = null
    private var destroyed = false

    private var timerGeneration = 0

    fun isBlockActive(): Boolean = blockedPackage != null

    suspend fun start(
        profileId: String,
        initialRules: List<Rule>,
        initialSettings: DaycapSettings,
        nowMs: Long = clock(),
    ) = mutex.withLock {
        if (destroyed) return@withLock
        this.profileId = profileId
        this.rules = initialRules
        this.settings = initialSettings
        this.lastHandledDay = null
        screenOff = false
        overlayPinned = false
        lastKnownForegroundPackage = null
        diagnostics.serviceConnected(profileId)
        diagnostics.rulesCount(initialRules.size)
        ensureDayStateLocked(nowMs)
        if (initialSettings.isStrictArmed) {
            // Strict mode never allows a pass to survive.
            passRepository.clearActivePasses(profileId, nowMs)
        } else {
            clearStrictDegradedReasons()
        }
    }

    suspend fun updateRules(newRules: List<Rule>, nowMs: Long = clock()) = mutex.withLock {
        if (destroyed || newRules == rules) return@withLock
        rules = newRules
        diagnostics.rulesCount(newRules.size)
        if (profileId != null) evaluateCurrentLocked(nowMs)
    }

    suspend fun updateSettings(newSettings: DaycapSettings, nowMs: Long = clock()) = mutex.withLock {
        if (destroyed || newSettings == settings) return@withLock
        val profile = profileId
        settings = newSettings
        if (profile == null) return@withLock
        if (newSettings.isStrictArmed) {
            // Enabling strict mode clears any active pass; harmless on repeat updates.
            passRepository.clearActivePasses(profile, nowMs)
        } else {
            clearStrictDegradedReasons()
        }
        evaluateCurrentLocked(nowMs)
    }

    suspend fun onForeground(packageName: String, nowMs: Long = clock()) = mutex.withLock {
        if (destroyed || profileId == null) return@withLock
        if (screenOff) {
            // A window event can only reach us while interactive and unlocked,
            // so self-heal if USER_PRESENT was missed or raced with keyguard.
            if (!isInteractiveAndUnlocked()) return@withLock
            screenOff = false
            sessionTracker.onScreenOnOrUnlock(nowMs)
            ensureDayStateLocked(nowMs)
        }
        lastKnownForegroundPackage = packageName
        diagnostics.foreground(packageName, nowMs)
        sessionTracker.onForeground(packageName, nowMs)
        // Always evaluate, even when the foreground package is unchanged:
        // strict BlockActivity can finish and reveal the same blocked app again.
        evaluateLocked(packageName, nowMs)
    }

    suspend fun onScreenOff(nowMs: Long = clock()) = mutex.withLock {
        if (destroyed || screenOff) return@withLock
        screenOff = true
        cancelTimerLocked()
        sessionTracker.onScreenOff(nowMs)
        clearBlockUiLocked(nowMs, resumeSession = false)
    }

    suspend fun onScreenUnlocked(
        nowMs: Long = clock(),
        lastForegroundProvider: suspend () -> String?,
    ) = mutex.withLock {
        if (destroyed || profileId == null) return@withLock
        screenOff = false
        sessionTracker.onScreenOnOrUnlock(nowMs)
        ensureDayStateLocked(nowMs)
        // UsageStats may not emit a fresh ACTIVITY_RESUMED when unlocking back
        // into the already-top activity, so fall back to the last foreground
        // app observed by accessibility events before lock.
        val packageName = lastForegroundProvider() ?: lastKnownForegroundPackage
        if (packageName != null) {
            lastKnownForegroundPackage = packageName
            sessionTracker.onForeground(packageName, nowMs)
            diagnostics.foreground(packageName, nowMs)
            evaluateLocked(packageName, nowMs)
        } else {
            scheduleMidnightOnlyLocked(nowMs)
        }
    }

    suspend fun onGoHome(nowMs: Long = clock()) = mutex.withLock {
        if (destroyed) return@withLock
        cancelTimerLocked()
        clearBlockUiLocked(nowMs, resumeSession = false)
        if (performHomeAction()) {
            sessionTracker.clearForeground(nowMs)
            lastKnownForegroundPackage = null
        } else {
            // Home failed; make sure the blocked app is covered again.
            evaluateCurrentLocked(nowMs)
        }
    }

    suspend fun onUsePass(nowMs: Long = clock()) = mutex.withLock {
        if (destroyed || screenOff) return@withLock
        val profile = profileId ?: return@withLock
        val packageName = blockedPackage ?: return@withLock
        if (blockedDecision !is BlockDecision.BlockLimit) return@withLock
        if (settings.isStrictArmed || !overlayController.isShowing) {
            evaluateLocked(packageName, nowMs)
            return@withLock
        }
        // grantPass returns null when today's pass for this app was already used;
        // re-evaluating either unblocks (pass active) or hides the exhausted button.
        passRepository.grantPass(profile, packageName, nowMs)
        val wasPinned = overlayPinned
        clearBlockUiLocked(nowMs, resumeSession = false)
        if (wasPinned) {
            // The block screen sent the app Home; bring it back for the pass.
            launchBlockedApp(packageName)
        } else {
            evaluateLocked(packageName, nowMs)
        }
    }

    private suspend fun onBoundary(generation: Int, nowMs: Long = clock()) {
        mutex.withLock {
            if (destroyed || screenOff || generation != timerGeneration) return@withLock
            evaluateCurrentLocked(nowMs)
        }
    }

    private suspend fun evaluateCurrentLocked(nowMs: Long) {
        if (destroyed || screenOff || profileId == null) return
        ensureDayStateLocked(nowMs)
        val packageName = if (overlayPinned && blockedPackage != null) {
            blockedPackage
        } else {
            sessionTracker.currentForegroundPackage()
        }
        if (packageName == null) {
            clearBlockUiLocked(nowMs, resumeSession = false)
            scheduleMidnightOnlyLocked(nowMs)
            return
        }
        sessionTracker.ensureCurrentDay(nowMs)
        evaluateLocked(packageName, nowMs)
    }

    private suspend fun evaluateLocked(packageName: String, nowMs: Long) {
        val profile = profileId ?: return
        if (destroyed) return
        ensureDayStateLocked(nowMs)
        val rule = rules.firstOrNull {
            it.packageName == packageName && it.enabled && it.deletedAtEpochMs == null
        }
        val rawUsageMs = sessionTracker.usageForPackage(packageName, nowMs)
        val usageMs = if (rule != null) {
            UsageBaseline.countedUsageMs(rule, rawUsageMs, nowMs, zoneId())
        } else {
            rawUsageMs
        }
        val pass = if (rule != null) passRepository.activePass(profile, packageName, nowMs) else null
        val decision = ruleEngine.evaluate(
            EvaluationInput(
                packageName = packageName,
                nowEpochMs = nowMs,
                zoneId = zoneId(),
                rules = rules,
                todayUsageMs = rawUsageMs,
                activePass = pass,
            ),
        )
        diagnostics.decision(decision, packageName, nowMs)

        if (decision is BlockDecision.Allow) {
            if (overlayPinned && overlayController.isShowing && packageName != blockedPackage) {
                // The blocked app was minimized to Home, so foreground events
                // now come from the launcher/other apps. Keep the block screen
                // pinned until the user dismisses it or the block expires.
                sessionTracker.pauseForBlock(nowMs)
                val pinned = blockedPackage
                if (pinned != null) {
                    val pinnedRule = rules.firstOrNull {
                        it.packageName == pinned && it.enabled && it.deletedAtEpochMs == null
                    }
                    val pinnedRawUsage = sessionTracker.usageForPackage(pinned, nowMs)
                    val pinnedUsage = if (pinnedRule != null) {
                        UsageBaseline.countedUsageMs(pinnedRule, pinnedRawUsage, nowMs, zoneId())
                    } else {
                        pinnedRawUsage
                    }
                    val pinnedPass = if (pinnedRule != null) {
                        passRepository.activePass(profile, pinned, nowMs)
                    } else {
                        null
                    }
                    scheduleNextBoundaryLocked(pinned, pinnedRule, pinnedUsage, pinnedPass, nowMs)
                } else {
                    scheduleMidnightOnlyLocked(nowMs)
                }
                return
            }
            clearBlockUiLocked(nowMs, resumeSession = true)
        } else {
            val today = TimeMath.localDateAt(nowMs, zoneId())
            val passAvailable = decision is BlockDecision.BlockLimit &&
                !settings.isStrictArmed &&
                passRepository.passesForDay(profile, today).isEmpty()
            presentBlockLocked(decision, passAvailable, nowMs)
        }
        scheduleNextBoundaryLocked(packageName, rule, usageMs, pass, nowMs)
    }

    private suspend fun presentBlockLocked(
        decision: BlockDecision,
        passAvailable: Boolean,
        nowMs: Long,
    ) {
        if (!settings.isStrictArmed) {
            val content = BlockContentFactory.create(
                context = context,
                decision = decision,
                strict = false,
                passAvailable = passAvailable,
            )
            showNormalOverlayLocked(decision, content, nowMs)
            return
        }

        val blockedPkg = packageNameOf(decision)
        if (settings.strictAutoHome) {
            dismissStrictActivityLockedIfActive()
            hideOverlayLocked(nowMs)
            sessionTracker.pauseForBlock(nowMs)
            blockedPackage = blockedPkg
            blockedDecision = decision
            currentContent = null
            presentation = BlockPresentation.STRICT_AUTO_HOME
            diagnostics.blockShown(blockedPkg, BlockPresentation.STRICT_AUTO_HOME)
            diagnostics.removeDegraded(DEGRADED_STRICT_OVERLAY_MISSING)
            diagnostics.removeDegraded(DEGRADED_STRICT_LAUNCH_FAILED)
            if (performHomeAction()) {
                sessionTracker.clearForeground(nowMs)
                lastKnownForegroundPackage = null
                diagnostics.removeDegraded(DEGRADED_AUTO_HOME_FAILED)
            } else {
                diagnostics.addDegraded(DEGRADED_AUTO_HOME_FAILED)
                showStrictOverlayFallbackLocked(decision, nowMs)
            }
            return
        }

        val content = BlockContentFactory.create(
            context = context,
            decision = decision,
            strict = true,
            passAvailable = false,
        )
        hideOverlayLocked(nowMs)
        sessionTracker.pauseForBlock(nowMs)
        blockedPackage = blockedPkg
        blockedDecision = decision
        val overlayPermissionGranted = permissionChecker.status().overlayGranted
        if (overlayPermissionGranted && launchBlockActivity(content)) {
            strictActivityActive = true
            currentContent = content
            presentation = BlockPresentation.STRICT_BLOCK_ACTIVITY
            diagnostics.blockShown(blockedPkg, BlockPresentation.STRICT_BLOCK_ACTIVITY)
            clearStrictDegradedReasons()
            return
        }

        if (!overlayPermissionGranted) {
            diagnostics.addDegraded(DEGRADED_STRICT_OVERLAY_MISSING)
        } else {
            diagnostics.addDegraded(DEGRADED_STRICT_LAUNCH_FAILED)
        }
        showStrictOverlayFallbackLocked(decision, nowMs)
    }

    private suspend fun showNormalOverlayLocked(
        decision: BlockDecision,
        content: BlockContent,
        nowMs: Long,
    ) {
        dismissStrictActivityLockedIfActive()
        val targetPackage = packageNameOf(decision)
        val switchedBlockedApp = blockedPackage != null && blockedPackage != targetPackage
        sessionTracker.pauseForBlock(nowMs)
        val shown = addOrUpdateOverlayLocked(decision, content, nowMs)
        if (shown) {
            presentation = BlockPresentation.OVERLAY
            diagnostics.blockShown(targetPackage, BlockPresentation.OVERLAY)
            diagnostics.removeDegraded(DEGRADED_OVERLAY_SHOW_FAILED)
            clearStrictDegradedReasons()
            if (!overlayPinned || switchedBlockedApp) {
                // Send the blocked app Home so it stops playing in the
                // background; the overlay stays pinned above Home.
                overlayPinned = performHomeAction()
            }
        } else {
            presentation = null
            diagnostics.addDegraded(DEGRADED_OVERLAY_SHOW_FAILED)
            if (performHomeAction()) {
                sessionTracker.clearForeground(nowMs)
                lastKnownForegroundPackage = null
                clearBlockUiLocked(nowMs, resumeSession = false)
            }
        }
    }

    private suspend fun showStrictOverlayFallbackLocked(decision: BlockDecision, nowMs: Long) {
        dismissStrictActivityLockedIfActive()
        val content = BlockContentFactory.create(
            context = context,
            decision = decision,
            strict = true,
            passAvailable = false,
        )
        sessionTracker.pauseForBlock(nowMs)
        val shown = addOrUpdateOverlayLocked(decision, content, nowMs)
        if (shown) {
            presentation = BlockPresentation.STRICT_OVERLAY_FALLBACK
            diagnostics.blockShown(packageNameOf(decision), BlockPresentation.STRICT_OVERLAY_FALLBACK)
            if (!overlayPinned) {
                overlayPinned = performHomeAction()
            }
        } else {
            presentation = null
            diagnostics.addDegraded(DEGRADED_OVERLAY_SHOW_FAILED)
            if (performHomeAction()) {
                sessionTracker.clearForeground(nowMs)
                lastKnownForegroundPackage = null
                clearBlockUiLocked(nowMs, resumeSession = false)
            }
        }
    }

    private suspend fun addOrUpdateOverlayLocked(
        decision: BlockDecision,
        content: BlockContent,
        nowMs: Long,
    ): Boolean {
        val profile = profileId ?: return false
        val packageName = packageNameOf(decision)
        val samePackage = blockedPackage == packageName
        if (!samePackage) {
            hideOverlayLocked(nowMs)
        } else if (overlayController.isShowing) {
            if (overlayController.show(content)) {
                blockedDecision = decision
                currentContent = content
                return true
            }
            hideOverlayLocked(nowMs)
        }

        if (!overlayController.show(content)) return false
        blockedPackage = packageName
        blockedDecision = decision
        currentContent = content
        if (overlayIntervalId == null) {
            overlayIntervalId = overlayIntervalRepository.start(profile, packageName, nowMs)
            diagnostics.overlayStarted(packageName, nowMs)
        }
        return true
    }

    private fun packageNameOf(decision: BlockDecision): String = when (decision) {
        is BlockDecision.BlockLimit -> decision.packageName
        is BlockDecision.BlockSchedule -> decision.packageName
        BlockDecision.Allow -> error("Allow has no block package")
    }

    private suspend fun hideOverlayLocked(nowMs: Long) {
        val intervalId = overlayIntervalId
        val wasShowing = overlayController.isShowing
        overlayController.remove()
        if (intervalId != null) {
            overlayIntervalId = null
            overlayIntervalRepository.close(intervalId, nowMs)
            diagnostics.overlayClosed()
        } else if (wasShowing) {
            diagnostics.overlayClosed()
        }
    }

    private suspend fun clearBlockUiLocked(nowMs: Long, resumeSession: Boolean) {
        val hadBlock = blockedPackage != null ||
            overlayController.isShowing ||
            strictActivityActive ||
            presentation != null ||
            currentContent != null
        hideOverlayLocked(nowMs)
        dismissStrictActivityLockedIfActive()
        if (hadBlock) {
            if (resumeSession) sessionTracker.resumeAfterBlock(nowMs)
            diagnostics.blockCleared()
        }
        blockedPackage = null
        blockedDecision = null
        presentation = null
        currentContent = null
        overlayPinned = false
    }

    private fun dismissStrictActivityLockedIfActive() {
        if (!strictActivityActive) return
        strictActivityActive = false
        dismissBlockActivity()
    }

    private suspend fun ensureDayStateLocked(nowMs: Long) {
        val profile = profileId ?: return
        val today = TimeMath.localDateAt(nowMs, zoneId())
        if (lastHandledDay == today) return
        lastHandledDay = today
        ruleRepository.ensureDailySnapshots(profile, today, nowMs)
        passRepository.deleteBeforeDay(profile, today)
        onDayChanged(today)
    }

    private suspend fun scheduleNextBoundaryLocked(
        packageName: String,
        rule: Rule?,
        usageMs: Long,
        pass: EmergencyPass?,
        nowMs: Long,
    ) {
        if (screenOff || destroyed) {
            cancelTimerLocked()
            return
        }
        val boundary = BoundaryScheduler.nextBoundaryEpochMs(
            BoundaryInput(
                packageName = packageName,
                nowEpochMs = nowMs,
                zoneId = zoneId(),
                rule = rule,
                todayUsageMs = usageMs,
                activePass = pass,
            ),
        )
        armTimerLocked(boundary, nowMs)
    }

    private fun scheduleMidnightOnlyLocked(nowMs: Long) {
        if (screenOff || destroyed) return
        armTimerLocked(TimeMath.nextMidnightEpochMs(nowMs, zoneId()), nowMs)
    }

    private fun armTimerLocked(atMs: Long, nowMs: Long) {
        handler.removeCallbacksAndMessages(null)
        timerGeneration += 1
        val generation = timerGeneration
        diagnostics.nextBoundary(atMs)
        val delayMs = (atMs - nowMs).coerceAtLeast(0L)
        handler.postDelayed(
            {
                if (generation == timerGeneration) {
                    scope.launch { onBoundary(generation) }
                }
            },
            delayMs,
        )
    }

    private fun cancelTimerLocked() {
        handler.removeCallbacksAndMessages(null)
        timerGeneration += 1
        diagnostics.nextBoundary(null)
    }

    private fun clearStrictDegradedReasons() {
        diagnostics.removeDegraded(DEGRADED_STRICT_OVERLAY_MISSING)
        diagnostics.removeDegraded(DEGRADED_STRICT_LAUNCH_FAILED)
        diagnostics.removeDegraded(DEGRADED_AUTO_HOME_FAILED)
    }

    /** Synchronous cleanup from service unbind/destroy; call on the main thread. */
    fun destroy(nowMs: Long = clock()) {
        if (destroyed) return
        destroyed = true
        handler.removeCallbacksAndMessages(null)
        timerGeneration += 1
        overlayController.remove()
        overlayIntervalId = null
        dismissStrictActivityLockedIfActive()
        blockedPackage = null
        blockedDecision = null
        presentation = null
        currentContent = null
        overlayPinned = false
        lastKnownForegroundPackage = null
        diagnostics.overlayClosed()
        diagnostics.serviceDisconnected()
    }

    private fun isInteractiveAndUnlocked(): Boolean =
        permissionChecker.isInteractive() && !permissionChecker.isKeyguardLocked()

    companion object {
        const val DEGRADED_STRICT_OVERLAY_MISSING =
            "Strict mode fell back to the standard block screen because Display over other apps is off."
        const val DEGRADED_STRICT_LAUNCH_FAILED =
            "Strict mode couldn't open its full-screen block; using the standard block screen."
        const val DEGRADED_OVERLAY_SHOW_FAILED =
            "The block screen couldn't be shown, so Daycap sent the app Home instead."
        const val DEGRADED_AUTO_HOME_FAILED =
            "Auto-return Home failed; showing the block screen instead."
    }
}
