package dev.greednim.daycap.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import dev.greednim.daycap.data.db.entity.ProfileEntity

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles WHERE id = :id AND deleted_at IS NULL")
    suspend fun getById(id: String): ProfileEntity?

    @Query("SELECT * FROM profiles WHERE deleted_at IS NULL ORDER BY created_at ASC LIMIT 1")
    suspend fun getFirst(): ProfileEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(profile: ProfileEntity)

    @Update
    suspend fun update(profile: ProfileEntity)
}
