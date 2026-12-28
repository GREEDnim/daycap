package dev.greednim.daycap.data.usage

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import dev.greednim.daycap.data.db.DaycapDatabase
import dev.greednim.daycap.data.db.entity.UsageDailyEntity
import dev.greednim.daycap.domain.TimeMath
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DayUsage(
    val day: LocalDate,
    val usageByPackage: Map<String, Long>,
    val overlayByPackage: Map<String, Long>,
) {
    fun usageMs(packageName: String): Long = usageByPackage[packageName] ?: 0L
}

/**
 * Historical usage comes from UsageStatsManager.queryEvents; overlay-visible
 * intervals are subtracted and the per-day result is cached in `usage_daily`.
 */
class UsageStatsRepository(
    context: Context,
    private val db: DaycapDatabase,
    private val zoneId: () -> ZoneId = ZoneId::systemDefault,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val appContext = context.applicationContext
    private val usageStatsManager: UsageStatsManager? =
        appContext.getSystemService(UsageStatsManager::class.java)
    private val usageDailyDao = db.usageDailyDao()
    private val overlayIntervalDao = db.overlayIntervalDao()

    suspend fun refreshDayUsage(
        profileId: String,
        day: LocalDate,
        nowMs: Long = clock(),
    ): DayUsage = withContext(Dispatchers.IO) {
        val raw = queryRawDayUsageMs(day, nowMs)
        val overlay = overlayDurationsForDay(profileId, day, nowMs)
        val adjusted = mutableMapOf<String, Long>()
        val packages = raw.keys + overlay.keys

        for (packageName in packages) {
            val overlayMs = overlay[packageName] ?: 0L
            val usageMs = ((raw[packageName] ?: 0L) - overlayMs).coerceAtLeast(0L)
            adjusted[packageName] = usageMs
            usageDailyDao.upsert(
                UsageDailyEntity(
                    profileId = profileId,
                    day = day.toString(),
                    packageName = packageName,
                    usageMs = usageMs,
                    overlayMs = overlayMs,
                    updatedAt = nowMs,
                ),
            )
        }
        DayUsage(day = day, usageByPackage = adjusted, overlayByPackage = overlay)
    }

    /** Best-effort inference after service connect/unlock; null means wait for the next event. */
    suspend fun lastForegroundPackage(nowMs: Long = clock()): String? = withContext(Dispatchers.IO) {
        val manager = usageStatsManager ?: return@withContext null
        val startMs = (nowMs - LAST_FOREGROUND_LOOKBACK_MS).coerceAtLeast(0L)
        val events = try {
            manager.queryEvents(startMs, nowMs)
        } catch (_: SecurityException) {
            return@withContext null
        } ?: return@withContext null

        var foreground: String? = null
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED ->
                    event.packageName?.toString()?.takeIf { it.isNotBlank() }?.let { foreground = it }

                UsageEvents.Event.ACTIVITY_PAUSED ->
                    if (event.packageName?.toString() == foreground) foreground = null

                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN,
                -> foreground = null
            }
        }
        foreground
    }

    private fun queryRawDayUsageMs(day: LocalDate, nowMs: Long): Map<String, Long> {
        val zone = zoneId()
        val dayStart = TimeMath.startOfDayEpochMs(day, zone)
        val dayEnd = minOf(TimeMath.startOfDayEpochMs(day.plusDays(1), zone), nowMs)
        if (dayEnd <= dayStart) return emptyMap()
        val manager = usageStatsManager ?: return emptyMap()
        val queryStart = (dayStart - LOOKBACK_MS).coerceAtLeast(0L)
        val events = try {
            manager.queryEvents(queryStart, dayEnd)
        } catch (_: SecurityException) {
            return emptyMap()
        } ?: return emptyMap()

        val totals = mutableMapOf<String, Long>()
        var foregroundPackage: String? = null
        var foregroundStartMs = 0L

        fun closeForeground(endMs: Long) {
            val packageName = foregroundPackage ?: return
            val start = maxOf(foregroundStartMs, dayStart)
            val end = minOf(endMs, dayEnd)
            if (end > start) {
                totals[packageName] = (totals[packageName] ?: 0L) + (end - start)
            }
            foregroundPackage = null
        }

        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val packageName = event.packageName?.toString()
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (packageName.isNullOrBlank()) continue
                    if (foregroundPackage == packageName) continue
                    closeForeground(event.timeStamp)
                    foregroundPackage = packageName
                    foregroundStartMs = event.timeStamp
                }

                UsageEvents.Event.ACTIVITY_PAUSED ->
                    if (packageName == foregroundPackage) closeForeground(event.timeStamp)

                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN,
                -> closeForeground(event.timeStamp)
            }
        }
        closeForeground(dayEnd)
        return totals.filterValues { it > 0L }
    }

    private suspend fun overlayDurationsForDay(
        profileId: String,
        day: LocalDate,
        nowMs: Long,
    ): Map<String, Long> {
        val zone = zoneId()
        val dayStart = TimeMath.startOfDayEpochMs(day, zone)
        val dayEnd = minOf(TimeMath.startOfDayEpochMs(day.plusDays(1), zone), nowMs)
        if (dayEnd <= dayStart) return emptyMap()

        val intervals = overlayIntervalDao.getOverlapping(profileId, dayStart, dayEnd)
        val durations = mutableMapOf<String, Long>()
        for (interval in intervals) {
            val start = maxOf(interval.startedAt, dayStart)
            val end = minOf(interval.endedAt ?: nowMs, dayEnd)
            if (end > start) {
                durations[interval.packageName] =
                    (durations[interval.packageName] ?: 0L) + (end - start)
            }
        }
        return durations
    }

    private companion object {
        const val LOOKBACK_MS = 24 * 60 * 60_000L
        const val LAST_FOREGROUND_LOOKBACK_MS = 12 * 60 * 60_000L
    }
}
