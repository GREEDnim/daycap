package dev.greednim.daycap.domain

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeMathTest {
    private val utc = ZoneId.of("UTC")

    private fun epoch(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int = 0,
        zone: ZoneId = utc,
    ): Long = ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone)
        .toInstant()
        .toEpochMilli()

    @Test
    fun splitAcrossLocalDays_keepsAnIntradayIntervalIntact() {
        val rangeStart = epoch(2026, 12, 28, 0)
        val rangeEnd = epoch(2026, 12, 30, 0)
        val slices = TimeMath.splitAcrossLocalDays(
            startMs = epoch(2026, 12, 29, 9, 30),
            endMs = epoch(2026, 12, 29, 10, 15),
            rangeStartMs = rangeStart,
            rangeEndMs = rangeEnd,
            zoneId = utc,
        )
        assertEquals(
            listOf(DaySlice(LocalDate.of(2026, 12, 29), epoch(2026, 12, 29, 9, 30), epoch(2026, 12, 29, 10, 15))),
            slices,
        )
    }

    @Test
    fun splitAcrossLocalDays_splitsAtMidnightAndClipsToRange() {
        val slices = TimeMath.splitAcrossLocalDays(
            startMs = epoch(2026, 12, 28, 23, 30),
            endMs = epoch(2026, 12, 30, 1, 15),
            rangeStartMs = epoch(2026, 12, 29, 0),
            rangeEndMs = epoch(2026, 12, 31, 0),
            zoneId = utc,
        )
        assertEquals(2, slices.size)
        assertEquals(
            DaySlice(LocalDate.of(2026, 12, 29), epoch(2026, 12, 29, 0), epoch(2026, 12, 30, 0)),
            slices[0],
        )
        assertEquals(
            DaySlice(LocalDate.of(2026, 12, 30), epoch(2026, 12, 30, 0), epoch(2026, 12, 30, 1, 15)),
            slices[1],
        )
        assertEquals(24 * 60 * 60_000L + 75 * 60_000L, slices.sumOf { it.endMs - it.startMs })
    }

    @Test
    fun splitAcrossLocalDays_returnsNothingWhenOutsideRangeOrEmpty() {
        val rangeStart = epoch(2026, 12, 29, 0)
        val rangeEnd = epoch(2026, 12, 30, 0)
        assertTrue(
            TimeMath.splitAcrossLocalDays(
                startMs = epoch(2026, 12, 28, 22),
                endMs = epoch(2026, 12, 28, 23),
                rangeStartMs = rangeStart,
                rangeEndMs = rangeEnd,
                zoneId = utc,
            ).isEmpty(),
        )
        assertTrue(
            TimeMath.splitAcrossLocalDays(
                startMs = epoch(2026, 12, 29, 12),
                endMs = epoch(2026, 12, 29, 12),
                rangeStartMs = rangeStart,
                rangeEndMs = rangeEnd,
                zoneId = utc,
            ).isEmpty(),
        )
    }

    @Test
    fun splitAcrossLocalDays_handlesDstSpringForwardAt23HourDay() {
        val newYork = ZoneId.of("America/New_York")
        // 2026-03-08 is the US spring-forward day (23 hours long).
        val start = ZonedDateTime.of(2026, 3, 7, 23, 0, 0, 0, newYork).toInstant().toEpochMilli()
        val end = ZonedDateTime.of(2026, 3, 9, 1, 0, 0, 0, newYork).toInstant().toEpochMilli()
        val slices = TimeMath.splitAcrossLocalDays(
            startMs = start,
            endMs = end,
            rangeStartMs = start,
            rangeEndMs = end,
            zoneId = newYork,
        )
        assertEquals(
            listOf(LocalDate.of(2026, 3, 7), LocalDate.of(2026, 3, 8), LocalDate.of(2026, 3, 9)),
            slices.map { it.day },
        )
        assertEquals(60 * 60_000L, slices[0].endMs - slices[0].startMs)
        assertEquals(23 * 60 * 60_000L, slices[1].endMs - slices[1].startMs)
        assertEquals(60 * 60_000L, slices[2].endMs - slices[2].startMs)
    }
}
