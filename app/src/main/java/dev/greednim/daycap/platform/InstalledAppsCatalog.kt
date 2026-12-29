package dev.greednim.daycap.platform

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

data class InstalledApp(
    val packageName: String,
    val label: String,
)

/** PackageManager-backed launchable app list and non-blockable package set. */
class InstalledAppsCatalog(private val context: Context) {
    private val appContext = context.applicationContext

    fun launchableApps(excludeNonBlockable: Boolean = true): List<InstalledApp> {
        val pm = appContext.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        // No MATCH_DEFAULT_ONLY: many launcher filters (e.g. Instagram) omit
        // CATEGORY_DEFAULT and would silently disappear from the picker.
        val activities = pm.queryIntentActivities(intent, 0)
        val excluded = if (excludeNonBlockable) nonBlockablePackages() else emptySet()
        return activities
            .map { info ->
                InstalledApp(
                    packageName = info.activityInfo.packageName,
                    label = info.loadLabel(pm).toString().ifBlank { info.activityInfo.packageName },
                )
            }
            .distinctBy { it.packageName }
            .filterNot { it.packageName in excluded }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    fun labelForPackage(packageName: String): String {
        val pm = appContext.packageManager
        return try {
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0))
                .toString()
                .ifBlank { packageName }
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    fun nonBlockablePackages(): Set<String> {
        val pm = appContext.packageManager
        val packages = mutableSetOf(
            appContext.packageName,
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
        )

        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName?.let(packages::add)

        val dialIntent = Intent(Intent.ACTION_DIAL)
        pm.resolveActivity(dialIntent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName?.let(packages::add)

        packages += listOf(
            "com.android.dialer",
            "com.google.android.dialer",
            "com.android.server.telecom",
            "com.android.emergency",
        )
        return packages
    }
}
