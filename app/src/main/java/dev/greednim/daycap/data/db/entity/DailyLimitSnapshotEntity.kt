package dev.greednim.daycap.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity

@Entity(
    tableName = "daily_limit_snapshots",
    primaryKeys = ["profile_id", "day", "package_name"],
)
data class DailyLimitSnapshotEntity(
    @ColumnInfo(name = "profile_id") val profileId: String,
    @ColumnInfo(name = "day") val day: String,
    @ColumnInfo(name = "package_name") val packageName: String,
    @ColumnInfo(name = "limit_minutes") val limitMinutes: Int,
    @ColumnInfo(name = "enabled") val enabled: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "baseline_usage_ms", defaultValue = "0") val baselineUsageMs: Long = 0L,
)
