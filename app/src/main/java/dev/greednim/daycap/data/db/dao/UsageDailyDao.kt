package dev.greednim.daycap.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.greednim.daycap.data.db.entity.UsageDailyEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UsageDailyDao {
    @Query(
        "SELECT * FROM usage_daily " +
            "WHERE profile_id = :profileId AND day = :day AND package_name = :packageName",
    )
    suspend fun get(profileId: String, day: String, packageName: String): UsageDailyEntity?

    @Query("SELECT * FROM usage_daily WHERE profile_id = :profileId AND day = :day")
    suspend fun getForDay(profileId: String, day: String): List<UsageDailyEntity>

    @Query(
        "SELECT * FROM usage_daily " +
            "WHERE profile_id = :profileId AND day BETWEEN :startDay AND :endDay " +
            "ORDER BY day ASC, package_name ASC",
    )
    fun observeRange(profileId: String, startDay: String, endDay: String): Flow<List<UsageDailyEntity>>

    @Query(
        "SELECT * FROM usage_daily " +
            "WHERE profile_id = :profileId AND day BETWEEN :startDay AND :endDay " +
            "ORDER BY day ASC, package_name ASC",
    )
    suspend fun getForRange(profileId: String, startDay: String, endDay: String): List<UsageDailyEntity>

    @Query("DELETE FROM usage_daily WHERE profile_id = :profileId AND day BETWEEN :startDay AND :endDay")
    suspend fun deleteRange(profileId: String, startDay: String, endDay: String)

    @Upsert
    suspend fun upsert(usage: UsageDailyEntity)
}
