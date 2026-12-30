package dev.greednim.daycap

import android.content.Context
import dev.greednim.daycap.data.db.DaycapDatabase
import dev.greednim.daycap.data.prefs.DaycapSettingsStore
import dev.greednim.daycap.data.repository.EmergencyPassRepository
import dev.greednim.daycap.data.repository.OverlayIntervalRepository
import dev.greednim.daycap.data.repository.ProfileRepository
import dev.greednim.daycap.data.repository.RuleRepository
import dev.greednim.daycap.data.usage.SessionTracker
import dev.greednim.daycap.data.usage.UsageStatsRepository
import dev.greednim.daycap.domain.RuleEngine
import dev.greednim.daycap.enforcement.Diagnostics
import dev.greednim.daycap.enforcement.PermissionChecker
import dev.greednim.daycap.platform.InstalledAppsCatalog
import dev.greednim.daycap.update.UpdateManager

/** Hand-rolled dependency container; single module, no DI framework overhead. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database = DaycapDatabase.build(appContext)

    val settingsStore = DaycapSettingsStore(appContext)
    val profileRepository = ProfileRepository(database.profileDao(), settingsStore)
    val ruleRepository = RuleRepository(database)
    val passRepository = EmergencyPassRepository(database)
    val overlayIntervalRepository = OverlayIntervalRepository(database)
    val permissionChecker = PermissionChecker(appContext)
    val usageStatsRepository = UsageStatsRepository(
        context = appContext,
        db = database,
        hasUsageAccess = permissionChecker::hasUsageAccess,
    )
    val sessionTracker = SessionTracker(usageStatsRepository)
    val installedAppsCatalog = InstalledAppsCatalog(appContext)
    val diagnostics = Diagnostics(permissionChecker)
    val updateManager = UpdateManager(appContext, settingsStore)
    val ruleEngine: RuleEngine by lazy {
        RuleEngine(installedAppsCatalog.nonBlockablePackages())
    }
}
