package dev.greednim.daycap.domain

import dev.greednim.daycap.domain.model.EmergencyPass
import dev.greednim.daycap.domain.model.Rule
import java.time.ZoneId

data class BoundaryInput(
    val packageName: String,
    val nowEpochMs: Long,
    val zoneId: ZoneId,
    val rule: Rule?,
    val todayUsageMs: Long,
    val activePass: EmergencyPass? = null,
)

/**
 * Computes the next instant at which the current foreground decision could
 * change: daily allowance exhaustion, schedule start/end, pass expiry, or
 * local midnight. The service arms one exact timer for this instant.
 */
object BoundaryScheduler {
    fun nextBoundaryEpochMs(input: BoundaryInput): Long {
        val now = input.nowEpochMs
        val candidates = mutableListOf<Long>()

        candidates += TimeMath.nextMidnightEpochMs(now, input.zoneId)

        val rule = input.rule?.takeIf { it.enabled && it.deletedAtEpochMs == null }
        if (rule != null) {
            for (schedule in rule.schedules) {
                if (!schedule.enabled || schedule.deletedAtEpochMs != null) continue
                ScheduleMath.nextTransitionEpochMs(schedule, now, input.zoneId)?.let(candidates::add)
            }

            if (rule.dailyLimitMinutes > 0) {
                val limitMs = rule.dailyLimitMinutes.toLong() * 60_000L
                val remainingMs = limitMs - input.todayUsageMs
                if (remainingMs > 0) candidates += now + remainingMs
            }
        }

        val pass = input.activePass
        if (pass != null && pass.packageName == input.packageName && pass.isActiveAt(now)) {
            candidates += pass.expiresAtEpochMs
        }

        return candidates.filter { it > now }.min()
    }
}
