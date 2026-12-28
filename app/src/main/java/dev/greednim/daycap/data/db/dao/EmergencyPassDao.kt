package dev.greednim.daycap.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import dev.greednim.daycap.data.db.entity.EmergencyPassEntity

@Dao
interface EmergencyPassDao {
    @Query(
        "SELECT * FROM emergency_passes " +
            "WHERE profile_id = :profileId AND package_name = :packageName " +
            "AND granted_at <= :now AND expires_at > :now " +
            "ORDER BY expires_at DESC LIMIT 1",
    )
    suspend fun getActive(profileId: String, packageName: String, now: Long): EmergencyPassEntity?

    @Query(
        "SELECT * FROM emergency_passes " +
            "WHERE profile_id = :profileId AND day = :day AND package_name = :packageName LIMIT 1",
    )
    suspend fun getForDay(profileId: String, day: String, packageName: String): EmergencyPassEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(pass: EmergencyPassEntity)

    @Query("DELETE FROM emergency_passes WHERE profile_id = :profileId AND expires_at <= :now")
    suspend fun deleteExpired(profileId: String, now: Long): Int

    @Query("DELETE FROM emergency_passes WHERE profile_id = :profileId AND expires_at > :now")
    suspend fun clearActive(profileId: String, now: Long): Int
}
