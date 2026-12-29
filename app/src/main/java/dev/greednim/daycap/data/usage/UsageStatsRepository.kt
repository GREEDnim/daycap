package dev.greednim.daycap.data.usage

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import androidx.room.withTransaction
import dev.greednim.daycap.MainActivity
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

data class RangeUsage(
    val startDay: LocalDate,
    val endDay: LocalDate,
    val days: List<DayUsage>,
) {
    fun day(day: LocalDate): DayUsage? = days.firstOrNull { it.day == day }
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
    private val hasUsageAccess: () -> Boolean = { true },
) {
    private val appContext = context.applicationContext
    private val ownPackage = appContext.packageName
    private val usageStatsManager: UsageStatsManager? =
        appContext.getSystemService(UsageStatsManager::class.java)
    private val usageDailyDao = db.usageDailyDao()
    private val overlayIntervalDao = db.overlayIntervalDao()

    suspend fun refreshDayUsage(
        profileId: String,
        day: LocalDate,
        nowMs: Long = clock(),
    ): DayUsage = withContext(Dispatchers.IO) {
        // Never overwrite the cache with empty/overlay-only data when usage
        // access is revoked; fall back to whatever was cached before.
        if (!hasUsageAccess()) return@withContext cachedDayUsage(profileId, day)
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

    /**
     * Recomputes every local day in [startDay]..[endDay] from one UsageEvents
     * query, subtracts overlay intervals, and replaces the `usage_daily` cache
     * for that range.
     */
    suspend fun refreshRangeUsage(
        profileId: String,
        startDay: LocalDate,
        endDay: LocalDate,
        nowMs: Long = clock(),
    ): RangeUsage = withContext(Dispatchers.IO) {
        if (!hasUsageAccess()) return@withContext cachedRangeUsage(profileId, startDay, endDay)
        val days = dayRange(startDay, endDay)
        if (days.isEmpty()) return@withContext RangeUsage(startDay, endDay, emptyList())
        val zone = zoneId()
        val rangeStart = TimeMath.startOfDayEpochMs(startDay, zone)
        val rangeEnd = minOf(TimeMath.startOfDayEpochMs(endDay.plusDays(1), zone), nowMs)
        val rawByDay = queryRawRangeUsageMs(rangeStart, rangeEnd, zone)
        val overlayByDay = overlayDurationsByDay(profileId, rangeStart, rangeEnd, zone)

        val dayUsages = ArrayList<DayUsage>(days.size)
        val rows = ArrayList<UsageDailyEntity>()
        for (day in days) {
            val raw = rawByDay[day].orEmpty()
            val overlay = overlayByDay[day].orEmpty()
            val packages = (raw.keys + overlay.keys).toSortedSet()
            val adjusted = linkedMapOf<String, Long>()
            for (packageName in packages) {
                val overlayMs = overlay[packageName] ?: 0L
                val usageMs = ((raw[packageName] ?: 0L) - overlayMs).coerceAtLeast(0L)
                adjusted[packageName] = usageMs
                rows += UsageDailyEntity(
                    profileId = profileId,
                    day = day.toString(),
                    packageName = packageName,
                    usageMs = usageMs,
                    overlayMs = overlayMs,
                    updatedAt = nowMs,
                )
            }
            dayUsages += DayUsage(day = day, usageByPackage = adjusted, overlayByPackage = overlay)
        }

        db.withTransaction {
            usageDailyDao.deleteRange(profileId, startDay.toString(), endDay.toString())
            rows.forEach { usageDailyDao.upsert(it) }
        }
        RangeUsage(startDay = startDay, endDay = endDay, days = dayUsages)
    }

    /** Reads one cached day without querying UsageStats. */
    suspend fun cachedDayUsage(profileId: String, day: LocalDate): DayUsage =
        withContext(Dispatchers.IO) {
            val rows = usageDailyDao.getForRange(profileId, day.toString(), day.toString())
            val usage = linkedMapOf<String, Long>()
            val overlay = linkedMapOf<String, Long>()
            for (row in rows) {
                usage[row.packageName] = row.usageMs
                if (row.overlayMs > 0L) overlay[row.packageName] = row.overlayMs
            }
            DayUsage(day = day, usageByPackage = usage, overlayByPackage = overlay)
        }

    /** Reads cached usage without querying UsageStats; used when usage access is revoked. */
    suspend fun cachedRangeUsage(
        profileId: String,
        startDay: LocalDate,
        endDay: LocalDate,
    ): RangeUsage = withContext(Dispatchers.IO) {
        val days = dayRange(startDay, endDay)
        if (days.isEmpty()) return@withContext RangeUsage(startDay, endDay, emptyList())
        val rowsByDay = usageDailyDao
            .getForRange(profileId, startDay.toString(), endDay.toString())
            .groupBy { LocalDate.parse(it.day) }
        val dayUsages = days.map { day ->
            val usage = linkedMapOf<String, Long>()
            val overlay = linkedMapOf<String, Long>()
            for (row in rowsByDay[day].orEmpty()) {
                usage[row.packageName] = row.usageMs
                if (row.overlayMs > 0L) overlay[row.packageName] = row.overlayMs
            }
            DayUsage(day = day, usageByPackage = usage, overlayByPackage = overlay)
        }
        RangeUsage(startDay = startDay, endDay = endDay, days = dayUsages)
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
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    val resumedPackage = event.packageName?.toString()?.takeIf { it.isNotBlank() }
                    val ownOverlayResumed = resumedPackage == ownPackage &&
                        event.className?.toString() != MainActivity::class.java.name
                    if (!ownOverlayResumed) {
                        resumedPackage?.let { foreground = it }
                    }
                }

                UsageEvents.Event.ACTIVITY_PAUSED ->
                    if (event.packageName?.toString() == foreground) foreground = null

                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN,
                -> foreground = null
            }
        }
        foreground
    }

    private fun queryRawRangeUsageMs(
        rangeStart: Long,
        rangeEnd: Long,
        zone: ZoneId,
    ): Map<LocalDate, Map<String, Long>> {
        if (rangeEnd <= rangeStart) return emptyMap()
        val manager = usageStatsManager ?: return emptyMap()
        val queryStart = (rangeStart - LOOKBACK_MS).coerceAtLeast(0L)
        val events = try {
            manager.queryEvents(queryStart, rangeEnd)
        } catch (_: SecurityException) {
            return emptyMap()
        } ?: return emptyMap()

        val totals = mutableMapOf<LocalDate, MutableMap<String, Long>>()

        fun record(packageName: String, startMs: Long, endMs: Long) {
            for (slice in TimeMath.splitAcrossLocalDays(startMs, endMs, rangeStart, rangeEnd, zone)) {
                val dayTotals = totals.getOrPut(slice.day) { mutableMapOf() }
                dayTotals[packageName] =
                    (dayTotals[packageName] ?: 0L) + (slice.endMs - slice.startMs)
            }
        }

        var foregroundPackage: String? = null
        var foregroundStartMs = 0L

        fun closeForeground(endMs: Long) {
            val packageName = foregroundPackage ?: return
            if (endMs > foregroundStartMs) record(packageName, foregroundStartMs, endMs)
            foregroundPackage = null
        }

        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val packageName = event.packageName?.toString()
            val timestamp = event.timeStamp
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (packageName.isNullOrBlank()) continue
                    if (packageName == ownPackage) {
                        // Daycap's own screen time is not tracked; close the
                        // previous app so its usage stops when Daycap opens.
                        closeForeground(timestamp)
                        continue
                    }
                    if (foregroundPackage == packageName) continue
                    closeForeground(timestamp)
                    foregroundPackage = packageName
                    foregroundStartMs = timestamp
                }

                UsageEvents.Event.ACTIVITY_PAUSED ->
                    if (packageName == foregroundPackage) closeForeground(timestamp)

                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN,
                -> closeForeground(timestamp)
            }
        }
        closeForeground(rangeEnd)
        return totals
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
                    if (packageName == ownPackage) {
                        // Daycap's own screen time is not tracked; close the
                        // previous app so its usage stops when Daycap opens.
                        closeForeground(event.timeStamp)
                        continue
                    }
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

    private suspend fun overlayDurationsByDay(
        profileId: String,
        rangeStart: Long,
        rangeEnd: Long,
        zone: ZoneId,
    ): Map<LocalDate, Map<String, Long>> {
        if (rangeEnd <= rangeStart) return emptyMap()
        val intervals = overlayIntervalDao.getOverlapping(profileId, rangeStart, rangeEnd)
        val durations = mutableMapOf<LocalDate, MutableMap<String, Long>>()
        for (interval in intervals) {
            val endMs = minOf(interval.endedAt ?: rangeEnd, rangeEnd)
            for (slice in TimeMath.splitAcrossLocalDays(interval.startedAt, endMs, rangeStart, rangeEnd, zone)) {
                val dayDurations = durations.getOrPut(slice.day) { mutableMapOf() }
                dayDurations[interval.packageName] =
                    (dayDurations[interval.packageName] ?: 0L) + (slice.endMs - slice.startMs)
            }
        }
        return durations
    }

    private fun dayRange(startDay: LocalDate, endDay: LocalDate): List<LocalDate> {
        if (endDay.isBefore(startDay)) return emptyList()
        val days = ArrayList<LocalDate>()
        var day = startDay
        while (!day.isAfter(endDay)) {
            days += day
            day = day.plusDays(1)
        }
        return days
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
