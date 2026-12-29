package dev.greednim.daycap.ui

import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class DaycapFormatTest {
    @Test
    fun formatMinuteOfDay_padsAndWraps() {
        assertEquals("00:00", DaycapFormat.formatMinuteOfDay(0))
        assertEquals("01:30", DaycapFormat.formatMinuteOfDay(90))
        assertEquals("23:59", DaycapFormat.formatMinuteOfDay(1439))
        assertEquals("23:45", DaycapFormat.formatMinuteOfDay(-15))
    }

    @Test
    fun formatDuration_usesMinutesUnderAnHourAndHoursAbove() {
        assertEquals("0m", DaycapFormat.formatDuration(0L))
        assertEquals("0m", DaycapFormat.formatDuration(59_999L))
        assertEquals("1m", DaycapFormat.formatDuration(60_000L))
        assertEquals("59m", DaycapFormat.formatDuration(3_599_999L))
        assertEquals("1h", DaycapFormat.formatDuration(3_600_000L))
        assertEquals("1h 5m", DaycapFormat.formatDuration(3_900_000L))
        assertEquals("0m", DaycapFormat.formatDuration(-5_000L))
    }

    @Test
    fun formatDaysMask_namesCommonMasksAndListsDays() {
        assertEquals("Every day", DaycapFormat.formatDaysMask(DaycapFormat.ALL_DAYS_MASK))
        assertEquals("Weekdays", DaycapFormat.formatDaysMask(DaycapFormat.WEEKDAYS_MASK))
        assertEquals("Weekends", DaycapFormat.formatDaysMask(DaycapFormat.WEEKENDS_MASK))
        assertEquals("Mon, Wed", DaycapFormat.formatDaysMask(0b000_0101))
        assertEquals("No days", DaycapFormat.formatDaysMask(0))
    }

    @Test
    fun formatSchedule_marksOvernightWindows() {
        assertEquals(
            "Every day · 22:00–07:00 next day",
            DaycapFormat.formatSchedule(22 * 60, 7 * 60, DaycapFormat.ALL_DAYS_MASK),
        )
        assertEquals(
            "Weekdays · 09:00–17:00",
            DaycapFormat.formatSchedule(9 * 60, 17 * 60, DaycapFormat.WEEKDAYS_MASK),
        )
    }

    @Test
    fun formatLimit_distinguishesZeroFromCapped() {
        assertEquals("No daily cap", DaycapFormat.formatLimit(0))
        assertEquals("30 min/day", DaycapFormat.formatLimit(30))
    }

    @Test
    fun minuteOptions_areQuarterHourStepsAcrossTheDay() {
        val options = DaycapFormat.minuteOptions()
        assertEquals(96, options.size)
        assertEquals(0, options.first())
        assertEquals(1425, options.last())
        assertEquals(15, options[1] - options[0])
        assertEquals(true, options.all { it % 15 == 0 })
    }

    @Test
    fun formatClockTime_formatsInTheSuppliedZone() {
        val epoch = Instant.parse("2026-01-02T03:04:00Z").toEpochMilli()
        assertEquals("03:04", DaycapFormat.formatClockTime(epoch, ZoneOffset.UTC))
        assertEquals("04:04", DaycapFormat.formatClockTime(epoch, ZoneOffset.ofHours(1)))
    }
}
