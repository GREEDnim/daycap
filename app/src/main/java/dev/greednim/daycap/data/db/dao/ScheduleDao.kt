package dev.greednim.daycap.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import dev.greednim.daycap.data.db.entity.ScheduleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduleDao {
    @Query(
        "SELECT s.* FROM schedules s " +
            "INNER JOIN rules r ON r.id = s.rule_id " +
            "WHERE r.profile_id = :profileId AND r.deleted_at IS NULL AND s.deleted_at IS NULL " +
            "ORDER BY s.start_minute ASC",
    )
    fun observeActiveForProfile(profileId: String): Flow<List<ScheduleEntity>>

    @Query(
        "SELECT s.* FROM schedules s " +
            "INNER JOIN rules r ON r.id = s.rule_id " +
            "WHERE r.profile_id = :profileId AND r.deleted_at IS NULL AND s.deleted_at IS NULL " +
            "ORDER BY s.start_minute ASC",
    )
    suspend fun getActiveForProfile(profileId: String): List<ScheduleEntity>

    @Query("SELECT * FROM schedules WHERE rule_id = :ruleId AND deleted_at IS NULL ORDER BY created_at ASC")
    suspend fun getActiveForRule(ruleId: String): List<ScheduleEntity>

    /** Includes tombstones so a removed schedule can be revived for the same rule. */
    @Query("SELECT * FROM schedules WHERE rule_id = :ruleId ORDER BY created_at ASC")
    suspend fun getAllForRule(ruleId: String): List<ScheduleEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(schedule: ScheduleEntity)

    @Update
    suspend fun update(schedule: ScheduleEntity)
}
