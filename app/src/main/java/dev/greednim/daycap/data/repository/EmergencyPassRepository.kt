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

    /**
     * Grants one 5-minute pass for [packageName] on the current local day, or
     * returns null when a pass was already used for that app today.
     */
    suspend fun grantPass(
        profileId: String,
        packageName: String,
        nowMs: Long = clock(),
    ): EmergencyPass? = db.withTransaction {
        val day = TimeMath.localDateAt(nowMs, zoneId()).toString()
        if (passDao.getForDay(profileId, day, packageName) != null) return@withTransaction null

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

    suspend fun deleteExpired(profileId: String, nowMs: Long = clock()) {
        passDao.deleteExpired(profileId, nowMs)
    }
}
