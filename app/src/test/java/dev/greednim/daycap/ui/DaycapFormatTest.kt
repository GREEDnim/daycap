package dev.greednim.daycap.ui

import java.time.Instant
import java.time.LocalDate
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
    fun formatLimit_distinguishesZeroFromCap() {
        assertEquals("No daily limit", DaycapFormat.formatLimit(0))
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

    @Test
    fun formatDays_pluralizes() {
        assertEquals("0 days", DaycapFormat.formatDays(0))
        assertEquals("1 day", DaycapFormat.formatDays(1))
        assertEquals("4 days", DaycapFormat.formatDays(4))
    }

    @Test
    fun formatAxisDuration_isCompactForCharts() {
        assertEquals("0m", DaycapFormat.formatAxisDuration(0L))
        assertEquals("0m", DaycapFormat.formatAxisDuration(59_000L))
        assertEquals("45m", DaycapFormat.formatAxisDuration(45 * 60_000L))
        assertEquals("1h", DaycapFormat.formatAxisDuration(60 * 60_000L))
        assertEquals("1.5h", DaycapFormat.formatAxisDuration(90 * 60_000L))
        assertEquals("2h", DaycapFormat.formatAxisDuration(119 * 60_000L))
        assertEquals("10h", DaycapFormat.formatAxisDuration(10 * 60 * 60_000L))
        assertEquals("0m", DaycapFormat.formatAxisDuration(-5_000L))
    }

    @Test
    fun chartDayLabels_usesWeekdaysForAWeekAndSparseDatesForAMonth() {
        val week = (0..6).map { LocalDate.of(2026, 12, 28).plusDays(it.toLong()) }
        assertEquals(
            listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"),
            DaycapFormat.chartDayLabels(week),
        )

        val month = (0..29).map { LocalDate.of(2026, 12, 1).plusDays(it.toLong()) }
        val labels = DaycapFormat.chartDayLabels(month)
        assertEquals(30, labels.size)
        // Anchored to the latest day (index 29 = Dec 30), stepping back 7 days.
        assertEquals("", labels[0])
        assertEquals("Dec 2", labels[1])
        assertEquals("Dec 9", labels[8])
        assertEquals("Dec 16", labels[15])
        assertEquals("Dec 23", labels[22])
        assertEquals("Dec 30", labels[29])
        assertEquals(
            listOf("Dec 2", "Dec 9", "Dec 16", "Dec 23", "Dec 30"),
            labels.filter { it.isNotEmpty() },
        )
        assertEquals(emptyList<String>(), DaycapFormat.chartDayLabels(emptyList()))
    }

    @Test
    fun formatStreakDays_showsCapSuffix() {
        assertEquals("0 days", DaycapFormat.formatStreakDays(0, 60))
        assertEquals("59 days", DaycapFormat.formatStreakDays(59, 60))
        assertEquals("60+ days", DaycapFormat.formatStreakDays(60, 60))
        assertEquals("1+ days", DaycapFormat.formatStreakDays(1, 1))
    }

    @Test
    fun remainingTime_showsMinutesLeftAndOverLimit() {
        assertEquals(30L, DaycapFormat.minutesLeft(30, 0L))
        assertEquals(10L, DaycapFormat.minutesLeft(30, 20 * 60_000L))
        assertEquals(1L, DaycapFormat.minutesLeft(30, 29 * 60_000L + 1L))
        assertEquals(0L, DaycapFormat.minutesLeft(30, 30 * 60_000L))
        assertEquals(0L, DaycapFormat.minutesLeft(0, 5 * 60_000L))

        assertEquals(0L, DaycapFormat.minutesOver(30, 20 * 60_000L))
        assertEquals(1L, DaycapFormat.minutesOver(30, 30 * 60_000L + 1L))
        assertEquals(11L, DaycapFormat.minutesOver(1, 12 * 60_000L))

        assertEquals("10 min left · 20 of 30 min used", DaycapFormat.formatRemaining(30, 20 * 60_000L))
        assertEquals("0 min left · 11m over limit", DaycapFormat.formatRemaining(1, 12 * 60_000L))
        assertEquals("0 min left · limit reached", DaycapFormat.formatRemaining(30, 30 * 60_000L))
        assertEquals("No daily limit", DaycapFormat.formatRemaining(0, 5 * 60_000L))
    }

    @Test
    fun countdownFormatsPassRemaining() {
        assertEquals("5:00", DaycapFormat.formatCountdown(5 * 60_000L))
        assertEquals("4:32", DaycapFormat.formatCountdown(4 * 60_000L + 31_001L))
        assertEquals("0:01", DaycapFormat.formatCountdown(1L))
        assertEquals("0:00", DaycapFormat.formatCountdown(0L))
    }
}
