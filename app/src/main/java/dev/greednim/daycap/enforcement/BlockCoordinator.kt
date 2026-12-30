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
 * Enforcement state machine owned by [DaycapMonitorService].
 *
 * Serializes foreground, rule/settings, timer, screen, and button events with
 * one mutex, evaluates the pure [RuleEngine], presents the full-screen
 * [BlockActivity] (normal or strict) or auto-returns Home, and arms a single
 * exact Handler timer for the next decision boundary.
 */
class BlockCoordinator(
    private val context: Context,
    private val ruleRepository: RuleRepository,
    private val passRepository: EmergencyPassRepository,
    private val overlayIntervalRepository: OverlayIntervalRepository,
    private val sessionTracker: SessionTracker,
    private val ruleEngine: RuleEngine,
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
    private var blockIntervalId: Long? = null
    private var blockActivityActive = false
    private var finishGracePackage: String? = null
    private var finishGraceUntilMs = 0L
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
        blockActivityActive = false
        lastKnownForegroundPackage = null
        diagnostics.serviceConnected(profileId)
        diagnostics.rulesCount(initialRules.size)
        ensureDayStateLocked(nowMs)
        if (initialSettings.isStrictArmed) {
            // Strict mode never allows a pass to survive.
            passRepository.clearActivePasses(profileId, nowMs)
        } else {
            clearDegradedReasons()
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
            passRepository.clearActivePasses(profile, nowMs)
        } else {
            clearDegradedReasons()
        }
        evaluateCurrentLocked(nowMs)
    }

    suspend fun onForeground(packageName: String, nowMs: Long = clock()) = mutex.withLock {
        if (destroyed || profileId == null) return@withLock
        if (isInFinishGraceLocked(packageName, nowMs)) {
            // Track the foreground but defer the block decision until the Home
            // transition settles; the grace timer re-evaluates shortly.
            lastKnownForegroundPackage = packageName
            diagnostics.foreground(packageName, nowMs)
            sessionTracker.onForeground(packageName, nowMs)
            return@withLock
        }
        if (screenOff) {
            if (!isInteractiveAndUnlocked()) return@withLock
            screenOff = false
            sessionTracker.onScreenOnOrUnlock(nowMs)
            ensureDayStateLocked(nowMs)
        }
        lastKnownForegroundPackage = packageName
        diagnostics.foreground(packageName, nowMs)
        sessionTracker.onForeground(packageName, nowMs)
        // Always evaluate, even when the foreground package is unchanged:
        // BlockActivity can finish and reveal the same blocked app again.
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

    /** The block screen went to the background (system Home/Recents), not finished. */
    suspend fun onBlockHidden(nowMs: Long = clock()) = mutex.withLock {
        if (destroyed) return@withLock
        blockActivityActive = false
        closeBlockIntervalLocked(nowMs)
        val hadBlock = blockedPackage != null || presentation != null || currentContent != null
        blockedPackage = null
        blockedDecision = null
        presentation = null
        currentContent = null
        if (hadBlock) diagnostics.blockCleared()
    }

    /** The block screen was dismissed via Go home or Back. */
    suspend fun onBlockActivityFinished(nowMs: Long = clock()) = mutex.withLock {
        if (destroyed) return@withLock
        val finishedPackage = blockedPackage
        blockActivityActive = false
        closeBlockIntervalLocked(nowMs)
        val hadBlock = blockedPackage != null || presentation != null || currentContent != null
        blockedPackage = null
        blockedDecision = null
        presentation = null
        currentContent = null
        if (hadBlock) diagnostics.blockCleared()
        sessionTracker.clearForeground(nowMs)
        if (finishedPackage != null) {
            finishGracePackage = finishedPackage
            finishGraceUntilMs = nowMs + FINISH_GRACE_MS
            armTimerLocked(finishGraceUntilMs, nowMs)
        }
    }

    suspend fun onUsePass(nowMs: Long = clock()) = mutex.withLock {
        if (destroyed || screenOff) return@withLock
        val profile = profileId ?: return@withLock
        val packageName = blockedPackage ?: return@withLock
        if (blockedDecision !is BlockDecision.BlockLimit) return@withLock
        if (settings.isStrictArmed) {
            evaluateLocked(packageName, nowMs)
            return@withLock
        }
        // grantPass returns null when today's pass for this app was already used;
        // re-evaluating either unblocks (pass active) or hides the exhausted button.
        passRepository.grantPass(profile, packageName, nowMs)
        clearBlockUiLocked(nowMs, resumeSession = true)
        launchBlockedApp(packageName)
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
        val packageName = sessionTracker.currentForegroundPackage()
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
            presentBlockActivityLocked(decision, content, BlockPresentation.NORMAL_BLOCK_ACTIVITY, nowMs)
            return
        }

        val blockedPkg = packageNameOf(decision)
        if (settings.strictAutoHome) {
            dismissBlockActivityLockedIfActive()
            sessionTracker.pauseForBlock(nowMs)
            blockedPackage = blockedPkg
            blockedDecision = decision
            currentContent = null
            presentation = BlockPresentation.STRICT_AUTO_HOME
            diagnostics.blockShown(blockedPkg, BlockPresentation.STRICT_AUTO_HOME)
            clearDegradedReasons()
            if (performHomeAction()) {
                sessionTracker.clearForeground(nowMs)
                lastKnownForegroundPackage = null
                diagnostics.removeDegraded(DEGRADED_AUTO_HOME_FAILED)
            } else {
                diagnostics.addDegraded(DEGRADED_AUTO_HOME_FAILED)
                presentBlockActivityLocked(
                    decision,
                    BlockContentFactory.create(context, decision, strict = true, passAvailable = false),
                    BlockPresentation.STRICT_BLOCK_ACTIVITY,
                    nowMs,
                )
            }
            return
        }

        presentBlockActivityLocked(
            decision,
            BlockContentFactory.create(context, decision, strict = true, passAvailable = false),
            BlockPresentation.STRICT_BLOCK_ACTIVITY,
            nowMs,
        )
    }

    private suspend fun presentBlockActivityLocked(
        decision: BlockDecision,
        content: BlockContent,
        presentation: BlockPresentation,
        nowMs: Long,
    ) {
        val profile = profileId ?: return
        val targetPackage = packageNameOf(decision)
        if (blockedPackage == targetPackage && blockActivityActive) {
            // Already presenting the block for this app; a foreground re-evaluation
            // must not relaunch/recreate the same screen.
            return
        }
        sessionTracker.pauseForBlock(nowMs)
        val launched = launchBlockActivity(content)
        if (!launched) {
            this.presentation = null
            diagnostics.addDegraded(DEGRADED_BLOCK_LAUNCH_FAILED)
            // Fallback: get the blocked app off screen rather than leaving it usable.
            if (performHomeAction()) {
                sessionTracker.clearForeground(nowMs)
                lastKnownForegroundPackage = null
                clearBlockUiLocked(nowMs, resumeSession = false)
            }
            return
        }
        blockActivityActive = true
        blockedPackage = targetPackage
        blockedDecision = decision
        currentContent = content
        this.presentation = presentation
        if (blockIntervalId == null) {
            blockIntervalId = overlayIntervalRepository.start(profile, targetPackage, nowMs)
            diagnostics.overlayStarted(targetPackage, nowMs)
        }
        diagnostics.blockShown(targetPackage, presentation)
        clearDegradedReasons()
    }

    private fun packageNameOf(decision: BlockDecision): String = when (decision) {
        is BlockDecision.BlockLimit -> decision.packageName
        is BlockDecision.BlockSchedule -> decision.packageName
        BlockDecision.Allow -> error("Allow has no block package")
    }

    private suspend fun closeBlockIntervalLocked(nowMs: Long) {
        val intervalId = blockIntervalId ?: return
        blockIntervalId = null
        overlayIntervalRepository.close(intervalId, nowMs)
        diagnostics.overlayClosed()
    }

    private suspend fun clearBlockUiLocked(nowMs: Long, resumeSession: Boolean) {
        val hadBlock = blockedPackage != null ||
            blockActivityActive ||
            presentation != null ||
            currentContent != null
        closeBlockIntervalLocked(nowMs)
        dismissBlockActivityLockedIfActive()
        if (hadBlock) {
            if (resumeSession) sessionTracker.resumeAfterBlock(nowMs)
            diagnostics.blockCleared()
        }
        blockedPackage = null
        blockedDecision = null
        presentation = null
        currentContent = null
    }

    private fun dismissBlockActivityLockedIfActive() {
        if (!blockActivityActive) return
        blockActivityActive = false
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

    private fun clearDegradedReasons() {
        diagnostics.removeDegraded(DEGRADED_BLOCK_LAUNCH_FAILED)
        diagnostics.removeDegraded(DEGRADED_AUTO_HOME_FAILED)
    }

    /** Synchronous cleanup from service unbind/destroy; call on the main thread. */
    fun destroy(nowMs: Long = clock()) {
        if (destroyed) return
        destroyed = true
        handler.removeCallbacksAndMessages(null)
        timerGeneration += 1
        blockIntervalId = null
        dismissBlockActivityLockedIfActive()
        blockedPackage = null
        blockedDecision = null
        presentation = null
        currentContent = null
        lastKnownForegroundPackage = null
        diagnostics.overlayClosed()
        diagnostics.serviceDisconnected()
    }

    private fun isInFinishGraceLocked(packageName: String, nowMs: Long): Boolean {
        if (nowMs >= finishGraceUntilMs) {
            if (finishGracePackage != null) {
                finishGracePackage = null
                finishGraceUntilMs = 0L
            }
            return false
        }
        return packageName == finishGracePackage
    }

    private fun isInteractiveAndUnlocked(): Boolean =
        permissionChecker.isInteractive() && !permissionChecker.isKeyguardLocked()

    companion object {
        private const val FINISH_GRACE_MS = 1_000L
        const val DEGRADED_BLOCK_LAUNCH_FAILED =
            "The block screen couldn't open, so Daycap sent the app Home instead."
        const val DEGRADED_AUTO_HOME_FAILED =
            "Auto-return Home failed; showing the full-screen block instead."
    }
}
