package dev.greednim.daycap.domain

import java.time.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoundarySchedulerTest {
    private val now = epochAt(2026, 12, 28, 10, 0) // Monday 10:00 UTC
    private val nextMidnight = epochAt(2026, 12, 29, 0, 0)

    private fun boundary(
        rule: dev.greednim.daycap.domain.model.Rule? = rule(),
        usageMs: Long = 0L,
        activePass: dev.greednim.daycap.domain.model.EmergencyPass? = null,
        at: Long = now,
        packageName: String = "com.instagram.android",
    ): Long = BoundaryScheduler.nextBoundaryEpochMs(
        BoundaryInput(
            packageName = packageName,
            nowEpochMs = at,
            zoneId = UTC,
            rule = rule,
            todayUsageMs = usageMs,
            activePass = activePass,
        ),
    )

    @Test
    fun `no rule returns next local midnight`() {
        assertEquals(nextMidnight, boundary(rule = null))
    }

    @Test
    fun `remaining daily allowance sooner than midnight is returned exactly`() {
        assertEquals(now + 20 * 60_000L, boundary(usageMs = 10 * 60_000L))
    }

    @Test
    fun `midnight wins when the limit would be crossed after midnight`() {
        val lateNow = epochAt(2026, 12, 28, 23, 50)
        val midnight = epochAt(2026, 12, 29, 0, 0)
        assertEquals(midnight, boundary(usageMs = 0L, at = lateNow))
    }

    @Test
    fun `active pass expiry is the next boundary when already over limit`() {
        val active = pass(grantedAtEpochMs = now - 60_000L, expiresAtEpochMs = now + 4 * 60_000L)
        assertEquals(now + 4 * 60_000L, boundary(usageMs = 30 * 60_000L, activePass = active))
    }

    @Test
    fun `under limit with active pass returns earlier of pass expiry and limit crossing`() {
        val shortPass = pass(grantedAtEpochMs = now - 60_000L, expiresAtEpochMs = now + 4 * 60_000L)
        assertEquals(now + 4 * 60_000L, boundary(usageMs = 10 * 60_000L, activePass = shortPass))

        val longPass = pass(grantedAtEpochMs = now - 60_000L, expiresAtEpochMs = now + 30 * 60_000L)
        assertEquals(now + 20 * 60_000L, boundary(usageMs = 10 * 60_000L, activePass = longPass))
    }

    @Test
    fun `expired or other-package pass contributes no schedule boundary`() {
        val expired = pass(grantedAtEpochMs = now - 10 * 60_000L, expiresAtEpochMs = now - 60_000L)
        assertEquals(nextMidnight, boundary(usageMs = 30 * 60_000L, activePass = expired))

        val otherPackage = pass(
            packageName = "com.zhiliaoapp.musically",
            grantedAtEpochMs = now - 60_000L,
            expiresAtEpochMs = now + 4 * 60_000L,
        )
        assertEquals(nextMidnight, boundary(usageMs = 30 * 60_000L, activePass = otherPackage))
    }

    @Test
    fun `active schedule end before midnight is the next boundary`() {
        val scheduled = rule(
            dailyLimitMinutes = 0,
            schedules = listOf(schedule(21 * 60, 23 * 60, DayOfWeek.MONDAY)),
        )
        assertEquals(
            epochAt(2026, 12, 28, 23, 0),
            boundary(rule = scheduled, at = epochAt(2026, 12, 28, 21, 30)),
        )
    }

    @Test
    fun `next schedule start before midnight is returned`() {
        val scheduled = rule(
            dailyLimitMinutes = 0,
            schedules = listOf(schedule(18 * 60, 19 * 60, DayOfWeek.MONDAY)),
        )
        assertEquals(
            epochAt(2026, 12, 28, 18, 0),
            boundary(rule = scheduled, at = epochAt(2026, 12, 28, 10, 0)),
        )
    }

    @Test
    fun `midnight is returned before an overnight schedule end the next morning`() {
        val overnight = rule(
            dailyLimitMinutes = 0,
            schedules = listOf(schedule(22 * 60, 7 * 60, DayOfWeek.MONDAY)),
        )
        val atLateEvening = epochAt(2026, 12, 28, 23, 0)
        val midnight = epochAt(2026, 12, 29, 0, 0)
        assertEquals(midnight, boundary(rule = overnight, at = atLateEvening))
    }

    @Test
    fun `disabled rule still returns midnight and ignores its schedule`() {
        val disabled = rule(
            enabled = false,
            schedules = listOf(schedule(21 * 60, 23 * 60, DayOfWeek.MONDAY)),
        )
        assertEquals(nextMidnight, boundary(rule = disabled, at = epochAt(2026, 12, 28, 21, 30)))
    }

    @Test
    fun `returned boundary is always strictly after now`() {
        val result = boundary(usageMs = 0L)
        assertTrue(result > now)
    }
}
