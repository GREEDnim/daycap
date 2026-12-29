package dev.greednim.daycap.domain

import dev.greednim.daycap.domain.model.DailyLimitSnapshot
import dev.greednim.daycap.domain.model.Rule
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreakCalculatorTest {
    private val instagram = "com.instagram.android"
    private val calendar = "com.google.android.calendar"
    private val chrome = "com.android.chrome"
    private val clock = "com.google.android.deskclock"

    private fun d(month: Int, day: Int, year: Int = 2026): LocalDate = LocalDate.of(year, month, day)

    private fun ruleFrom(
        day: LocalDate,
        packageName: String = instagram,
        appName: String = "Instagram",
        limitMinutes: Int = 30,
        enabled: Boolean = true,
        zoneId: ZoneId = UTC,
    ): Rule = rule(
        packageName = packageName,
        appName = appName,
        enabled = enabled,
        dailyLimitMinutes = limitMinutes,
        id = "rule-$packageName",
    ).copy(
        createdAtEpochMs = epochAt(day.year, day.monthValue, day.dayOfMonth, 9, 0, zone = zoneId),
    )

    private fun snapshot(
        day: LocalDate,
        packageName: String = instagram,
        limitMinutes: Int = 30,
        enabled: Boolean = true,
    ): DailyLimitSnapshot = DailyLimitSnapshot(
        profileId = "profile-1",
        day = day,
        packageName = packageName,
        limitMinutes = limitMinutes,
        enabled = enabled,
        createdAtEpochMs = 0L,
        updatedAtEpochMs = 0L,
    )

    private fun usage(
        day: LocalDate,
        packageName: String = instagram,
        minutes: Long,
    ): Pair<LocalDate, Map<String, Long>> = day to mapOf(packageName to minutes * 60_000L)

    @Test
    fun noRules_skipsDaysAndHasNotStarted() {
        val today = d(12, 29)
        val usage = mapOf(usage(today, minutes = 500))
        val start = d(12, 23)

        val statuses = StreakCalculator.dayStatuses(start, today, usage, emptyList(), emptyList(), UTC)
        assertEquals(7, statuses.size)
        assertTrue(statuses.all { it.status == DayStatus.SKIPPED })

        val streak = StreakCalculator.streakSummary(today, usage, emptyList(), emptyList(), UTC)
        assertEquals(0, streak.currentStreak)
        assertEquals(0, streak.bestStreak)
        assertNull(streak.todayKept)
        assertFalse(streak.hasStarted)
        assertNull(streak.firstRuleDay)

        val report = StreakCalculator.insightsReport(start, today, usage, emptyList(), emptyList(), UTC)
        assertEquals(0, report.keptDays)
        assertEquals(0, report.applicableDays)
        assertEquals(500 * 60_000L, report.totalMs)
        assertEquals(listOf(instagram), report.apps.map { it.packageName })
        assertEquals(500 * 60_000L, report.apps.single().totalMs)
        assertEquals(0, report.apps.single().cappedDays)
    }

    @Test
    fun exactLimitIsKeptWhileOneMillisecondOverBreaksTheDay() {
        val dec27 = d(12, 27)
        val dec28 = d(12, 28)
        val dec29 = d(12, 29)
        val today = dec29
        val rules = listOf(ruleFrom(dec27, limitMinutes = 30))
        val usage = mapOf(
            dec27 to mapOf(instagram to 30 * 60_000L),
            dec28 to mapOf(instagram to 30 * 60_000L + 1L),
            dec29 to mapOf(instagram to 10 * 60_000L),
        )

        val statuses = StreakCalculator.dayStatuses(dec27, today, usage, emptyList(), rules, UTC)
        assertEquals(
            listOf(DayStatus.KEPT, DayStatus.BROKEN, DayStatus.KEPT),
            statuses.map { it.status },
        )

        val streak = StreakCalculator.streakSummary(today, usage, emptyList(), rules, UTC)
        assertEquals(1, streak.currentStreak)
        assertEquals(1, streak.bestStreak)
        assertTrue(streak.todayKept == true)
        assertEquals(dec27, streak.firstRuleDay)
    }

    @Test
    fun daysBeforeFirstRuleAreSkippedAndCurrentStreakEndsToday() {
        val dec26 = d(12, 26)
        val today = d(12, 29)
        val rules = listOf(ruleFrom(dec26, limitMinutes = 30))
        val usage = mapOf(
            d(12, 23) to mapOf(instagram to 999 * 60_000L),
            d(12, 24) to mapOf(instagram to 999 * 60_000L),
            d(12, 25) to mapOf(instagram to 999 * 60_000L),
            dec26 to mapOf(instagram to 5 * 60_000L),
            d(12, 27) to mapOf(instagram to 10 * 60_000L),
            d(12, 28) to mapOf(instagram to 15 * 60_000L),
            today to mapOf(instagram to 20 * 60_000L),
        )

        val statuses = StreakCalculator.dayStatuses(d(12, 23), today, usage, emptyList(), rules, UTC)
        assertEquals(
            listOf(
                DayStatus.SKIPPED,
                DayStatus.SKIPPED,
                DayStatus.SKIPPED,
                DayStatus.KEPT,
                DayStatus.KEPT,
                DayStatus.KEPT,
                DayStatus.KEPT,
            ),
            statuses.map { it.status },
        )
        val streak = StreakCalculator.streakSummary(today, usage, emptyList(), rules, UTC)
        assertEquals(4, streak.currentStreak)
        assertEquals(4, streak.bestStreak)
    }

    @Test
    fun brokenTodayResetsCurrentStreakButKeepsBest() {
        val dec20 = d(12, 20)
        val today = d(12, 29)
        val rules = listOf(ruleFrom(dec20, limitMinutes = 30))
        val usage = buildMap {
            for (offset in 0..8) {
                put(dec20.plusDays(offset.toLong()), mapOf(instagram to 10 * 60_000L))
            }
            put(today, mapOf(instagram to 31 * 60_000L))
        }

        val streak = StreakCalculator.streakSummary(today, usage, emptyList(), rules, UTC)
        assertEquals(0, streak.currentStreak)
        assertEquals(9, streak.bestStreak)
        assertTrue(streak.todayKept == false)
        assertTrue(streak.hasStarted)
    }

    @Test
    fun schedulesAndDisabledOrUncappedRulesDoNotBreakStreak() {
        val today = d(12, 29)
        val instagramRule = ruleFrom(d(12, 20), limitMinutes = 60).copy(
            schedules = listOf(schedule(0, 1439 - 15, DayOfWeek.MONDAY, enabled = true)),
        )
        val disabled = ruleFrom(d(12, 20), packageName = calendar, appName = "Calendar", limitMinutes = 5, enabled = false)
        val uncapped = ruleFrom(d(12, 20), packageName = chrome, appName = "Chrome", limitMinutes = 0, enabled = true)
        val usage = mapOf(
            today to mapOf(
                instagram to 10 * 60_000L,
                calendar to 500 * 60_000L,
                chrome to 500 * 60_000L,
            ),
        )
        val rules = listOf(instagramRule, disabled, uncapped)

        val status = StreakCalculator.dayStatuses(today, today, usage, emptyList(), rules, UTC).single()
        assertEquals(DayStatus.KEPT, status.status)

        val onlyUncapped = listOf(uncapped)
        val streak = StreakCalculator.streakSummary(today, usage, emptyList(), onlyUncapped, UTC)
        assertFalse(streak.hasStarted)
    }

    @Test
    fun multipleRulesAnyOverCapBreaksTheDay() {
        val today = d(12, 29)
        val rules = listOf(
            ruleFrom(d(12, 20), packageName = instagram, appName = "Instagram", limitMinutes = 60),
            ruleFrom(d(12, 20), packageName = calendar, appName = "Calendar", limitMinutes = 30),
        )
        val usage = mapOf(
            today to mapOf(instagram to 10 * 60_000L, calendar to 31 * 60_000L),
        )

        val status = StreakCalculator.dayStatuses(today, today, usage, emptyList(), rules, UTC).single()
        assertEquals(DayStatus.BROKEN, status.status)
    }

    @Test
    fun snapshotsLockHistoricalLimits() {
        val dec27 = d(12, 27)
        val dec28 = d(12, 28)
        val today = d(12, 29)
        val currentRule = ruleFrom(dec27, limitMinutes = 120)
        val snapshots = listOf(
            snapshot(dec27, limitMinutes = 30),
            snapshot(dec28, limitMinutes = 30),
            snapshot(today, limitMinutes = 120),
        )
        val usage = mapOf(
            dec27 to mapOf(instagram to 60 * 60_000L),
            dec28 to mapOf(instagram to 10 * 60_000L),
            today to mapOf(instagram to 60 * 60_000L),
        )

        val statuses = StreakCalculator.dayStatuses(dec27, today, usage, snapshots, listOf(currentRule), UTC)
        assertEquals(
            listOf(DayStatus.BROKEN, DayStatus.KEPT, DayStatus.KEPT),
            statuses.map { it.status },
        )
        val streak = StreakCalculator.streakSummary(today, usage, snapshots, listOf(currentRule), UTC)
        assertEquals(2, streak.currentStreak)
        assertEquals(2, streak.bestStreak)
    }

    @Test
    fun disabledSnapshotOverridesFallbackToCurrentRule() {
        val dec27 = d(12, 27)
        val dec28 = d(12, 28)
        val today = d(12, 29)
        val rule = ruleFrom(d(12, 20), limitMinutes = 30)
        val snapshots = listOf(
            snapshot(dec27, limitMinutes = 30, enabled = true),
            snapshot(dec28, limitMinutes = 30, enabled = false),
            snapshot(today, limitMinutes = 30, enabled = true),
        )
        val usage = mapOf(
            dec27 to mapOf(instagram to 60 * 60_000L),
            dec28 to mapOf(instagram to 200 * 60_000L),
            today to mapOf(instagram to 10 * 60_000L),
        )

        val statuses = StreakCalculator.dayStatuses(dec27, today, usage, snapshots, listOf(rule), UTC)
        assertEquals(
            listOf(DayStatus.BROKEN, DayStatus.SKIPPED, DayStatus.KEPT),
            statuses.map { it.status },
        )
        val report = StreakCalculator.insightsReport(dec27, today, usage, snapshots, listOf(rule), UTC)
        assertEquals(1, report.keptDays)
        assertEquals(2, report.applicableDays)
    }

    @Test
    fun daysWithNoActiveDailyLimitsAreSkippedNotKept() {
        val dec27 = d(12, 27)
        val dec28 = d(12, 28)
        val today = d(12, 29)
        val rule = ruleFrom(d(12, 27), limitMinutes = 30)
        val snapshots = listOf(
            snapshot(dec27, limitMinutes = 30, enabled = true),
            snapshot(dec28, limitMinutes = 30, enabled = false),
            snapshot(today, limitMinutes = 30, enabled = true),
        )
        val usage = mapOf(
            dec27 to mapOf(instagram to 10 * 60_000L),
            dec28 to mapOf(instagram to 10 * 60_000L),
            today to mapOf(instagram to 10 * 60_000L),
        )

        val statuses = StreakCalculator.dayStatuses(dec27, today, usage, snapshots, listOf(rule), UTC)
        assertEquals(
            listOf(DayStatus.KEPT, DayStatus.SKIPPED, DayStatus.KEPT),
            statuses.map { it.status },
        )
        val streak = StreakCalculator.streakSummary(today, usage, snapshots, listOf(rule), UTC)
        assertEquals(1, streak.currentStreak)
        assertEquals(1, streak.bestStreak)
        assertEquals(DayStatus.KEPT, streak.todayStatus)
        assertFalse(streak.todayExempt)
    }

    @Test
    fun pausedTodayIsExemptAndDoesNotClaimKeptToday() {
        val dec27 = d(12, 27)
        val dec28 = d(12, 28)
        val today = d(12, 29)
        val rule = ruleFrom(dec27, limitMinutes = 30)
        val snapshots = listOf(
            snapshot(dec27, limitMinutes = 30, enabled = true),
            snapshot(dec28, limitMinutes = 30, enabled = false),
            snapshot(today, limitMinutes = 30, enabled = false),
        )
        val usage = mapOf(
            dec27 to mapOf(instagram to 10 * 60_000L),
            dec28 to mapOf(instagram to 10 * 60_000L),
            today to mapOf(instagram to 10 * 60_000L),
        )

        val streak = StreakCalculator.streakSummary(today, usage, snapshots, listOf(rule), UTC)
        assertTrue(streak.hasStarted)
        assertEquals(DayStatus.SKIPPED, streak.todayStatus)
        assertTrue(streak.todayExempt)
        assertFalse(streak.todayKept == true)
        assertEquals(0, streak.currentStreak)

        val report = StreakCalculator.insightsReport(dec27, today, usage, snapshots, listOf(rule), UTC)
        assertEquals(DayStatus.SKIPPED, report.days.last().status)
        assertEquals(1, report.applicableDays)
        assertEquals(1, report.keptDays)
    }

    @Test
    fun fallbackUsesActiveRuleCreatedDayWhenSnapshotsAreMissing() {
        val dec26 = d(12, 26)
        val dec27 = d(12, 27)
        val dec28 = d(12, 28)
        val today = d(12, 29)
        val rules = listOf(ruleFrom(dec27, limitMinutes = 30))
        val usage = mapOf(
            dec26 to mapOf(instagram to 500 * 60_000L),
            dec27 to mapOf(instagram to 20 * 60_000L),
            dec28 to mapOf(instagram to 40 * 60_000L),
            today to mapOf(instagram to 10 * 60_000L),
        )

        val statuses = StreakCalculator.dayStatuses(dec26, today, usage, emptyList(), rules, UTC)
        assertEquals(
            listOf(DayStatus.SKIPPED, DayStatus.KEPT, DayStatus.BROKEN, DayStatus.KEPT),
            statuses.map { it.status },
        )
        val streak = StreakCalculator.streakSummary(today, usage, emptyList(), rules, UTC)
        assertEquals(1, streak.currentStreak)
        assertEquals(1, streak.bestStreak)
        assertEquals(dec27, streak.firstRuleDay)
    }

    @Test
    fun ruleCreationDayUsesLocalTimeZone() {
        val kolkata = ZoneId.of("Asia/Kolkata")
        // 20:00 UTC on Dec 29 is 01:30 on Dec 30 in Kolkata (+05:30).
        val createdAt = epochAt(2026, 12, 29, 20, 0, zone = UTC)
        val rule = rule(dailyLimitMinutes = 30).copy(
            createdAtEpochMs = createdAt,
            updatedAtEpochMs = createdAt,
        )
        val dec29 = d(12, 29)
        val dec30 = d(12, 30)
        val usage = mapOf(
            dec29 to mapOf(instagram to 400 * 60_000L),
            dec30 to mapOf(instagram to 5 * 60_000L),
        )

        val first = StreakCalculator.firstRuleDay(emptyList(), listOf(rule), kolkata)
        assertEquals(dec30, first)
        val statuses = StreakCalculator.dayStatuses(dec29, dec30, usage, emptyList(), listOf(rule), kolkata)
        assertEquals(listOf(DayStatus.SKIPPED, DayStatus.KEPT), statuses.map { it.status })
        val streak = StreakCalculator.streakSummary(dec30, usage, emptyList(), listOf(rule), kolkata)
        assertEquals(1, streak.currentStreak)
    }

    @Test
    fun bestStreakOnlyLooksAtTrailingWindow() {
        val jan10 = d(1, 10)
        val today = d(1, 30)
        val rules = listOf(ruleFrom(d(12, 1, year = 2025), limitMinutes = 30))
        val usage = buildMap {
            // An older 8-day run falls outside the 10-day window.
            for (offset in 0..7) {
                put(jan10.plusDays(offset.toLong()), mapOf(instagram to 5 * 60_000L))
            }
            put(d(1, 18), mapOf(instagram to 100 * 60_000L))
            // Window is Jan 21..30: a 5-day run, a break, then a 4-day run through today.
            for (offset in 0..4) {
                put(d(1, 21).plusDays(offset.toLong()), mapOf(instagram to 5 * 60_000L))
            }
            put(d(1, 26), mapOf(instagram to 100 * 60_000L))
            for (offset in 0..3) {
                put(d(1, 27).plusDays(offset.toLong()), mapOf(instagram to 5 * 60_000L))
            }
        }

        val streak = StreakCalculator.streakSummary(
            today = today,
            usageByDay = usage,
            snapshots = emptyList(),
            rules = rules,
            zoneId = UTC,
            windowDays = 10,
        )
        assertEquals(4, streak.currentStreak)
        assertEquals(5, streak.bestStreak)
    }

    @Test
    fun insightsReport_aggregatesAveragesKeptDaysAndAppBreakdown() {
        val dec23 = d(12, 23)
        val dec24 = d(12, 24)
        val dec25 = d(12, 25)
        val dec26 = d(12, 26)
        val dec27 = d(12, 27)
        val dec28 = d(12, 28)
        val today = d(12, 29)
        val rules = listOf(
            ruleFrom(dec25, packageName = instagram, appName = "Instagram", limitMinutes = 60),
            ruleFrom(dec27, packageName = calendar, appName = "Calendar", limitMinutes = 30),
        )
        val usage = mapOf(
            dec23 to mapOf(instagram to 100 * 60_000L),
            dec24 to mapOf(instagram to 20 * 60_000L),
            dec25 to mapOf(instagram to 10 * 60_000L),
            dec26 to mapOf(instagram to 30 * 60_000L),
            dec27 to mapOf(instagram to 100 * 60_000L, calendar to 10 * 60_000L),
            dec28 to mapOf(instagram to 5 * 60_000L, calendar to 20 * 60_000L),
            today to mapOf(calendar to 40 * 60_000L),
        )

        val report = StreakCalculator.insightsReport(
            startDay = dec23,
            endDay = today,
            usageByDay = usage,
            snapshots = emptyList(),
            rules = rules,
            zoneId = UTC,
            appLabels = mapOf(chrome to "Chrome"),
        )

        assertEquals(7, report.days.size)
        assertEquals(
            listOf(
                DayStatus.SKIPPED,
                DayStatus.SKIPPED,
                DayStatus.KEPT,
                DayStatus.KEPT,
                DayStatus.BROKEN,
                DayStatus.KEPT,
                DayStatus.BROKEN,
            ),
            report.days.map { it.status },
        )
        assertEquals(
            listOf(100L, 20L, 10L, 30L, 110L, 25L, 40L).map { it * 60_000L },
            report.days.map { it.totalMs },
        )
        assertEquals(5, report.applicableDays)
        assertEquals(3, report.keptDays)
        assertEquals(335 * 60_000L, report.totalMs)
        assertEquals((335 * 60_000L) / 7, report.averageDailyMs)

        assertEquals(listOf(instagram, calendar), report.apps.map { it.packageName })
        val ig = report.apps.first { it.packageName == instagram }
        assertEquals("Instagram", ig.appName)
        assertEquals(265 * 60_000L, ig.totalMs)
        assertEquals((265 * 60_000L) / 7, ig.averageMs)
        assertEquals(dec23, ig.dailyUsageMs.keys.first())
        assertEquals(today, ig.dailyUsageMs.keys.last())
        assertEquals(0L, ig.dailyUsageMs[today])
        assertEquals(setOf(dec25, dec26, dec27, dec28, today), ig.dailyLimitMinutes.keys)
        assertEquals(4, ig.daysUnderLimit)
        assertEquals(1, ig.daysOverLimit)
        assertEquals(5, ig.cappedDays)
        assertEquals(60, ig.latestLimitMinutes)

        val cal = report.apps.first { it.packageName == calendar }
        assertEquals(70 * 60_000L, cal.totalMs)
        assertEquals(setOf(dec27, dec28, today), cal.dailyLimitMinutes.keys)
        assertEquals(2, cal.daysUnderLimit)
        assertEquals(1, cal.daysOverLimit)
        assertEquals(30, cal.latestLimitMinutes)
    }

    @Test
    fun appInsight_countsOnlyDaysWithACapSinceRuleCreation() {
        val dec20 = d(12, 20)
        val dec26 = d(12, 26)
        val dec27 = d(12, 27)
        val dec28 = d(12, 28)
        val today = d(12, 29)
        val rule = ruleFrom(dec26, limitMinutes = 30)
        val snapshots = listOf(
            snapshot(dec26, limitMinutes = 30, enabled = true),
            snapshot(dec27, limitMinutes = 30, enabled = true),
            snapshot(dec28, limitMinutes = 30, enabled = true),
            snapshot(today, limitMinutes = 30, enabled = false),
        )
        val usage = buildMap {
            for (offset in 0..9) {
                put(dec20.plusDays(offset.toLong()), mapOf(instagram to 10 * 60_000L))
            }
        }

        val insight = StreakCalculator.appInsight(
            packageName = instagram,
            startDay = dec20,
            endDay = today,
            usageByDay = usage,
            snapshots = snapshots,
            rules = listOf(rule),
            zoneId = UTC,
            appLabel = "Instagram",
        )
        assertEquals("Instagram", insight.appName)
        assertEquals(10, insight.dailyUsageMs.size)
        assertEquals(100 * 60_000L, insight.totalMs)
        assertEquals(10 * 60_000L, insight.averageMs)
        assertEquals(setOf(dec26, dec27, dec28), insight.dailyLimitMinutes.keys)
        assertEquals(3, insight.cappedDays)
        assertEquals(3, insight.daysUnderLimit)
        assertEquals(0, insight.daysOverLimit)
        assertEquals(30, insight.latestLimitMinutes)
    }

    @Test
    fun freshStartRuleCountsUsageFromBaselineOnStartDayOnly() {
        val today = d(12, 29)
        val freshRule = ruleFrom(today, limitMinutes = 30).copy(
            freshStartAtEpochMs = epochAt(2026, 12, 29, 18, 0),
            freshStartUsageMs = 100 * 60_000L,
        )
        val usage = mapOf(today to mapOf(instagram to 125 * 60_000L))

        // 125m raw - 100m baseline = 25m counted, under the 30m cap -> kept.
        val status = StreakCalculator.dayStatuses(today, today, usage, emptyList(), listOf(freshRule), UTC)
            .single()
        assertEquals(DayStatus.KEPT, status.status)
        val streak = StreakCalculator.streakSummary(today, usage, emptyList(), listOf(freshRule), UTC)
        assertEquals(1, streak.currentStreak)
        assertTrue(streak.todayKept == true)

        val insight = StreakCalculator.appInsight(
            packageName = instagram,
            startDay = today,
            endDay = today,
            usageByDay = usage,
            snapshots = emptyList(),
            rules = listOf(freshRule),
            zoneId = UTC,
            appLabel = "Instagram",
        )
        // Screen-time totals remain raw; only the limit comparison uses the baseline.
        assertEquals(125 * 60_000L, insight.totalMs)
        assertEquals(1, insight.daysUnderLimit)
        assertEquals(0, insight.daysOverLimit)
        assertEquals(mapOf(today to 100 * 60_000L), insight.dailyBaselineUsageMs)

        // The next day ignores the baseline and counts full-day usage.
        val nextDay = d(12, 30)
        val nextUsage = mapOf(nextDay to mapOf(instagram to 31 * 60_000L))
        val nextStatus = StreakCalculator.dayStatuses(
            nextDay,
            nextDay,
            nextUsage,
            emptyList(),
            listOf(freshRule),
            UTC,
        ).single()
        assertEquals(DayStatus.BROKEN, nextStatus.status)
    }

    @Test
    fun snapshotBaselineAppliesOnlyToItsRecordedDay() {
        val today = d(12, 29)
        val nextDay = d(12, 30)
        val snapshots = listOf(
            snapshot(today, limitMinutes = 30).copy(baselineUsageMs = 100 * 60_000L),
            snapshot(nextDay, limitMinutes = 30),
        )
        val usage = mapOf(
            today to mapOf(instagram to 125 * 60_000L),
            nextDay to mapOf(instagram to 31 * 60_000L),
        )
        val statuses = StreakCalculator.dayStatuses(
            today,
            nextDay,
            usage,
            snapshots,
            emptyList(),
            UTC,
        )
        assertEquals(listOf(DayStatus.KEPT, DayStatus.BROKEN), statuses.map { it.status })
    }

    @Test
    fun appInsights_sortByUsageAndIncludeConfiguredZeroUsageApps() {
        val today = d(12, 29)
        val rules = listOf(
            ruleFrom(d(12, 20), packageName = instagram, appName = "Instagram", limitMinutes = 60),
            ruleFrom(d(12, 20), packageName = chrome, appName = "Chrome", limitMinutes = 30),
        )
        val usage = mapOf(
            today to mapOf(
                calendar to 120 * 60_000L,
                instagram to 10 * 60_000L,
            ),
        )
        val apps = StreakCalculator.appInsights(
            startDay = today,
            endDay = today,
            usageByDay = usage,
            snapshots = emptyList(),
            rules = rules,
            zoneId = UTC,
            appLabels = mapOf(calendar to "Calendar"),
        )
        assertEquals(listOf(calendar, instagram, chrome), apps.map { it.packageName })
        assertEquals(listOf("Calendar", "Instagram", "Chrome"), apps.map { it.appName })
        assertEquals(120 * 60_000L, apps[0].totalMs)
        assertEquals(0L, apps[2].totalMs)
        assertEquals(1, apps[2].daysUnderLimit)
    }
}
