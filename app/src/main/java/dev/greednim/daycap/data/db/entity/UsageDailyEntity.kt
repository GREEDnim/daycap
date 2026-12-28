package dev.greednim.daycap.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity

@Entity(
    tableName = "usage_daily",
    primaryKeys = ["profile_id", "day", "package_name"],
)
data class UsageDailyEntity(
    @ColumnInfo(name = "profile_id") val profileId: String,
    @ColumnInfo(name = "day") val day: String,
    @ColumnInfo(name = "package_name") val packageName: String,
    @ColumnInfo(name = "usage_ms") val usageMs: Long,
    @ColumnInfo(name = "overlay_ms") val overlayMs: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)
