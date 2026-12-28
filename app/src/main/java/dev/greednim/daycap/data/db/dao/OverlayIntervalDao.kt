package dev.greednim.daycap.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import dev.greednim.daycap.data.db.entity.OverlayIntervalEntity

@Dao
interface OverlayIntervalDao {
    @Insert
    suspend fun insert(interval: OverlayIntervalEntity): Long

    @Query("UPDATE overlay_intervals SET ended_at = :endedAt WHERE id = :id AND ended_at IS NULL")
    suspend fun close(id: Long, endedAt: Long)

    @Query("UPDATE overlay_intervals SET ended_at = :endedAt WHERE profile_id = :profileId AND ended_at IS NULL")
    suspend fun closeOpen(profileId: String, endedAt: Long)

    /**
     * A service process killed mid-overlay leaves an open row. We do not know
     * when the window actually disappeared, so close it at its start (zero
     * duration) rather than over-subtracting usage on the next service connect.
     */
    @Query("UPDATE overlay_intervals SET ended_at = started_at WHERE profile_id = :profileId AND ended_at IS NULL")
    suspend fun closeStaleOpen(profileId: String)

    @Query(
        "SELECT * FROM overlay_intervals " +
            "WHERE profile_id = :profileId AND package_name = :packageName AND ended_at IS NULL " +
            "ORDER BY started_at DESC LIMIT 1",
    )
    suspend fun getOpen(profileId: String, packageName: String): OverlayIntervalEntity?

    @Query(
        "SELECT * FROM overlay_intervals " +
            "WHERE profile_id = :profileId AND started_at < :endMs AND (ended_at IS NULL OR ended_at > :startMs) " +
            "ORDER BY started_at ASC",
    )
    suspend fun getOverlapping(profileId: String, startMs: Long, endMs: Long): List<OverlayIntervalEntity>

    @Query(
        "DELETE FROM overlay_intervals " +
            "WHERE profile_id = :profileId AND ended_at IS NOT NULL AND ended_at < :beforeMs",
    )
    suspend fun pruneClosedBefore(profileId: String, beforeMs: Long): Int
}
