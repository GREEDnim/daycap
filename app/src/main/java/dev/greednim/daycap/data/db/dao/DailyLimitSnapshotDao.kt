package dev.greednim.daycap.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import dev.greednim.daycap.data.db.entity.DailyLimitSnapshotEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyLimitSnapshotDao {
    @Query(
        "SELECT * FROM daily_limit_snapshots " +
            "WHERE profile_id = :profileId AND day = :day AND package_name = :packageName",
    )
    suspend fun get(profileId: String, day: String, packageName: String): DailyLimitSnapshotEntity?

    @Query("SELECT * FROM daily_limit_snapshots WHERE profile_id = :profileId AND day = :day")
    suspend fun getForDay(profileId: String, day: String): List<DailyLimitSnapshotEntity>

    @Query(
        "SELECT * FROM daily_limit_snapshots " +
            "WHERE profile_id = :profileId AND day BETWEEN :startDay AND :endDay " +
            "ORDER BY day ASC, package_name ASC",
    )
    fun observeRange(profileId: String, startDay: String, endDay: String): Flow<List<DailyLimitSnapshotEntity>>

    @Query(
        "SELECT * FROM daily_limit_snapshots " +
            "WHERE profile_id = :profileId AND day BETWEEN :startDay AND :endDay " +
            "ORDER BY day ASC, package_name ASC",
    )
    suspend fun getForRange(profileId: String, startDay: String, endDay: String): List<DailyLimitSnapshotEntity>

    @Upsert
    suspend fun upsert(snapshot: DailyLimitSnapshotEntity)

    /**
     * Drops snapshots for days after [day] for one package. A clock/timezone
     * rollback can create future-day snapshots; rule edits/deletes must not
     * leave those stale snapshots behind for when that day arrives.
     */
    @Query(
        "DELETE FROM daily_limit_snapshots " +
            "WHERE profile_id = :profileId AND package_name = :packageName AND day > :day",
    )
    suspend fun deleteAfter(profileId: String, day: String, packageName: String)

    /** First-write-wins for the day so an existing snapshot is never overwritten. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(snapshot: DailyLimitSnapshotEntity): Long
}
