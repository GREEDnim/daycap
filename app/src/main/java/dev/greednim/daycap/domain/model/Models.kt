package dev.greednim.daycap.domain.model

import java.time.LocalDate
import java.time.ZoneId

/** Local profile identity. Future login links an account to this row. */
data class Profile(
    val id: String,
    val displayName: String?,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val deletedAtEpochMs: Long? = null,
) {
    init {
        require(id.isNotBlank()) { "Profile id must not be blank" }
    }
}

/**
 * One quiet-hour window for a rule.
 *
 * [startMinute] and [endMinute] are minutes since local midnight (0..1439).
 * [daysMask] uses bit 0 = Monday through bit 6 = Sunday. The mask selects the
 * day a window starts on, so an overnight window (e.g. 22:00–07:00 Monday)
 * continues into Tuesday morning.
 */
data class Schedule(
    val id: String,
    val ruleId: String,
    val enabled: Boolean,
    val startMinute: Int,
    val endMinute: Int,
    val daysMask: Int,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val deletedAtEpochMs: Long? = null,
) {
    init {
        require(id.isNotBlank()) { "Schedule id must not be blank" }
        require(ruleId.isNotBlank()) { "Rule id must not be blank" }
        ScheduleValidation.validate(startMinute, endMinute, daysMask)
    }
}

/** Input for creating or replacing a rule's schedule without ids. */
data class ScheduleDraft(
    val enabled: Boolean,
    val startMinute: Int,
    val endMinute: Int,
    val daysMask: Int,
) {
    init {
        ScheduleValidation.validate(startMinute, endMinute, daysMask)
    }
}

internal object ScheduleValidation {
    const val ALL_DAYS_MASK = 0b111_1111

    fun validate(startMinute: Int, endMinute: Int, daysMask: Int) {
        require(startMinute in 0..1439) { "startMinute must be in 0..1439, was $startMinute" }
        require(endMinute in 0..1439) { "endMinute must be in 0..1439, was $endMinute" }
        require(startMinute != endMinute) {
            "startMinute and endMinute must differ; zero-length or all-day windows are not supported"
        }
        require(daysMask != 0 && daysMask and ALL_DAYS_MASK == daysMask) {
            "daysMask must select at least one day and contain no unknown bits, was $daysMask"
        }
    }
}

data class Rule(
    val id: String,
    val profileId: String,
    val packageName: String,
    val appName: String,
    val enabled: Boolean,
    val dailyLimitMinutes: Int,
    val schedules: List<Schedule> = emptyList(),
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val deletedAtEpochMs: Long? = null,
    /** When "start counting from now" was set; ignored once the local day changes. */
    val freshStartAtEpochMs: Long? = null,
    /** Raw usage already consumed today when [freshStartAtEpochMs] was recorded. */
    val freshStartUsageMs: Long = 0L,
) {
    init {
        require(id.isNotBlank()) { "Rule id must not be blank" }
        require(profileId.isNotBlank()) { "Profile id must not be blank" }
        require(packageName.isNotBlank()) { "packageName must not be blank" }
        require(appName.isNotBlank()) { "appName must not be blank" }
        require(dailyLimitMinutes >= 0) { "dailyLimitMinutes must be >= 0" }
        require(freshStartUsageMs >= 0L) { "freshStartUsageMs must be >= 0" }
    }

    /** True when this rule can actually block: a daily limit or an enabled quiet-hour window. */
    val hasActiveEnforcement: Boolean
        get() = enabled && deletedAtEpochMs == null &&
            (dailyLimitMinutes > 0 || schedules.any { it.enabled && it.deletedAtEpochMs == null })
}

/** Fixed-duration daily-limit bypass. Schedules are never bypassed. */
data class EmergencyPass(
    val id: String,
    val profileId: String,
    val packageName: String,
    val day: LocalDate,
    val grantedAtEpochMs: Long,
    val expiresAtEpochMs: Long,
) {
    init {
        require(id.isNotBlank()) { "Pass id must not be blank" }
        require(profileId.isNotBlank()) { "Profile id must not be blank" }
        require(packageName.isNotBlank()) { "packageName must not be blank" }
        require(expiresAtEpochMs > grantedAtEpochMs) { "Pass must expire after it is granted" }
    }

    fun isActiveAt(nowEpochMs: Long): Boolean =
        nowEpochMs >= grantedAtEpochMs && nowEpochMs < expiresAtEpochMs

    companion object {
        const val DURATION_MS: Long = 5 * 60_000L
    }
}

data class DailyLimitSnapshot(
    val profileId: String,
    val day: LocalDate,
    val packageName: String,
    val limitMinutes: Int,
    val enabled: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    /** Usage already consumed when a fresh-start rule began on this day. */
    val baselineUsageMs: Long = 0L,
)

data class UsageDaily(
    val profileId: String,
    val day: LocalDate,
    val packageName: String,
    val usageMs: Long,
    val overlayMs: Long,
    val updatedAtEpochMs: Long,
)

data class OverlayInterval(
    val id: Long,
    val profileId: String,
    val packageName: String,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long?,
)

sealed interface BlockDecision {
    val isBlocked: Boolean get() = this !is Allow

    data object Allow : BlockDecision

    data class BlockLimit(
        val packageName: String,
        val appName: String,
        val limitMinutes: Int,
        val usageMs: Long,
    ) : BlockDecision

    data class BlockSchedule(
        val packageName: String,
        val appName: String,
        val endsAtEpochMs: Long? = null,
    ) : BlockDecision
}

enum class BlockPresentation {
    OVERLAY,
    STRICT_BLOCK_ACTIVITY,
    STRICT_AUTO_HOME,
    STRICT_OVERLAY_FALLBACK,
}
