package dev.greednim.daycap.enforcement

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.greednim.daycap.DaycapApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Re-arms the foreground polling service after reboot or an app update. */
class DaycapBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        val appContext = context.applicationContext
        val application = appContext as? DaycapApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = application.container
                val settings = container.settingsStore.settings.first()
                if (!settings.onboardingComplete ||
                    !container.permissionChecker.status().blockingReady
                ) {
                    return@launch
                }
                val profile = container.profileRepository.getOrCreateActiveProfile()
                if (container.ruleRepository.getActiveRules(profile.id)
                        .none { it.hasActiveEnforcement }
                ) {
                    return@launch
                }
                DaycapMonitorService.start(appContext)
            } catch (_: Throwable) {
                // If starting is refused, the next app launch retries it.
            } finally {
                pendingResult.finish()
            }
        }
    }
}
