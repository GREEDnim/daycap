package dev.greednim.daycap.data.repository

import androidx.room.withTransaction
import dev.greednim.daycap.data.db.DaycapDatabase
import dev.greednim.daycap.data.db.entity.EmergencyPassEntity
import dev.greednim.daycap.domain.TimeMath
import dev.greednim.daycap.domain.model.EmergencyPass
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class EmergencyPassRepository(
    private val db: DaycapDatabase,
    private val zoneId: () -> ZoneId = ZoneId::systemDefault,
    private val clock: () -> Long = System::currentTimeMillis,
    private val uuid: () -> String = { UUID.randomUUID().toString() },
) {
    private val passDao = db.emergencyPassDao()

    suspend fun activePass(
        profileId: String,
        packageName: String,
        nowMs: Long = clock(),
    ): EmergencyPass? = passDao.getActive(profileId, packageName, nowMs)?.toDomain()

    suspend fun passForDay(
        profileId: String,
        packageName: String,
        day: LocalDate,
    ): EmergencyPass? = passDao.getForDay(profileId, day.toString(), packageName)?.toDomain()

    suspend fun passesForDay(profileId: String, day: LocalDate): List<EmergencyPass> =
        passDao.getAllForDay(profileId, day.toString()).map { it.toDomain() }

    /**
     * Grants the day's single 5-minute pass to [packageName], or returns null
     * when a pass has already been used today (on this app or any other app).
     */
    suspend fun grantPass(
        profileId: String,
        packageName: String,
        nowMs: Long = clock(),
    ): EmergencyPass? = db.withTransaction {
        val day = TimeMath.localDateAt(nowMs, zoneId()).toString()
        if (passDao.getAllForDay(profileId, day).isNotEmpty()) return@withTransaction null

        val entity = EmergencyPassEntity(
            id = uuid(),
            profileId = profileId,
            packageName = packageName,
            day = day,
            grantedAt = nowMs,
            expiresAt = nowMs + EmergencyPass.DURATION_MS,
        )
        passDao.insert(entity)
        entity.toDomain()
    }

    suspend fun clearActivePasses(profileId: String, nowMs: Long = clock()) {
        passDao.clearActive(profileId, nowMs)
    }

    suspend fun deleteBeforeDay(profileId: String, day: LocalDate) {
        passDao.deleteBeforeDay(profileId, day.toString())
    }
}
