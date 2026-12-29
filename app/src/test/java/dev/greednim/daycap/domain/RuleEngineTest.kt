package dev.greednim.daycap.domain

import dev.greednim.daycap.domain.model.BlockDecision
import java.time.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleEngineTest {
    private val engine = RuleEngine(
        nonBlockablePackages = setOf("com.android.settings", "com.android.systemui"),
    )
    private val instagram = "com.instagram.android"
    private val now = epochAt(2026, 12, 28, 10, 0) // Monday

    private fun input(
        packageName: String = instagram,
        rules: List<dev.greednim.daycap.domain.model.Rule> = listOf(rule()),
        usageMs: Long = 0L,
        at: Long = now,
        activePass: dev.greednim.daycap.domain.model.EmergencyPass? = null,
    ) = EvaluationInput(
        packageName = packageName,
        nowEpochMs = at,
        zoneId = UTC,
        rules = rules,
        todayUsageMs = usageMs,
        activePass = activePass,
    )

    @Test
    fun `no rule allows the app`() {
        assertTrue(engine.evaluate(input(rules = emptyList())) is BlockDecision.Allow)
    }

    @Test
    fun `non-blockable package is allowed even when a rule exists`() {
        val settingsRule = rule(packageName = "com.android.settings", appName = "Settings")
        assertTrue(engine.evaluate(input(packageName = "com.android.settings", rules = listOf(settingsRule))) is BlockDecision.Allow)
    }

    @Test
    fun `disabled or deleted rule allows the app`() {
        assertTrue(engine.evaluate(input(rules = listOf(rule(enabled = false)))) is BlockDecision.Allow)
        assertTrue(engine.evaluate(input(rules = listOf(rule(deletedAtEpochMs = now)))) is BlockDecision.Allow)
    }

    @Test
    fun `usage under the daily limit is allowed`() {
        assertTrue(engine.evaluate(input(usageMs = 29 * 60_000L)) is BlockDecision.Allow)
    }

    @Test
    fun `usage at the exact daily limit is blocked with limit details`() {
        // Guards the >= boundary: reaching the cap must block immediately, not one event later.
        val decision = engine.evaluate(input(usageMs = 30 * 60_000L))
        val block = decision as BlockDecision.BlockLimit
        assertEquals(instagram, block.packageName)
        assertEquals("Instagram", block.appName)
        assertEquals(30, block.limitMinutes)
        assertEquals(30 * 60_000L, block.usageMs)
    }

    @Test
    fun `active pass for the same package bypasses the daily limit`() {
        val active = pass(grantedAtEpochMs = now - 60_000L, expiresAtEpochMs = now + 240_000L)
        assertTrue(engine.evaluate(input(usageMs = 30 * 60_000L, activePass = active)) is BlockDecision.Allow)
    }

    @Test
    fun `expired pass does not bypass the daily limit`() {
        val expired = pass(grantedAtEpochMs = now - 6 * 60_000L, expiresAtEpochMs = now - 60_000L)
        assertTrue(engine.evaluate(input(usageMs = 30 * 60_000L, activePass = expired)) is BlockDecision.BlockLimit)
    }

    @Test
    fun `pass for another package does not bypass this package limit`() {
        val otherAppPass = pass(
            packageName = "com.zhiliaoapp.musically",
            grantedAtEpochMs = now - 60_000L,
            expiresAtEpochMs = now + 240_000L,
        )
        assertTrue(engine.evaluate(input(usageMs = 30 * 60_000L, activePass = otherAppPass)) is BlockDecision.BlockLimit)
    }

    @Test
    fun `active schedule blocks even when usage is under the limit`() {
        val blockingRule = rule(
            schedules = listOf(schedule(9 * 60, 11 * 60, DayOfWeek.MONDAY)),
        )
        val atHalfPastNine = epochAt(2026, 12, 28, 9, 30)
        val decision = engine.evaluate(input(rules = listOf(blockingRule), usageMs = 0L, at = atHalfPastNine))
        val block = decision as BlockDecision.BlockSchedule
        assertEquals(instagram, block.packageName)
        assertEquals("Instagram", block.appName)
    }

    @Test
    fun `emergency pass never bypasses an active schedule`() {
        // A pass is a limit bypass only; quiet hours remain hard.
        val blockingRule = rule(
            schedules = listOf(schedule(9 * 60, 11 * 60, DayOfWeek.MONDAY)),
        )
        val atHalfPastNine = epochAt(2026, 12, 28, 9, 30)
        val active = pass(grantedAtEpochMs = atHalfPastNine - 60_000L, expiresAtEpochMs = atHalfPastNine + 240_000L)
        val decision = engine.evaluate(
            input(rules = listOf(blockingRule), usageMs = 0L, at = atHalfPastNine, activePass = active),
        )
        assertTrue(decision is BlockDecision.BlockSchedule)
    }

    @Test
    fun `disabled schedule does not block`() {
        val blockingRule = rule(
            schedules = listOf(schedule(9 * 60, 11 * 60, DayOfWeek.MONDAY, enabled = false)),
        )
        val atHalfPastNine = epochAt(2026, 12, 28, 9, 30)
        assertTrue(engine.evaluate(input(rules = listOf(blockingRule), at = atHalfPastNine)) is BlockDecision.Allow)
    }

    @Test
    fun `overnight schedule covers the evening and next morning then ends at end minute`() {
        // Monday 22:00–07:00: starts Monday, continues into Tuesday, ends at Tuesday 07:00.
        val overnight = rule(
            dailyLimitMinutes = 0,
            schedules = listOf(schedule(22 * 60, 7 * 60, DayOfWeek.MONDAY)),
        )
        val rules = listOf(overnight)

        assertTrue(engine.evaluate(input(rules = rules, at = epochAt(2026, 12, 28, 21, 59, 59))) is BlockDecision.Allow)
        assertTrue(engine.evaluate(input(rules = rules, at = epochAt(2026, 12, 28, 22, 0))) is BlockDecision.BlockSchedule)
        assertTrue(engine.evaluate(input(rules = rules, at = epochAt(2026, 12, 28, 23, 59, 59))) is BlockDecision.BlockSchedule)
        assertTrue(engine.evaluate(input(rules = rules, at = epochAt(2026, 12, 29, 0, 0))) is BlockDecision.BlockSchedule)
        assertTrue(engine.evaluate(input(rules = rules, at = epochAt(2026, 12, 29, 6, 59, 59))) is BlockDecision.BlockSchedule)
        assertTrue(engine.evaluate(input(rules = rules, at = epochAt(2026, 12, 29, 7, 0))) is BlockDecision.Allow)
        // Tuesday evening is not selected, so no overnight window starts then.
        assertTrue(engine.evaluate(input(rules = rules, at = epochAt(2026, 12, 29, 22, 30))) is BlockDecision.Allow)
    }

    @Test
    fun `overnight mask selects the start day not the carry-over morning`() {
        // Tuesday 22:00–07:00 must not block Wednesday 03:00? It does (started Tuesday).
        // More importantly, Monday's mask must not be implied by Tuesday's morning.
        val tuesdayOnly = rule(
            dailyLimitMinutes = 0,
            schedules = listOf(schedule(22 * 60, 7 * 60, DayOfWeek.TUESDAY)),
        )
        // Wednesday 03:00 is the carry-over from Tuesday's start day -> blocked.
        assertTrue(engine.evaluate(input(rules = listOf(tuesdayOnly), at = epochAt(2026, 12, 30, 3, 0))) is BlockDecision.BlockSchedule)
        // Tuesday 03:00 would be the carry-over from Monday, which is not selected -> allowed.
        assertTrue(engine.evaluate(input(rules = listOf(tuesdayOnly), at = epochAt(2026, 12, 29, 3, 0))) is BlockDecision.Allow)
    }

    @Test
    fun `zero limit is schedule-only and never blocks on usage`() {
        val scheduleOnly = rule(
            dailyLimitMinutes = 0,
            schedules = listOf(schedule(9 * 60, 11 * 60, DayOfWeek.MONDAY)),
        )
        assertTrue(
            engine.evaluate(
                input(rules = listOf(scheduleOnly), usageMs = 10 * 60 * 60_000L, at = epochAt(2026, 12, 28, 12, 0)),
            ) is BlockDecision.Allow,
        )
    }

    @Test
    fun `fresh start subtracts the recorded baseline today`() {
        val freshRule = rule(dailyLimitMinutes = 30).copy(
            freshStartAtEpochMs = epochAt(2026, 12, 28, 10, 0),
            freshStartUsageMs = 100 * 60_000L,
        )
        val afternoon = epochAt(2026, 12, 28, 11, 0)

        // 110m raw - 100m baseline = 10m counted, still under the 30m cap.
        assertTrue(
            engine.evaluate(
                input(rules = listOf(freshRule), usageMs = 110 * 60_000L, at = afternoon),
            ) is BlockDecision.Allow,
        )

        // 130m raw - 100m baseline = 30m counted, reaches the cap.
        val decision = engine.evaluate(
            input(rules = listOf(freshRule), usageMs = 130 * 60_000L, at = afternoon),
        )
        val block = decision as BlockDecision.BlockLimit
        assertEquals(30 * 60_000L, block.usageMs)
        assertEquals(30, block.limitMinutes)
    }

    @Test
    fun `fresh start expires at midnight and counts the full next day`() {
        val freshRule = rule(dailyLimitMinutes = 30).copy(
            freshStartAtEpochMs = epochAt(2026, 12, 28, 10, 0),
            freshStartUsageMs = 100 * 60_000L,
        )
        val nextDay = epochAt(2026, 12, 29, 0, 0)

        assertTrue(
            engine.evaluate(
                input(rules = listOf(freshRule), usageMs = 20 * 60_000L, at = nextDay),
            ) is BlockDecision.Allow,
        )
        assertTrue(
            engine.evaluate(
                input(rules = listOf(freshRule), usageMs = 31 * 60_000L, at = nextDay),
            ) is BlockDecision.BlockLimit,
        )
    }
}
