package dev.greednim.daycap.domain

import dev.greednim.daycap.domain.model.EmergencyPass
import dev.greednim.daycap.domain.model.Rule
import dev.greednim.daycap.domain.model.Schedule
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

internal val UTC: ZoneId = ZoneId.of("UTC")

internal fun epochAt(
    year: Int,
    month: Int,
    day: Int,
    hour: Int,
    minute: Int,
    second: Int = 0,
    zone: ZoneId = UTC,
): Long = ZonedDateTime.of(year, month, day, hour, minute, second, 0, zone)
    .toInstant()
    .toEpochMilli()

internal fun schedule(
    startMinute: Int,
    endMinute: Int,
    vararg days: DayOfWeek,
    enabled: Boolean = true,
    id: String = "schedule-1",
    ruleId: String = "rule-1",
): Schedule = Schedule(
    id = id,
    ruleId = ruleId,
    enabled = enabled,
    startMinute = startMinute,
    endMinute = endMinute,
    daysMask = ScheduleMath.daysMaskOf(*days),
    createdAtEpochMs = 0L,
    updatedAtEpochMs = 0L,
)

internal fun rule(
    packageName: String = "com.instagram.android",
    appName: String = "Instagram",
    enabled: Boolean = true,
    dailyLimitMinutes: Int = 30,
    schedules: List<Schedule> = emptyList(),
    id: String = "rule-1",
    deletedAtEpochMs: Long? = null,
): Rule = Rule(
    id = id,
    profileId = "profile-1",
    packageName = packageName,
    appName = appName,
    enabled = enabled,
    dailyLimitMinutes = dailyLimitMinutes,
    schedules = schedules,
    createdAtEpochMs = 0L,
    updatedAtEpochMs = 0L,
    deletedAtEpochMs = deletedAtEpochMs,
)

internal fun pass(
    packageName: String = "com.instagram.android",
    grantedAtEpochMs: Long,
    expiresAtEpochMs: Long,
    day: LocalDate = LocalDate.of(2026, 12, 28),
): EmergencyPass = EmergencyPass(
    id = "pass-1",
    profileId = "profile-1",
    packageName = packageName,
    day = day,
    grantedAtEpochMs = grantedAtEpochMs,
    expiresAtEpochMs = expiresAtEpochMs,
)
