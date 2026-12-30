package dev.greednim.daycap.data.usage

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import androidx.room.withTransaction
import dev.greednim.daycap.MainActivity
import dev.greednim.daycap.data.db.DaycapDatabase
import dev.greednim.daycap.data.db.entity.UsageDailyEntity
import dev.greednim.daycap.domain.OverlayAccounting
import dev.greednim.daycap.domain.TimeMath
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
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
        val zone = zoneId()
        val dayStart = TimeMath.startOfDayEpochMs(day, zone)
        val dayEnd = minOf(TimeMath.startOfDayEpochMs(day.plusDays(1), zone), nowMs)
        val overlayIntervals = overlayIntervals(profileId, dayStart, dayEnd, nowMs)
        val overlay = overlayDurationsByPackage(overlayIntervals)
        val usage = queryRawDayUsageMs(day, nowMs, overlayIntervals)
            ?: return@withContext cachedDayUsage(profileId, day)
        val packages = usage.keys + overlay.keys

        for (packageName in packages) {
            val overlayMs = overlay[packageName] ?: 0L
            val usageMs = (usage[packageName] ?: 0L).coerceAtLeast(0L)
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
        DayUsage(day = day, usageByPackage = usage, overlayByPackage = overlay)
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
        val overlayIntervals = overlayIntervals(profileId, rangeStart, rangeEnd, nowMs)
        val usageByDay = queryRawRangeUsageMs(rangeStart, rangeEnd, zone, overlayIntervals)
            ?: return@withContext cachedRangeUsage(profileId, startDay, endDay)
        val overlayByDay = overlayDurationsByDay(overlayIntervals, rangeStart, rangeEnd, zone)

        val dayUsages = ArrayList<DayUsage>(days.size)
        val rows = ArrayList<UsageDailyEntity>()
        for (day in days) {
            val usage = usageByDay[day].orEmpty()
            val overlay = overlayByDay[day].orEmpty()
            val packages = (usage.keys + overlay.keys).toSortedSet()
            val adjusted = linkedMapOf<String, Long>()
            for (packageName in packages) {
                val overlayMs = overlay[packageName] ?: 0L
                val usageMs = (usage[packageName] ?: 0L).coerceAtLeast(0L)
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
        overlayIntervals: List<OverlayAccounting.Interval>,
    ): Map<LocalDate, Map<String, Long>>? {
        if (rangeEnd <= rangeStart) return emptyMap()
        val manager = usageStatsManager ?: return null
        val queryStart = (rangeStart - LOOKBACK_MS).coerceAtLeast(0L)
        val events = try {
            manager.queryEvents(queryStart, rangeEnd)
        } catch (_: SecurityException) {
            return null
        } ?: return null

        val totals = mutableMapOf<LocalDate, MutableMap<String, Long>>()

        fun record(packageName: String, startMs: Long, endMs: Long) {
            for (slice in TimeMath.splitAcrossLocalDays(startMs, endMs, rangeStart, rangeEnd, zone)) {
                val effectiveMs = OverlayAccounting.effectiveDurationMs(
                    packageName = packageName,
                    segmentStartMs = slice.startMs,
                    segmentEndMs = slice.endMs,
                    overlays = overlayIntervals,
                )
                if (effectiveMs <= 0L) continue
                val dayTotals = totals.getOrPut(slice.day) { mutableMapOf() }
                dayTotals[packageName] = (dayTotals[packageName] ?: 0L) + effectiveMs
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

    private fun queryRawDayUsageMs(
        day: LocalDate,
        nowMs: Long,
        overlayIntervals: List<OverlayAccounting.Interval>,
    ): Map<String, Long>? {
        val zone = zoneId()
        val dayStart = TimeMath.startOfDayEpochMs(day, zone)
        val dayEnd = minOf(TimeMath.startOfDayEpochMs(day.plusDays(1), zone), nowMs)
        if (dayEnd <= dayStart) return emptyMap()
        val manager = usageStatsManager ?: return null
        val queryStart = (dayStart - LOOKBACK_MS).coerceAtLeast(0L)
        val events = try {
            manager.queryEvents(queryStart, dayEnd)
        } catch (_: SecurityException) {
            return null
        } ?: return null

        val totals = mutableMapOf<String, Long>()
        var foregroundPackage: String? = null
        var foregroundStartMs = 0L

        fun closeForeground(endMs: Long) {
            val packageName = foregroundPackage ?: return
            val start = maxOf(foregroundStartMs, dayStart)
            val end = minOf(endMs, dayEnd)
            if (end > start) {
                val effectiveMs = OverlayAccounting.effectiveDurationMs(
                    packageName = packageName,
                    segmentStartMs = start,
                    segmentEndMs = end,
                    overlays = overlayIntervals,
                )
                if (effectiveMs > 0L) {
                    totals[packageName] = (totals[packageName] ?: 0L) + effectiveMs
                }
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

    /**
     * 24 local-hour buckets of blockable-app foreground time for [day].
     * Excludes [excludedPackages]; returns zeros when usage access is unavailable.
     */
    suspend fun refreshHourlyUsage(
        day: LocalDate,
        nowMs: Long = clock(),
        excludedPackages: Set<String> = emptySet(),
    ): List<Long> = withContext(Dispatchers.IO) {
        val empty = List(24) { 0L }
        if (!hasUsageAccess()) return@withContext empty
        val zone = zoneId()
        val dayStart = TimeMath.startOfDayEpochMs(day, zone)
        val dayEnd = minOf(TimeMath.startOfDayEpochMs(day.plusDays(1), zone), nowMs)
        if (dayEnd <= dayStart) return@withContext empty
        val manager = usageStatsManager ?: return@withContext empty
        val queryStart = (dayStart - LOOKBACK_MS).coerceAtLeast(0L)
        val events = try {
            manager.queryEvents(queryStart, dayEnd)
        } catch (_: SecurityException) {
            return@withContext empty
        } ?: return@withContext empty

        val buckets = LongArray(24)
        var foregroundPackage: String? = null
        var foregroundStartMs = 0L

        fun addSegment(packageName: String, startMs: Long, endMs: Long) {
            if (packageName in excludedPackages) return
            var cursor = maxOf(startMs, dayStart)
            val end = minOf(endMs, dayEnd)
            while (cursor < end) {
                val zdt = Instant.ofEpochMilli(cursor).atZone(zone)
                val nextHour = zdt.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
                val segEnd = minOf(end, nextHour)
                if (segEnd <= cursor) break
                buckets[zdt.hour] += segEnd - cursor
                cursor = segEnd
            }
        }

        fun closeForeground(endMs: Long) {
            val packageName = foregroundPackage ?: return
            if (endMs > foregroundStartMs) addSegment(packageName, foregroundStartMs, endMs)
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
        buckets.toList()
    }

    /**
     * Overlay intervals clipped to [rangeStart]..[rangeEnd]; open intervals are
     * closed at [openEndMs]. Used to subtract only overlay time that actually
     * overlaps the blocked package's foreground segments.
     */
    private suspend fun overlayIntervals(
        profileId: String,
        rangeStart: Long,
        rangeEnd: Long,
        openEndMs: Long,
    ): List<OverlayAccounting.Interval> {
        if (rangeEnd <= rangeStart) return emptyList()
        return overlayIntervalDao.getOverlapping(profileId, rangeStart, rangeEnd)
            .mapNotNull { interval ->
                val start = maxOf(interval.startedAt, rangeStart)
                val end = minOf(interval.endedAt ?: openEndMs, rangeEnd)
                if (end > start) {
                    OverlayAccounting.Interval(
                        packageName = interval.packageName,
                        startMs = start,
                        endMs = end,
                    )
                } else {
                    null
                }
            }
    }

    private fun overlayDurationsByPackage(
        intervals: List<OverlayAccounting.Interval>,
    ): Map<String, Long> {
        val durations = mutableMapOf<String, Long>()
        for (interval in intervals) {
            durations[interval.packageName] =
                (durations[interval.packageName] ?: 0L) + (interval.endMs - interval.startMs)
        }
        return durations
    }

    private fun overlayDurationsByDay(
        intervals: List<OverlayAccounting.Interval>,
        rangeStart: Long,
        rangeEnd: Long,
        zone: ZoneId,
    ): Map<LocalDate, Map<String, Long>> {
        if (rangeEnd <= rangeStart) return emptyMap()
        val durations = mutableMapOf<LocalDate, MutableMap<String, Long>>()
        for (interval in intervals) {
            for (slice in TimeMath.splitAcrossLocalDays(interval.startMs, interval.endMs, rangeStart, rangeEnd, zone)) {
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

    private companion object {
        const val LOOKBACK_MS = 24 * 60 * 60_000L
        const val LAST_FOREGROUND_LOOKBACK_MS = 12 * 60 * 60_000L
    }
}
