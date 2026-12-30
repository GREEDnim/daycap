package dev.greednim.daycap.domain

import dev.greednim.daycap.domain.model.Schedule
import java.time.DayOfWeek
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleEnforcementTest {
    @Test
    fun `enabled rule with positive daily limit enforces`() {
        assertTrue(rule(enabled = true, dailyLimitMinutes = 1).hasActiveEnforcement)
    }

    @Test
    fun `enabled rule with enabled schedule and zero limit enforces`() {
        val r = rule(
            enabled = true,
            dailyLimitMinutes = 0,
            schedules = listOf(schedule(1320, 420, DayOfWeek.MONDAY)),
        )
        assertTrue(r.hasActiveEnforcement)
    }

    @Test
    fun `disabled rule or disabled schedule with zero limit does not enforce`() {
        assertFalse(rule(enabled = false, dailyLimitMinutes = 30).hasActiveEnforcement)
        val r = rule(
            enabled = true,
            dailyLimitMinutes = 0,
            schedules = listOf(schedule(1320, 420, DayOfWeek.MONDAY, enabled = false)),
        )
        assertFalse(r.hasActiveEnforcement)
        assertFalse(rule(enabled = true, dailyLimitMinutes = 0).hasActiveEnforcement)
    }

    @Test
    fun `deleted rule and deleted schedule do not enforce`() {
        assertFalse(rule(enabled = true, dailyLimitMinutes = 30, deletedAtEpochMs = 5L).hasActiveEnforcement)
        val deletedSchedule = Schedule(
            id = "s",
            ruleId = "r",
            enabled = true,
            startMinute = 1320,
            endMinute = 420,
            daysMask = 0b111_1111,
            createdAtEpochMs = 0L,
            updatedAtEpochMs = 0L,
            deletedAtEpochMs = 1L,
        )
        val r = rule(
            enabled = true,
            dailyLimitMinutes = 0,
            schedules = listOf(deletedSchedule),
        )
        assertFalse(r.hasActiveEnforcement)
    }
}
