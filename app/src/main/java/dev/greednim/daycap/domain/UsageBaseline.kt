package dev.greednim.daycap.domain

import dev.greednim.daycap.domain.model.Rule
import java.time.LocalDate
import java.time.ZoneId

/**
 * "Start counting from now" support for daily limits.
 *
 * A rule may carry a fresh-start timestamp and the raw usage already accumulated
 * at that moment. The baseline only applies on the local day it was set; from
 * the next day the rule counts the full day like any other rule.
 */
object UsageBaseline {
    fun isActive(rule: Rule, nowEpochMs: Long, zoneId: ZoneId): Boolean {
        val freshAt = rule.freshStartAtEpochMs ?: return false
        return TimeMath.localDateAt(freshAt, zoneId) == TimeMath.localDateAt(nowEpochMs, zoneId)
    }

    fun isActiveOn(rule: Rule, day: LocalDate, zoneId: ZoneId): Boolean {
        val freshAt = rule.freshStartAtEpochMs ?: return false
        return TimeMath.localDateAt(freshAt, zoneId) == day
    }

    /** Counted usage after subtracting the day's fresh-start baseline. */
    fun countedUsageMs(rawUsageMs: Long, baselineUsageMs: Long): Long =
        (rawUsageMs.coerceAtLeast(0L) - baselineUsageMs.coerceAtLeast(0L)).coerceAtLeast(0L)

    fun countedUsageMs(
        rule: Rule,
        rawUsageMs: Long,
        nowEpochMs: Long,
        zoneId: ZoneId,
    ): Long = if (isActive(rule, nowEpochMs, zoneId)) {
        countedUsageMs(rawUsageMs, rule.freshStartUsageMs)
    } else {
        rawUsageMs.coerceAtLeast(0L)
    }
}
