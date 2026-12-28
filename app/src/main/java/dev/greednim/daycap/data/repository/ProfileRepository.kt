package dev.greednim.daycap.data.repository

import dev.greednim.daycap.data.db.dao.ProfileDao
import dev.greednim.daycap.data.db.entity.ProfileEntity
import dev.greednim.daycap.data.prefs.DaycapSettingsStore
import dev.greednim.daycap.domain.model.Profile
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ProfileRepository(
    private val profileDao: ProfileDao,
    private val settingsStore: DaycapSettingsStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val uuid: () -> String = { UUID.randomUUID().toString() },
) {
    private val seedMutex = Mutex()

    /** Seeds one local profile on first launch and reuses the active profile afterwards. */
    suspend fun getOrCreateActiveProfile(): Profile = seedMutex.withLock {
        val activeId = settingsStore.settings.first().activeProfileId
        if (activeId != null) {
            profileDao.getById(activeId)?.let { return@withLock it.toDomain() }
        }

        val existing = profileDao.getFirst()
        val profile = existing ?: run {
            val now = clock()
            ProfileEntity(
                id = uuid(),
                displayName = null,
                createdAt = now,
                updatedAt = now,
            ).also { profileDao.insert(it) }
        }
        settingsStore.setActiveProfileId(profile.id)
        profile.toDomain()
    }
}
