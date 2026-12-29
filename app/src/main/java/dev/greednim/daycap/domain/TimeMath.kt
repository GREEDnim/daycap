package dev.greednim.daycap.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One day's slice of an interval clipped to a local-calendar day. */
data class DaySlice(
    val day: LocalDate,
    val startMs: Long,
    val endMs: Long,
)

/** Local-calendar helpers shared by enforcement, snapshots, and streak math. */
object TimeMath {
    fun localDateAt(epochMs: Long, zoneId: ZoneId): LocalDate =
        Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate()

    fun startOfDayEpochMs(day: LocalDate, zoneId: ZoneId): Long =
        day.atStartOfDay(zoneId).toInstant().toEpochMilli()

    /** First instant of the next local calendar day; DST-safe via java.time. */
    fun nextMidnightEpochMs(nowEpochMs: Long, zoneId: ZoneId): Long {
        val today = localDateAt(nowEpochMs, zoneId)
        return startOfDayEpochMs(today.plusDays(1), zoneId)
    }

    /**
     * Splits [startMs, endMs) into non-empty local-day slices clipped to
     * [rangeStartMs, rangeEndMs). Used for usage and overlay accounting that
     * can span midnight or a DST transition.
     */
    fun splitAcrossLocalDays(
        startMs: Long,
        endMs: Long,
        rangeStartMs: Long,
        rangeEndMs: Long,
        zoneId: ZoneId,
    ): List<DaySlice> {
        val clippedStart = maxOf(startMs, rangeStartMs)
        val clippedEnd = minOf(endMs, rangeEndMs)
        if (clippedEnd <= clippedStart) return emptyList()

        val slices = mutableListOf<DaySlice>()
        var cursor = clippedStart
        while (cursor < clippedEnd) {
            val day = localDateAt(cursor, zoneId)
            val dayEnd = minOf(startOfDayEpochMs(day.plusDays(1), zoneId), clippedEnd)
            if (dayEnd > cursor) {
                slices += DaySlice(day = day, startMs = cursor, endMs = dayEnd)
                cursor = dayEnd
            } else {
                // Defensive guard for odd zone rules that repeat or skip a local day.
                val nextDayStart = startOfDayEpochMs(day.plusDays(1), zoneId)
                if (nextDayStart <= cursor) break
                cursor = nextDayStart
            }
        }
        return slices
    }
}
