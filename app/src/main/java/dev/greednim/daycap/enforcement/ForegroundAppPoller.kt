package dev.greednim.daycap.enforcement

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.os.Handler
import android.os.HandlerThread

internal enum class ForegroundEventKind {
    RESUMED,
    OTHER,
}

internal data class ForegroundEvent(
    val kind: ForegroundEventKind,
    val packageName: String?,
    val className: String?,
)

/**
 * Pure foreground-package state machine fed by recent UsageStats events.
 * Keeps the last accepted package when an event is for our own overlay/block
 * activity, System UI, an IME, or a pause/background event.
 */
internal class ForegroundEventReducer(
    private val ownPackage: String,
    private val isImePackage: (String) -> Boolean,
) {
    private var current: String? = null

    fun current(): String? = current

    /**
     * Returns the accepted foreground package when this is a new resume event,
     * including when the same package resumes again (returning to an app that
     * was just sent Home). Pause/background/ignored events return null.
     */
    fun reduce(event: ForegroundEvent): String? {
        if (event.kind != ForegroundEventKind.RESUMED) return null
        val pkg = event.packageName?.takeIf { it.isNotBlank() } ?: return null
        if (pkg == SYSTEM_UI_PACKAGE || pkg == ANDROID_PACKAGE) return null
        if (pkg == ownPackage && event.className?.endsWith("MainActivity") != true) return null
        if (isImePackage(pkg)) return null
        current = pkg
        return pkg
    }

    companion object {
        const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        const val ANDROID_PACKAGE = "android"
    }
}

/**
 * Polls UsageStats once per second while the screen is interactive and
 * unlocked. A small rolling lookback absorbs the UsageStats event write lag;
 * only foreground changes are delivered to [onForeground].
 */
class ForegroundAppPoller(
    private val usageStatsManager: UsageStatsManager?,
    ownPackage: String,
    private val isImePackage: (String) -> Boolean,
    private val onForeground: (String) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
    private val intervalMs: Long = DEFAULT_INTERVAL_MS,
) {
    private val reducer = ForegroundEventReducer(ownPackage, isImePackage)
    private val thread = HandlerThread("daycap-foreground-poller").apply { start() }
    private val handler = Handler(thread.looper)

    @Volatile
    private var polling = false

    private var lastEventKey: String? = null
    private var initialPollDone = false

    private val tick = object : Runnable {
        override fun run() {
            if (!polling) return
            pollOnce()
            if (polling) handler.postDelayed(this, intervalMs)
        }
    }

    fun start() {
        if (polling) return
        polling = true
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    fun stop() {
        polling = false
        handler.removeCallbacks(tick)
    }

    fun destroy() {
        stop()
        thread.quitSafely()
    }

    private fun pollOnce() {
        val manager = usageStatsManager ?: return
        val now = clock()
        val lookbackMs = lookbackMs(initialPollDone)
        initialPollDone = true
        val start = (now - lookbackMs).coerceAtLeast(0L)
        val events = try {
            manager.queryEvents(start, now)
        } catch (_: RuntimeException) {
            return
        } ?: return

        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType != UsageEvents.Event.ACTIVITY_RESUMED) continue
            // ACTIVITY_RESUMED and the legacy MOVE_TO_FOREGROUND share the same value.
            val accepted = reducer.reduce(
                ForegroundEvent(
                    kind = ForegroundEventKind.RESUMED,
                    packageName = event.packageName?.toString(),
                    className = event.className?.toString(),
                ),
            ) ?: continue

            // Reopening an app after Home produces a new resume event with the
            // same package name; dispatch on distinct events, not just on
            // package changes, so the block always re-applies.
            val key = "${event.timeStamp}:${event.packageName}:${event.className}"
            if (key != lastEventKey) {
                lastEventKey = key
                onForeground(accepted)
            }
        }
    }

    companion object {
        const val DEFAULT_INTERVAL_MS = 1_000L
        const val LOOKBACK_MS = 5_000L

        // The first poll catches up on the already-open app in case the service
        // bootstrapped slowly or the phone restarted with that app in front.
        const val INITIAL_LOOKBACK_MS = 12 * 60 * 60_000L

        internal fun lookbackMs(initialPollDone: Boolean): Long =
            if (initialPollDone) LOOKBACK_MS else INITIAL_LOOKBACK_MS
    }
}
