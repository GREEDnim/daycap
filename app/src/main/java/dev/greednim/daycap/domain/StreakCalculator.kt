package dev.greednim.daycap.domain

import dev.greednim.daycap.domain.model.DailyLimitSnapshot
import dev.greednim.daycap.domain.model.Rule
import java.time.LocalDate
import java.time.ZoneId

enum class DayStatus {
    KEPT,
    BROKEN,
    SKIPPED,
}

data class DayStreak(
    val day: LocalDate,
    val status: DayStatus,
)

data class StreakSummary(
    val currentStreak: Int,
    val bestStreak: Int,
    val todayKept: Boolean?,
    val firstRuleDay: LocalDate?,
    /** Today's day status; SKIPPED means no daily limit is active today. */
    val todayStatus: DayStatus? = null,
) {
    val hasStarted: Boolean get() = todayKept != null

    val todayExempt: Boolean get() = hasStarted && todayStatus == DayStatus.SKIPPED
}

data class InsightsDay(
    val day: LocalDate,
    val totalMs: Long,
    val status: DayStatus,
)

data class AppUsageInsight(
    val packageName: String,
    val appName: String,
    val totalMs: Long,
    val averageMs: Long,
    val dailyUsageMs: Map<LocalDate, Long>,
    val dailyLimitMinutes: Map<LocalDate, Int>,
    val daysUnderLimit: Int,
    val daysOverLimit: Int,
    val latestLimitMinutes: Int?,
    /** Raw usage already consumed when a fresh-start rule began, by day. */
    val dailyBaselineUsageMs: Map<LocalDate, Long> = emptyMap(),
    /** True when a rule exists for this app, even if only quiet hours are set. */
    val hasRule: Boolean = false,
) {
    val cappedDays: Int get() = daysUnderLimit + daysOverLimit
}

data class InsightsReport(
    val startDay: LocalDate,
    val endDay: LocalDate,
    val days: List<InsightsDay>,
    val totalMs: Long,
    val averageDailyMs: Long,
    val keptDays: Int,
    val applicableDays: Int,
    val apps: List<AppUsageInsight>,
)

/**
 * Pure streak and insights math.
 *
 * A day is kept when every enabled rule with a daily cap that existed on that
 * day is at or under its limit (usageMs <= limitMinutes * 60_000). Days before
 * the first capped rule was created are skipped. Schedules never affect the
 * streak, and emergency-pass usage already lives inside usageMs, so a pass day
 * that goes over the cap breaks the day.
 */
object StreakCalculator {
    const val BEST_STREAK_WINDOW_DAYS = 60
    const val MS_PER_MINUTE = 60_000L

    fun firstRuleDay(
        snapshots: List<DailyLimitSnapshot>,
        rules: List<Rule>,
        zoneId: ZoneId,
    ): LocalDate? {
        var earliest: LocalDate? = null
        for (snapshot in snapshots) {
            if (snapshot.enabled && snapshot.limitMinutes > 0) {
                earliest = earliest?.let { minOf(it, snapshot.day) } ?: snapshot.day
            }
        }
        for (rule in rules) {
            if (rule.enabled && rule.dailyLimitMinutes > 0) {
                val day = TimeMath.localDateAt(rule.createdAtEpochMs, zoneId)
                earliest = earliest?.let { minOf(it, day) } ?: day
            }
        }
        return earliest
    }

    /** Effective enabled daily caps (package -> minutes) for one local day. */
    fun effectiveDailyLimits(
        day: LocalDate,
        snapshots: List<DailyLimitSnapshot>,
        rules: List<Rule>,
        zoneId: ZoneId,
    ): Map<String, Int> {
        val daySnapshots = snapshots
            .filter { it.day == day }
            .associateBy { it.packageName }
        return effectiveLimits(day, daySnapshots, rules, zoneId)
            .mapValues { (_, limit) -> limit.minutes }
    }

    /** Per-day kept/broken/skipped status for [startDay]..[endDay] inclusive. */
    fun dayStatuses(
        startDay: LocalDate,
        endDay: LocalDate,
        usageByDay: Map<LocalDate, Map<String, Long>>,
        snapshots: List<DailyLimitSnapshot>,
        rules: List<Rule>,
        zoneId: ZoneId,
    ): List<DayStreak> {
        if (endDay.isBefore(startDay)) return emptyList()
        val firstDay = firstRuleDay(snapshots, rules, zoneId)
        val snapshotsByDay = snapshots
            .groupBy { it.day }
            .mapValues { (_, rows) -> rows.associateBy { it.packageName } }

        val result = ArrayList<DayStreak>()
        var day = startDay
        while (!day.isAfter(endDay)) {
            val status = if (firstDay == null || day.isBefore(firstDay)) {
                DayStatus.SKIPPED
            } else {
                val limits = effectiveLimits(day, snapshotsByDay[day].orEmpty(), rules, zoneId)
                if (limits.isEmpty()) {
                    // A day with no enabled daily limit cannot be kept or broken;
                    // paused/removed rules must not grow or reset the streak.
                    DayStatus.SKIPPED
                } else {
                    val usage = usageByDay[day].orEmpty()
                    val overLimit = limits.any { (packageName, limit) ->
                        UsageBaseline.countedUsageMs(
                            rawUsageMs = usage[packageName] ?: 0L,
                            baselineUsageMs = limit.baselineUsageMs,
                        ) > limit.minutes.toLong() * MS_PER_MINUTE
                    }
                    if (overLimit) DayStatus.BROKEN else DayStatus.KEPT
                }
            }
            result += DayStreak(day = day, status = status)
            day = day.plusDays(1)
        }
        return result
    }

    /**
     * Current streak ending today and best run inside the trailing [windowDays]
     * window (60 days by default). Today counts while under every limit.
     */
    fun streakSummary(
        today: LocalDate,
        usageByDay: Map<LocalDate, Map<String, Long>>,
        snapshots: List<DailyLimitSnapshot>,
        rules: List<Rule>,
        zoneId: ZoneId,
        windowDays: Int = BEST_STREAK_WINDOW_DAYS,
    ): StreakSummary {
        val window = windowDays.coerceAtLeast(1)
        val windowStart = today.minusDays((window - 1).toLong())
        val firstDay = firstRuleDay(snapshots, rules, zoneId)
        if (firstDay == null || firstDay.isAfter(today)) {
            return StreakSummary(
                currentStreak = 0,
                bestStreak = 0,
                todayKept = null,
                firstRuleDay = firstDay,
                todayStatus = null,
            )
        }

        val statuses = dayStatuses(windowStart, today, usageByDay, snapshots, rules, zoneId)
        var current = 0
        for (index in statuses.indices.reversed()) {
            if (statuses[index].status == DayStatus.KEPT) current++ else break
        }
        var best = 0
        var run = 0
        for (status in statuses) {
            if (status.status == DayStatus.KEPT) {
                run++
                if (run > best) best = run
            } else {
                run = 0
            }
        }
        val todayStatus = statuses.lastOrNull()?.status
        return StreakSummary(
            currentStreak = current,
            bestStreak = best,
            todayKept = todayStatus == DayStatus.KEPT,
            firstRuleDay = firstDay,
            todayStatus = todayStatus,
        )
    }

    /** Aggregated report for the insights screen over [startDay]..[endDay]. */
    fun insightsReport(
        startDay: LocalDate,
        endDay: LocalDate,
        usageByDay: Map<LocalDate, Map<String, Long>>,
        snapshots: List<DailyLimitSnapshot>,
        rules: List<Rule>,
        zoneId: ZoneId,
        appLabels: Map<String, String> = emptyMap(),
    ): InsightsReport {
        val days = dayRange(startDay, endDay)
        if (days.isEmpty()) {
            return InsightsReport(
                startDay = startDay,
                endDay = endDay,
                days = emptyList(),
                totalMs = 0L,
                averageDailyMs = 0L,
                keptDays = 0,
                applicableDays = 0,
                apps = emptyList(),
            )
        }

        val statuses = dayStatuses(startDay, endDay, usageByDay, snapshots, rules, zoneId)
        val reportDays = days.mapIndexed { index, day ->
            val totalMs = usageByDay[day].orEmpty().values.sumOf { it.coerceAtLeast(0L) }
            InsightsDay(day = day, totalMs = totalMs, status = statuses[index].status)
        }
        val totalMs = reportDays.sumOf { it.totalMs }
        val context = InsightContext(
            days = days,
            usageByDay = usageByDay,
            snapshotsByDay = snapshots
                .groupBy { it.day }
                .mapValues { (_, rows) -> rows.associateBy { it.packageName } },
            rules = rules,
            zoneId = zoneId,
            appLabels = appLabels,
        )
        return InsightsReport(
            startDay = startDay,
            endDay = endDay,
            days = reportDays,
            totalMs = totalMs,
            averageDailyMs = totalMs / reportDays.size,
            keptDays = reportDays.count { it.status == DayStatus.KEPT },
            applicableDays = reportDays.count { it.status != DayStatus.SKIPPED },
            apps = buildAppInsights(context),
        )
    }

    /** Per-app breakdown sorted by total usage in the range. */
    fun appInsights(
        startDay: LocalDate,
        endDay: LocalDate,
        usageByDay: Map<LocalDate, Map<String, Long>>,
        snapshots: List<DailyLimitSnapshot>,
        rules: List<Rule>,
        zoneId: ZoneId,
        appLabels: Map<String, String> = emptyMap(),
    ): List<AppUsageInsight> {
        val days = dayRange(startDay, endDay)
        if (days.isEmpty()) return emptyList()
        val context = InsightContext(
            days = days,
            usageByDay = usageByDay,
            snapshotsByDay = snapshots
                .groupBy { it.day }
                .mapValues { (_, rows) -> rows.associateBy { it.packageName } },
            rules = rules,
            zoneId = zoneId,
            appLabels = appLabels,
        )
        return buildAppInsights(context)
    }

    /** Per-app detail for a single package over [startDay]..[endDay]. */
    fun appInsight(
        packageName: String,
        startDay: LocalDate,
        endDay: LocalDate,
        usageByDay: Map<LocalDate, Map<String, Long>>,
        snapshots: List<DailyLimitSnapshot>,
        rules: List<Rule>,
        zoneId: ZoneId,
        appLabel: String? = null,
    ): AppUsageInsight {
        val days = dayRange(startDay, endDay)
        val context = InsightContext(
            days = days,
            usageByDay = usageByDay,
            snapshotsByDay = snapshots
                .groupBy { it.day }
                .mapValues { (_, rows) -> rows.associateBy { it.packageName } },
            rules = rules,
            zoneId = zoneId,
            appLabels = if (appLabel != null) mapOf(packageName to appLabel) else emptyMap(),
        )
        return buildAppInsight(context, packageName)
    }

    private fun buildAppInsights(context: InsightContext): List<AppUsageInsight> {
        val packages = linkedSetOf<String>()
        for (day in context.days) {
            context.usageByDay[day].orEmpty().forEach { (packageName, usageMs) ->
                if (usageMs > 0L) packages += packageName
            }
        }
        // Configured apps with zero usage still deserve a row on the insights screen.
        context.rules.forEach { packages += it.packageName }
        return packages
            .map { buildAppInsight(context, it) }
            .sortedWith(
                compareByDescending<AppUsageInsight> { it.totalMs }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.appName }
                    .thenBy { it.packageName },
            )
    }

    private fun buildAppInsight(
        context: InsightContext,
        packageName: String,
    ): AppUsageInsight {
        val dailyUsage = linkedMapOf<LocalDate, Long>()
        val dailyLimits = linkedMapOf<LocalDate, Int>()
        val dailyBaselines = linkedMapOf<LocalDate, Long>()
        for (day in context.days) {
            dailyUsage[day] = (context.usageByDay[day]?.get(packageName) ?: 0L).coerceAtLeast(0L)
            val limits = effectiveLimits(
                day = day,
                daySnapshots = context.snapshotsByDay[day].orEmpty(),
                rules = context.rules,
                zoneId = context.zoneId,
            )
            limits[packageName]?.let { limit ->
                dailyLimits[day] = limit.minutes
                if (limit.baselineUsageMs > 0L) dailyBaselines[day] = limit.baselineUsageMs
            }
        }
        val totalMs = dailyUsage.values.sum()
        var under = 0
        var over = 0
        for ((day, limitMinutes) in dailyLimits) {
            val countedUsageMs = UsageBaseline.countedUsageMs(
                rawUsageMs = dailyUsage[day] ?: 0L,
                baselineUsageMs = dailyBaselines[day] ?: 0L,
            )
            if (countedUsageMs <= limitMinutes.toLong() * MS_PER_MINUTE) under++ else over++
        }
        val label = context.appLabels[packageName]
            ?: context.rules.firstOrNull { it.packageName == packageName }?.appName
            ?: packageName
        return AppUsageInsight(
            packageName = packageName,
            appName = label,
            totalMs = totalMs,
            averageMs = if (context.days.isEmpty()) 0L else totalMs / context.days.size,
            dailyUsageMs = dailyUsage,
            dailyLimitMinutes = dailyLimits,
            daysUnderLimit = under,
            daysOverLimit = over,
            latestLimitMinutes = dailyLimits.values.lastOrNull(),
            dailyBaselineUsageMs = dailyBaselines,
            hasRule = context.rules.any { it.packageName == packageName },
        )
    }

    private fun effectiveLimits(
        day: LocalDate,
        daySnapshots: Map<String, DailyLimitSnapshot>,
        rules: List<Rule>,
        zoneId: ZoneId,
    ): Map<String, EffectiveLimit> {
        val limits = linkedMapOf<String, EffectiveLimit>()
        for ((packageName, snapshot) in daySnapshots) {
            if (snapshot.enabled && snapshot.limitMinutes > 0) {
                limits[packageName] = EffectiveLimit(
                    minutes = snapshot.limitMinutes,
                    baselineUsageMs = snapshot.baselineUsageMs.coerceAtLeast(0L),
                )
            }
        }
        for (rule in rules) {
            if (daySnapshots.containsKey(rule.packageName)) continue
            if (!rule.enabled || rule.dailyLimitMinutes <= 0) continue
            val createdDay = TimeMath.localDateAt(rule.createdAtEpochMs, zoneId)
            if (!createdDay.isAfter(day)) {
                limits[rule.packageName] = EffectiveLimit(
                    minutes = rule.dailyLimitMinutes,
                    baselineUsageMs = if (UsageBaseline.isActiveOn(rule, day, zoneId)) {
                        rule.freshStartUsageMs.coerceAtLeast(0L)
                    } else {
                        0L
                    },
                )
            }
        }
        return limits
    }

    private fun dayRange(startDay: LocalDate, endDay: LocalDate): List<LocalDate> {
        if (endDay.isBefore(startDay)) return emptyList()
        val days = ArrayList<LocalDate>()
        var day = startDay
        while (!day.isAfter(endDay)) {
            days += day
            day = day.plusDays(1)
        }
        return days
    }

    private data class EffectiveLimit(
        val minutes: Int,
        val baselineUsageMs: Long,
    )

    private class InsightContext(
        val days: List<LocalDate>,
        val usageByDay: Map<LocalDate, Map<String, Long>>,
        val snapshotsByDay: Map<LocalDate, Map<String, DailyLimitSnapshot>>,
        val rules: List<Rule>,
        val zoneId: ZoneId,
        val appLabels: Map<String, String>,
    )
}
