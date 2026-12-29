package dev.greednim.daycap.data.repository

import androidx.room.withTransaction
import dev.greednim.daycap.data.db.DaycapDatabase
import dev.greednim.daycap.data.db.entity.DailyLimitSnapshotEntity
import dev.greednim.daycap.data.db.entity.RuleEntity
import dev.greednim.daycap.data.db.entity.ScheduleEntity
import dev.greednim.daycap.domain.TimeMath
import dev.greednim.daycap.domain.model.DailyLimitSnapshot
import dev.greednim.daycap.domain.model.Rule
import dev.greednim.daycap.domain.model.ScheduleDraft
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * Owns rule + schedule writes and keeps today's daily-limit snapshot in sync.
 * All multi-table writes run in one Room transaction.
 */
class RuleRepository(
    private val db: DaycapDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
    private val uuid: () -> String = { UUID.randomUUID().toString() },
) {
    private val ruleDao = db.ruleDao()
    private val scheduleDao = db.scheduleDao()
    private val snapshotDao = db.dailyLimitSnapshotDao()

    fun observeRules(profileId: String): Flow<List<Rule>> = combine(
        ruleDao.observeActive(profileId),
        scheduleDao.observeActiveForProfile(profileId),
    ) { rules, schedules ->
        val schedulesByRule = schedules.groupBy { it.ruleId }
        rules.map { entity -> entity.toDomain(schedulesByRule[entity.id].orEmpty()) }
    }

    suspend fun getActiveRules(profileId: String): List<Rule> {
        val rules = ruleDao.getActive(profileId)
        val schedulesByRule = scheduleDao.getActiveForProfile(profileId).groupBy { it.ruleId }
        return rules.map { entity -> entity.toDomain(schedulesByRule[entity.id].orEmpty()) }
    }

    suspend fun getRuleForPackage(profileId: String, packageName: String): Rule? {
        val rule = ruleDao.getActiveByPackage(profileId, packageName) ?: return null
        return rule.toDomain(scheduleDao.getActiveForRule(rule.id))
    }

    /**
     * Creates or revives the rule for [packageName], replaces its v1 schedule
     * with [schedule] (or removes it when null), and records today's snapshot.
     *
     * When [startFromNow] is true the daily limit ignores usage already
     * accumulated today ([currentUsageMs]) until the next local midnight. On an
     * existing rule that already has an active fresh baseline today, the
     * original baseline is preserved instead of resetting it.
     */
    suspend fun saveRule(
        profileId: String,
        packageName: String,
        appName: String,
        enabled: Boolean,
        dailyLimitMinutes: Int,
        schedule: ScheduleDraft?,
        today: LocalDate,
        nowMs: Long = clock(),
        startFromNow: Boolean = false,
        currentUsageMs: Long = 0L,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Rule = db.withTransaction {
        require(profileId.isNotBlank()) { "profileId must not be blank" }
        require(packageName.isNotBlank()) { "packageName must not be blank" }
        require(appName.isNotBlank()) { "appName must not be blank" }
        require(dailyLimitMinutes >= 0) { "dailyLimitMinutes must be >= 0" }
        val dayKey = today.toString()

        val existingRule = ruleDao.getByPackageIncludingDeleted(profileId, packageName)
        val existingFreshActiveToday = existingRule != null &&
            existingRule.deletedAt == null &&
            existingRule.freshStartAt?.let { TimeMath.localDateAt(it, zoneId) == today } == true
        val hasDailyLimit = dailyLimitMinutes > 0
        val freshStartAt: Long?
        val freshStartUsageMs: Long
        when {
            !hasDailyLimit -> {
                freshStartAt = null
                freshStartUsageMs = 0L
            }
            startFromNow && existingFreshActiveToday -> {
                freshStartAt = existingRule?.freshStartAt
                freshStartUsageMs = existingRule?.freshStartUsageMs?.coerceAtLeast(0L) ?: 0L
            }
            startFromNow -> {
                freshStartAt = nowMs
                freshStartUsageMs = currentUsageMs.coerceAtLeast(0L)
            }
            else -> {
                freshStartAt = null
                freshStartUsageMs = 0L
            }
        }

        val ruleEntity = if (existingRule == null) {
            RuleEntity(
                id = uuid(),
                profileId = profileId,
                packageName = packageName,
                appName = appName,
                enabled = enabled,
                dailyLimitMinutes = dailyLimitMinutes,
                createdAt = nowMs,
                updatedAt = nowMs,
                deletedAt = null,
                freshStartAt = freshStartAt,
                freshStartUsageMs = freshStartUsageMs,
            ).also { ruleDao.insert(it) }
        } else {
            existingRule.copy(
                appName = appName,
                enabled = enabled,
                dailyLimitMinutes = dailyLimitMinutes,
                updatedAt = nowMs,
                deletedAt = null,
                freshStartAt = freshStartAt,
                freshStartUsageMs = freshStartUsageMs,
            ).also { ruleDao.update(it) }
        }

        val existingSchedules = scheduleDao.getAllForRule(ruleEntity.id)
        val activeSchedules = existingSchedules.filter { it.deletedAt == null }
        val activeScheduleEntities: List<ScheduleEntity>

        if (schedule == null) {
            activeSchedules.forEach {
                scheduleDao.update(it.copy(deletedAt = nowMs, updatedAt = nowMs))
            }
            activeScheduleEntities = emptyList()
        } else if (activeSchedules.isNotEmpty()) {
            val primary = activeSchedules.first().copy(
                enabled = schedule.enabled,
                startMinute = schedule.startMinute,
                endMinute = schedule.endMinute,
                daysMask = schedule.daysMask,
                updatedAt = nowMs,
                deletedAt = null,
            )
            scheduleDao.update(primary)
            activeSchedules.drop(1).forEach {
                scheduleDao.update(it.copy(deletedAt = nowMs, updatedAt = nowMs))
            }
            activeScheduleEntities = listOf(primary)
        } else {
            val tombstone = existingSchedules.firstOrNull()
            val entity = if (tombstone != null) {
                tombstone.copy(
                    enabled = schedule.enabled,
                    startMinute = schedule.startMinute,
                    endMinute = schedule.endMinute,
                    daysMask = schedule.daysMask,
                    updatedAt = nowMs,
                    deletedAt = null,
                ).also { scheduleDao.update(it) }
            } else {
                ScheduleEntity(
                    id = uuid(),
                    ruleId = ruleEntity.id,
                    enabled = schedule.enabled,
                    startMinute = schedule.startMinute,
                    endMinute = schedule.endMinute,
                    daysMask = schedule.daysMask,
                    createdAt = nowMs,
                    updatedAt = nowMs,
                    deletedAt = null,
                ).also { scheduleDao.insert(it) }
            }
            activeScheduleEntities = listOf(entity)
        }

        val existingSnapshot = snapshotDao.get(profileId, dayKey, packageName)
        snapshotDao.upsert(
            DailyLimitSnapshotEntity(
                profileId = profileId,
                day = dayKey,
                packageName = packageName,
                limitMinutes = dailyLimitMinutes,
                enabled = enabled,
                createdAt = existingSnapshot?.createdAt ?: nowMs,
                updatedAt = nowMs,
                baselineUsageMs = if (freshStartAt != null) freshStartUsageMs else 0L,
            ),
        )
        snapshotDao.deleteAfter(profileId, dayKey, packageName)

        ruleEntity.toDomain(activeScheduleEntities)
    }

    suspend fun deleteRule(
        profileId: String,
        ruleId: String,
        today: LocalDate,
        nowMs: Long = clock(),
    ) {
        db.withTransaction {
            val rule = ruleDao.getActiveById(ruleId) ?: return@withTransaction
            require(rule.profileId == profileId) { "Rule does not belong to profile $profileId" }

            ruleDao.update(rule.copy(deletedAt = nowMs, updatedAt = nowMs))
            scheduleDao.getAllForRule(ruleId)
                .filter { it.deletedAt == null }
                .forEach { scheduleDao.update(it.copy(deletedAt = nowMs, updatedAt = nowMs)) }

            val dayKey = today.toString()
            val existingSnapshot = snapshotDao.get(profileId, dayKey, rule.packageName)
            snapshotDao.upsert(
                DailyLimitSnapshotEntity(
                    profileId = profileId,
                    day = dayKey,
                    packageName = rule.packageName,
                    limitMinutes = rule.dailyLimitMinutes,
                    enabled = false,
                    createdAt = existingSnapshot?.createdAt ?: nowMs,
                    updatedAt = nowMs,
                    baselineUsageMs = 0L,
                ),
            )
            snapshotDao.deleteAfter(profileId, dayKey, rule.packageName)
        }
    }

    /** First-write-wins per rule/day; called on service first tick and midnight rollover. */
    suspend fun ensureDailySnapshots(profileId: String, today: LocalDate, nowMs: Long = clock()) {
        db.withTransaction {
            val dayKey = today.toString()
            for (rule in ruleDao.getActive(profileId)) {
                if (snapshotDao.get(profileId, dayKey, rule.packageName) == null) {
                    snapshotDao.insertIgnore(
                        DailyLimitSnapshotEntity(
                            profileId = profileId,
                            day = dayKey,
                            packageName = rule.packageName,
                            limitMinutes = rule.dailyLimitMinutes,
                            enabled = rule.enabled,
                            createdAt = nowMs,
                            updatedAt = nowMs,
                            baselineUsageMs = 0L,
                        ),
                    )
                }
            }
        }
    }

    suspend fun getSnapshotsForDay(profileId: String, day: LocalDate): List<DailyLimitSnapshot> =
        snapshotDao.getForDay(profileId, day.toString()).map { it.toDomain() }

    suspend fun getSnapshots(
        profileId: String,
        startDay: LocalDate,
        endDay: LocalDate,
    ): List<DailyLimitSnapshot> = snapshotDao
        .getForRange(profileId, startDay.toString(), endDay.toString())
        .map { it.toDomain() }

    fun observeSnapshots(
        profileId: String,
        startDay: LocalDate,
        endDay: LocalDate,
    ): Flow<List<DailyLimitSnapshot>> = snapshotDao
        .observeRange(profileId, startDay.toString(), endDay.toString())
        .map { list -> list.map { it.toDomain() } }
}
