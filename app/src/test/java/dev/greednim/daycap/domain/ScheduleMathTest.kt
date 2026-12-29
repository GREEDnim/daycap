package dev.greednim.daycap.domain

import dev.greednim.daycap.domain.model.Schedule
import dev.greednim.daycap.domain.model.ScheduleDraft
import java.time.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleMathTest {
    @Test
    fun `non-overnight window is inclusive at start and exclusive at end`() {
        val window = schedule(9 * 60, 11 * 60, DayOfWeek.MONDAY)
        assertFalse(ScheduleMath.isActive(window, epochAt(2026, 12, 28, 8, 59, 59), UTC))
        assertTrue(ScheduleMath.isActive(window, epochAt(2026, 12, 28, 9, 0), UTC))
        assertTrue(ScheduleMath.isActive(window, epochAt(2026, 12, 28, 10, 59, 59), UTC))
        assertFalse(ScheduleMath.isActive(window, epochAt(2026, 12, 28, 11, 0), UTC))
    }

    @Test
    fun `weekday mask uses monday as bit zero and sunday as bit six`() {
        val monday = ScheduleMath.dayBit(DayOfWeek.MONDAY)
        val sunday = ScheduleMath.dayBit(DayOfWeek.SUNDAY)
        assertEquals(1, monday)
        assertEquals(64, sunday)
        assertEquals(monday or sunday, ScheduleMath.daysMaskOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY))
        assertThrows(IllegalArgumentException::class.java) { ScheduleMath.daysMaskOf() }
    }

    @Test
    fun `overnight window carries into the next day only from selected start day`() {
        val mondayNight = schedule(22 * 60, 7 * 60, DayOfWeek.MONDAY)
        // Monday late evening
        assertTrue(ScheduleMath.isActive(mondayNight, epochAt(2026, 12, 28, 22, 0), UTC))
        assertTrue(ScheduleMath.isActive(mondayNight, epochAt(2026, 12, 28, 23, 59), UTC))
        // Tuesday early morning carries Monday's window
        assertTrue(ScheduleMath.isActive(mondayNight, epochAt(2026, 12, 29, 0, 0), UTC))
        assertTrue(ScheduleMath.isActive(mondayNight, epochAt(2026, 12, 29, 6, 59), UTC))
        assertFalse(ScheduleMath.isActive(mondayNight, epochAt(2026, 12, 29, 7, 0), UTC))
        // Tuesday late evening does not start a window because Tuesday is not in the mask
        assertFalse(ScheduleMath.isActive(mondayNight, epochAt(2026, 12, 29, 22, 0), UTC))
        // Too early on Monday morning is the carry-over from Sunday, not selected
        assertFalse(ScheduleMath.isActive(mondayNight, epochAt(2026, 12, 28, 3, 0), UTC))
    }

    @Test
    fun `next transition for non-overnight window returns next start then end then next week start`() {
        val window = schedule(9 * 60, 17 * 60, DayOfWeek.MONDAY)

        assertEquals(
            epochAt(2026, 12, 28, 9, 0),
            ScheduleMath.nextTransitionEpochMs(window, epochAt(2026, 12, 28, 8, 0), UTC),
        )
        assertEquals(
            epochAt(2026, 12, 28, 17, 0),
            ScheduleMath.nextTransitionEpochMs(window, epochAt(2026, 12, 28, 10, 0), UTC),
        )
        // After Monday's end the next boundary is next Monday's start (lookahead covers 7 days).
        assertEquals(
            epochAt(2027, 1, 4, 9, 0),
            ScheduleMath.nextTransitionEpochMs(window, epochAt(2026, 12, 28, 17, 0), UTC),
        )
    }

    @Test
    fun `next transition for overnight window returns morning end across midnight`() {
        val window = schedule(22 * 60, 7 * 60, DayOfWeek.MONDAY)
        assertEquals(
            epochAt(2026, 12, 28, 22, 0),
            ScheduleMath.nextTransitionEpochMs(window, epochAt(2026, 12, 28, 12, 0), UTC),
        )
        assertEquals(
            epochAt(2026, 12, 29, 7, 0),
            ScheduleMath.nextTransitionEpochMs(window, epochAt(2026, 12, 28, 22, 0), UTC),
        )
        // After Tuesday 07:00 the next transition is next Monday 22:00.
        assertEquals(
            epochAt(2027, 1, 4, 22, 0),
            ScheduleMath.nextTransitionEpochMs(window, epochAt(2026, 12, 29, 7, 0), UTC),
        )
    }

    @Test
    fun `active end time is returned for non-overnight and overnight windows`() {
        val daytime = schedule(9 * 60, 11 * 60, DayOfWeek.MONDAY)
        assertEquals(
            epochAt(2026, 12, 28, 11, 0),
            ScheduleMath.activeEndEpochMs(daytime, epochAt(2026, 12, 28, 10, 0), UTC),
        )
        assertEquals(null, ScheduleMath.activeEndEpochMs(daytime, epochAt(2026, 12, 28, 12, 0), UTC))

        val overnight = schedule(22 * 60, 7 * 60, DayOfWeek.MONDAY)
        assertEquals(
            epochAt(2026, 12, 29, 7, 0),
            ScheduleMath.activeEndEpochMs(overnight, epochAt(2026, 12, 28, 23, 0), UTC),
        )
        assertEquals(
            epochAt(2026, 12, 29, 7, 0),
            ScheduleMath.activeEndEpochMs(overnight, epochAt(2026, 12, 29, 3, 0), UTC),
        )
        assertEquals(null, ScheduleMath.activeEndEpochMs(overnight, epochAt(2026, 12, 29, 7, 0), UTC))
    }

    @Test
    fun `disabled schedule has no transition and is never active`() {
        val disabled = schedule(9 * 60, 11 * 60, DayOfWeek.MONDAY, enabled = false)
        assertEquals(null, ScheduleMath.nextTransitionEpochMs(disabled, epochAt(2026, 12, 28, 8, 0), UTC))
        assertFalse(ScheduleMath.isActive(disabled, epochAt(2026, 12, 28, 10, 0), UTC))
    }

    @Test
    fun `schedule validation rejects out-of-range minutes and empty masks`() {
        assertThrows(IllegalArgumentException::class.java) { ScheduleDraft(true, -1, 60, 1) }
        assertThrows(IllegalArgumentException::class.java) { ScheduleDraft(true, 0, 1440, 1) }
        assertThrows(IllegalArgumentException::class.java) { ScheduleDraft(true, 60, 60, 1) }
        assertThrows(IllegalArgumentException::class.java) { ScheduleDraft(true, 0, 60, 0) }
        assertThrows(IllegalArgumentException::class.java) { ScheduleDraft(true, 0, 60, 128) }
        assertThrows(IllegalArgumentException::class.java) {
            Schedule(
                id = "s", ruleId = "r", enabled = true,
                startMinute = 60, endMinute = 60, daysMask = 1,
                createdAtEpochMs = 0, updatedAtEpochMs = 0,
            )
        }
    }
}
