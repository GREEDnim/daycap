package dev.greednim.daycap.data.repository

import dev.greednim.daycap.data.db.DaycapDatabase
import dev.greednim.daycap.data.db.entity.OverlayIntervalEntity

/** Local-only log of normal-mode overlay visibility used to exclude blocked-app time from usage. */
class OverlayIntervalRepository(private val db: DaycapDatabase) {
    private val dao = db.overlayIntervalDao()

    suspend fun start(profileId: String, packageName: String, startedAtMs: Long): Long =
        dao.insert(
            OverlayIntervalEntity(
                profileId = profileId,
                packageName = packageName,
                startedAt = startedAtMs,
            ),
        )

    suspend fun close(intervalId: Long, endedAtMs: Long) {
        dao.close(intervalId, endedAtMs)
    }

    suspend fun closeOpen(profileId: String, endedAtMs: Long) {
        dao.closeOpen(profileId, endedAtMs)
    }

    suspend fun closeStaleOpen(profileId: String) {
        dao.closeStaleOpen(profileId)
    }

    suspend fun pruneClosedBefore(profileId: String, beforeMs: Long): Int =
        dao.pruneClosedBefore(profileId, beforeMs)
}
