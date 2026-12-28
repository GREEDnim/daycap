package dev.greednim.daycap.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import dev.greednim.daycap.data.db.entity.RuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RuleDao {
    @Query(
        "SELECT * FROM rules " +
            "WHERE profile_id = :profileId AND deleted_at IS NULL " +
            "ORDER BY app_name COLLATE NOCASE ASC",
    )
    fun observeActive(profileId: String): Flow<List<RuleEntity>>

    @Query(
        "SELECT * FROM rules " +
            "WHERE profile_id = :profileId AND deleted_at IS NULL " +
            "ORDER BY app_name COLLATE NOCASE ASC",
    )
    suspend fun getActive(profileId: String): List<RuleEntity>

    @Query(
        "SELECT * FROM rules " +
            "WHERE profile_id = :profileId AND package_name = :packageName AND deleted_at IS NULL LIMIT 1",
    )
    suspend fun getActiveByPackage(profileId: String, packageName: String): RuleEntity?

    /** Includes tombstones so an existing row can be revived without duplicating it. */
    @Query("SELECT * FROM rules WHERE profile_id = :profileId AND package_name = :packageName LIMIT 1")
    suspend fun getByPackageIncludingDeleted(profileId: String, packageName: String): RuleEntity?

    @Query("SELECT * FROM rules WHERE id = :id AND deleted_at IS NULL")
    suspend fun getActiveById(id: String): RuleEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(rule: RuleEntity)

    @Update
    suspend fun update(rule: RuleEntity)
}
