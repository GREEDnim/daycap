package dev.greednim.daycap.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageBaselineTest {
    private val baselineRule = rule(
        dailyLimitMinutes = 30,
        packageName = "com.instagram.android",
    ).copy(
        freshStartAtEpochMs = epochAt(2026, 12, 28, 18, 0),
        freshStartUsageMs = 100 * 60_000L,
    )

    @Test
    fun `active on the day it was recorded`() {
        val now = epochAt(2026, 12, 28, 19, 0)
        assertTrue(UsageBaseline.isActive(baselineRule, now, UTC))
        assertTrue(UsageBaseline.isActiveOn(baselineRule, LocalDate.of(2026, 12, 28), UTC))
    }

    @Test
    fun `expires at local midnight and ignores the baseline afterwards`() {
        val nextDay = epochAt(2026, 12, 29, 0, 0)
        assertFalse(UsageBaseline.isActive(baselineRule, nextDay, UTC))
        assertFalse(UsageBaseline.isActiveOn(baselineRule, LocalDate.of(2026, 12, 29), UTC))
        assertEquals(
            20 * 60_000L,
            UsageBaseline.countedUsageMs(baselineRule, 20 * 60_000L, nextDay, UTC),
        )
    }

    @Test
    fun `subtracts the baseline from raw usage on the fresh day`() {
        val now = epochAt(2026, 12, 28, 19, 0)
        assertEquals(
            10 * 60_000L,
            UsageBaseline.countedUsageMs(baselineRule, 110 * 60_000L, now, UTC),
        )
        // Raw usage below the recorded baseline never becomes negative.
        assertEquals(0L, UsageBaseline.countedUsageMs(baselineRule, 50 * 60_000L, now, UTC))
    }

    @Test
    fun `rule without fresh start always uses raw usage`() {
        val plainRule = rule(dailyLimitMinutes = 30)
        val now = epochAt(2026, 12, 28, 19, 0)
        assertFalse(UsageBaseline.isActive(plainRule, now, UTC))
        assertEquals(
            110 * 60_000L,
            UsageBaseline.countedUsageMs(plainRule, 110 * 60_000L, now, UTC),
        )
    }

    @Test
    fun `fresh day uses the local timezone`() {
        val kolkata = java.time.ZoneId.of("Asia/Kolkata")
        // 20:00 UTC Dec 28 is 01:30 Dec 29 in Kolkata.
        val freshAt = epochAt(2026, 12, 28, 20, 0)
        val rule = rule(dailyLimitMinutes = 30).copy(
            freshStartAtEpochMs = freshAt,
            freshStartUsageMs = 100 * 60_000L,
        )
        val laterSameLocalDay = epochAt(2026, 12, 28, 21, 0) // 02:30 Dec 29 IST
        assertTrue(UsageBaseline.isActive(rule, laterSameLocalDay, kolkata))
        assertEquals(
            5 * 60_000L,
            UsageBaseline.countedUsageMs(rule, 105 * 60_000L, laterSameLocalDay, kolkata),
        )
    }
}
