package dev.greednim.daycap.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.greednim.daycap.data.db.dao.DailyLimitSnapshotDao
import dev.greednim.daycap.data.db.dao.EmergencyPassDao
import dev.greednim.daycap.data.db.dao.OverlayIntervalDao
import dev.greednim.daycap.data.db.dao.ProfileDao
import dev.greednim.daycap.data.db.dao.RuleDao
import dev.greednim.daycap.data.db.dao.ScheduleDao
import dev.greednim.daycap.data.db.dao.UsageDailyDao
import dev.greednim.daycap.data.db.entity.DailyLimitSnapshotEntity
import dev.greednim.daycap.data.db.entity.EmergencyPassEntity
import dev.greednim.daycap.data.db.entity.OverlayIntervalEntity
import dev.greednim.daycap.data.db.entity.ProfileEntity
import dev.greednim.daycap.data.db.entity.RuleEntity
import dev.greednim.daycap.data.db.entity.ScheduleEntity
import dev.greednim.daycap.data.db.entity.UsageDailyEntity

@Database(
    entities = [
        ProfileEntity::class,
        RuleEntity::class,
        ScheduleEntity::class,
        DailyLimitSnapshotEntity::class,
        UsageDailyEntity::class,
        OverlayIntervalEntity::class,
        EmergencyPassEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class DaycapDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun ruleDao(): RuleDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun dailyLimitSnapshotDao(): DailyLimitSnapshotDao
    abstract fun usageDailyDao(): UsageDailyDao
    abstract fun overlayIntervalDao(): OverlayIntervalDao
    abstract fun emergencyPassDao(): EmergencyPassDao

    companion object {
        const val NAME = "daycap.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE rules ADD COLUMN fresh_start_at INTEGER")
                db.execSQL(
                    "ALTER TABLE rules ADD COLUMN fresh_start_usage_ms INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "ALTER TABLE daily_limit_snapshots ADD COLUMN baseline_usage_ms INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        fun build(context: Context): DaycapDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                DaycapDatabase::class.java,
                NAME,
            ).addMigrations(MIGRATION_1_2).build()
    }
}
