package dev.greednim.daycap.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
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
    version = 1,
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

        fun build(context: Context): DaycapDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                DaycapDatabase::class.java,
                NAME,
            ).build()
    }
}
