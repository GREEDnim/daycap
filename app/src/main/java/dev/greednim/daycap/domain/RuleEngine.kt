package dev.greednim.daycap.domain

import dev.greednim.daycap.domain.model.BlockDecision
import dev.greednim.daycap.domain.model.EmergencyPass
import dev.greednim.daycap.domain.model.Rule
import java.time.ZoneId

data class EvaluationInput(
    val packageName: String,
    val nowEpochMs: Long,
    val zoneId: ZoneId,
    val rules: List<Rule>,
    val todayUsageMs: Long,
    val activePass: EmergencyPass? = null,
)

/**
 * Pure enforcement policy. No clocks, no Android APIs, no persistence.
 *
 * Order matters: schedules never yield to an emergency pass; a pass only
 * bypasses a daily limit while it is active for the same package.
 */
class RuleEngine(
    private val nonBlockablePackages: Set<String> = emptySet(),
) {
    fun evaluate(input: EvaluationInput): BlockDecision {
        val packageName = input.packageName
        if (packageName.isBlank() || packageName in nonBlockablePackages) return BlockDecision.Allow

        val rule = input.rules.firstOrNull {
            it.packageName == packageName && it.enabled && it.deletedAtEpochMs == null
        } ?: return BlockDecision.Allow

        val activeSchedule = rule.schedules.firstOrNull {
            ScheduleMath.isActive(it, input.nowEpochMs, input.zoneId)
        }
        if (activeSchedule != null) {
            return BlockDecision.BlockSchedule(
                packageName = packageName,
                appName = rule.appName,
                endsAtEpochMs = ScheduleMath.activeEndEpochMs(
                    activeSchedule,
                    input.nowEpochMs,
                    input.zoneId,
                ),
            )
        }

        if (rule.dailyLimitMinutes > 0) {
            val limitMs = rule.dailyLimitMinutes.toLong() * 60_000L
            val usageMs = UsageBaseline.countedUsageMs(
                rule = rule,
                rawUsageMs = input.todayUsageMs,
                nowEpochMs = input.nowEpochMs,
                zoneId = input.zoneId,
            )
            if (usageMs >= limitMs) {
                val pass = input.activePass
                val passApplies = pass != null &&
                    pass.packageName == packageName &&
                    pass.isActiveAt(input.nowEpochMs)
                if (!passApplies) {
                    return BlockDecision.BlockLimit(
                        packageName = packageName,
                        appName = rule.appName,
                        limitMinutes = rule.dailyLimitMinutes,
                        usageMs = usageMs,
                    )
                }
            }
        }

        return BlockDecision.Allow
    }
}
