package dev.greednim.daycap.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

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
}
