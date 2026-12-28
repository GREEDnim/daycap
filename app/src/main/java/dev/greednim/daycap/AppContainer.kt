package dev.greednim.daycap

import android.content.Context
import dev.greednim.daycap.data.db.DaycapDatabase
import dev.greednim.daycap.data.prefs.DaycapSettingsStore
import dev.greednim.daycap.data.repository.EmergencyPassRepository
import dev.greednim.daycap.data.repository.ProfileRepository
import dev.greednim.daycap.data.repository.RuleRepository

/** Hand-rolled dependency container; single module, no DI framework overhead. */
class AppContainer(context: Context) {
    private val database = DaycapDatabase.build(context)

    val settingsStore = DaycapSettingsStore(context)
    val profileRepository = ProfileRepository(database.profileDao(), settingsStore)
    val ruleRepository = RuleRepository(database)
    val passRepository = EmergencyPassRepository(database)
}
