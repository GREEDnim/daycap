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

    @Query("SELECT * FROM emergency_passes WHERE profile_id = :profileId AND day = :day ORDER BY granted_at ASC")
    suspend fun getAllForDay(profileId: String, day: String): List<EmergencyPassEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(pass: EmergencyPassEntity)

    /**
     * Drops pass history from days before [day]. Today's rows are kept even
     * after expiry because their existence is what marks today's pass as used.
     */
    @Query("DELETE FROM emergency_passes WHERE profile_id = :profileId AND day < :day")
    suspend fun deleteBeforeDay(profileId: String, day: String): Int

    @Query("DELETE FROM emergency_passes WHERE profile_id = :profileId AND expires_at > :now")
    suspend fun clearActive(profileId: String, now: Long): Int
}
