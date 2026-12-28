package dev.greednim.daycap.data.usage

import dev.greednim.daycap.domain.TimeMath
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Live usage accounting for the current day.
 *
 * A baseline is pulled from UsageStats when tracking connects or the local day
 * changes; after that, foreground sessions reported by AccessibilityService
 * accrue locally, so blocking never waits for UsageStats write lag. Time while
 * a block UI is visible is not charged to the blocked app.
 */
class SessionTracker(
    private val usageStatsRepository: UsageStatsRepository,
    private val zoneId: () -> ZoneId = ZoneId::systemDefault,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()
    private var profileId: String? = null
    private var trackedDay: LocalDate? = null
    private var baselineUsageMs: Map<String, Long> = emptyMap()
    private val liveUsageMs = mutableMapOf<String, Long>()
    private var currentPackage: String? = null
    private var liveSegmentStartMs: Long? = null
    private var pausedByBlock = false
    private var screenOff = false

    val isScreenOff: Boolean get() = screenOff

    suspend fun connect(profileId: String, nowMs: Long = clock()) = mutex.withLock {
        this.profileId = profileId
        screenOff = false
        currentPackage = null
        liveSegmentStartMs = null
        pausedByBlock = false
        liveUsageMs.clear()
        trackedDay = TimeMath.localDateAt(nowMs, zoneId())
        baselineUsageMs = usageStatsRepository
            .refreshDayUsage(profileId, trackedDay!!, nowMs)
            .usageByPackage
    }

    suspend fun ensureCurrentDay(nowMs: Long = clock()) = mutex.withLock {
        ensureCurrentDayLocked(nowMs)
    }

    private suspend fun ensureCurrentDayLocked(nowMs: Long) {
        val profile = profileId ?: return
        val nowDay = TimeMath.localDateAt(nowMs, zoneId())
        if (trackedDay == null) {
            trackedDay = nowDay
            baselineUsageMs = usageStatsRepository.refreshDayUsage(profile, nowDay, nowMs).usageByPackage
            return
        }
        if (nowDay != trackedDay) {
            trackedDay = nowDay
            liveUsageMs.clear()
            baselineUsageMs = usageStatsRepository.refreshDayUsage(profile, nowDay, nowMs).usageByPackage
            liveSegmentStartMs = if (currentPackage != null && !screenOff && !pausedByBlock) nowMs else null
        }
    }

    fun currentForegroundPackage(): String? = if (screenOff) null else currentPackage

    /** Returns true when the foreground package changed. Repeated same-app events are inert. */
    suspend fun onForeground(packageName: String, nowMs: Long = clock()): Boolean = mutex.withLock {
        ensureCurrentDayLocked(nowMs)
        if (screenOff) return@withLock false
        if (currentPackage == packageName) return@withLock false
        flushLiveSegment(nowMs)
        currentPackage = packageName
        pausedByBlock = false
        liveSegmentStartMs = nowMs
        true
    }

    suspend fun pauseForBlock(nowMs: Long = clock()) = mutex.withLock {
        flushLiveSegment(nowMs)
        pausedByBlock = true
    }

    suspend fun resumeAfterBlock(nowMs: Long = clock()) = mutex.withLock {
        if (!pausedByBlock) return@withLock
        pausedByBlock = false
        if (!screenOff && currentPackage != null && liveSegmentStartMs == null) {
            liveSegmentStartMs = nowMs
        }
    }

    suspend fun onScreenOff(nowMs: Long = clock()) = mutex.withLock {
        flushLiveSegment(nowMs)
        screenOff = true
        currentPackage = null
        liveSegmentStartMs = null
        pausedByBlock = false
    }

    /** Stops tracking the previous foreground after leaving it via Go home. */
    suspend fun clearForeground(nowMs: Long = clock()) = mutex.withLock {
        flushLiveSegment(nowMs)
        currentPackage = null
        liveSegmentStartMs = null
        pausedByBlock = false
    }

    suspend fun onScreenOnOrUnlock(nowMs: Long = clock()) = mutex.withLock {
        screenOff = false
        ensureCurrentDayLocked(nowMs)
    }

    suspend fun usageForPackage(packageName: String, nowMs: Long = clock()): Long = mutex.withLock {
        ensureCurrentDayLocked(nowMs)
        val base = baselineUsageMs[packageName] ?: 0L
        val completed = liveUsageMs[packageName] ?: 0L
        val active = if (currentPackage == packageName && liveSegmentStartMs != null) {
            (nowMs - liveSegmentStartMs!!).coerceAtLeast(0L)
        } else {
            0L
        }
        base + completed + active
    }

    private fun flushLiveSegment(nowMs: Long) {
        val packageName = currentPackage ?: return
        val start = liveSegmentStartMs ?: return
        val elapsed = (nowMs - start).coerceAtLeast(0L)
        if (elapsed > 0L) {
            liveUsageMs[packageName] = (liveUsageMs[packageName] ?: 0L) + elapsed
        }
        liveSegmentStartMs = null
    }
}
