package dev.greednim.daycap.data.repository

import dev.greednim.daycap.data.db.entity.DailyLimitSnapshotEntity
import dev.greednim.daycap.data.db.entity.EmergencyPassEntity
import dev.greednim.daycap.data.db.entity.OverlayIntervalEntity
import dev.greednim.daycap.data.db.entity.ProfileEntity
import dev.greednim.daycap.data.db.entity.RuleEntity
import dev.greednim.daycap.data.db.entity.ScheduleEntity
import dev.greednim.daycap.data.db.entity.UsageDailyEntity
import dev.greednim.daycap.domain.model.DailyLimitSnapshot
import dev.greednim.daycap.domain.model.EmergencyPass
import dev.greednim.daycap.domain.model.OverlayInterval
import dev.greednim.daycap.domain.model.Profile
import dev.greednim.daycap.domain.model.Rule
import dev.greednim.daycap.domain.model.Schedule
import dev.greednim.daycap.domain.model.UsageDaily
import java.time.LocalDate

internal fun ProfileEntity.toDomain(): Profile = Profile(
    id = id,
    displayName = displayName,
    createdAtEpochMs = createdAt,
    updatedAtEpochMs = updatedAt,
    deletedAtEpochMs = deletedAt,
)

internal fun ScheduleEntity.toDomain(): Schedule = Schedule(
    id = id,
    ruleId = ruleId,
    enabled = enabled,
    startMinute = startMinute,
    endMinute = endMinute,
    daysMask = daysMask,
    createdAtEpochMs = createdAt,
    updatedAtEpochMs = updatedAt,
    deletedAtEpochMs = deletedAt,
)

internal fun RuleEntity.toDomain(schedules: List<ScheduleEntity>): Rule = Rule(
    id = id,
    profileId = profileId,
    packageName = packageName,
    appName = appName,
    enabled = enabled,
    dailyLimitMinutes = dailyLimitMinutes,
    schedules = schedules.map { it.toDomain() },
    createdAtEpochMs = createdAt,
    updatedAtEpochMs = updatedAt,
    deletedAtEpochMs = deletedAt,
    freshStartAtEpochMs = freshStartAt,
    freshStartUsageMs = freshStartUsageMs,
)

internal fun DailyLimitSnapshotEntity.toDomain(): DailyLimitSnapshot = DailyLimitSnapshot(
    profileId = profileId,
    day = LocalDate.parse(day),
    packageName = packageName,
    limitMinutes = limitMinutes,
    enabled = enabled,
    createdAtEpochMs = createdAt,
    updatedAtEpochMs = updatedAt,
    baselineUsageMs = baselineUsageMs,
)

internal fun UsageDailyEntity.toDomain(): UsageDaily = UsageDaily(
    profileId = profileId,
    day = LocalDate.parse(day),
    packageName = packageName,
    usageMs = usageMs,
    overlayMs = overlayMs,
    updatedAtEpochMs = updatedAt,
)

internal fun OverlayIntervalEntity.toDomain(): OverlayInterval = OverlayInterval(
    id = id,
    profileId = profileId,
    packageName = packageName,
    startedAtEpochMs = startedAt,
    endedAtEpochMs = endedAt,
)

internal fun EmergencyPassEntity.toDomain(): EmergencyPass = EmergencyPass(
    id = id,
    profileId = profileId,
    packageName = packageName,
    day = LocalDate.parse(day),
    grantedAtEpochMs = grantedAt,
    expiresAtEpochMs = expiresAt,
)
