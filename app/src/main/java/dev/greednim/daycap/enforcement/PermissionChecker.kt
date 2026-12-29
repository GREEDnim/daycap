package dev.greednim.daycap.enforcement

import android.app.AppOpsManager
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri

data class PermissionStatus(
    val accessibilityEnabled: Boolean,
    val usageAccessGranted: Boolean,
    val overlayGranted: Boolean,
    val ignoringBatteryOptimizations: Boolean,
) {
    val blockingReady: Boolean get() = accessibilityEnabled && usageAccessGranted
    val strictReady: Boolean get() = blockingReady && overlayGranted
}

class PermissionChecker(private val context: Context) {
    private val appContext = context.applicationContext

    fun status(): PermissionStatus = PermissionStatus(
        accessibilityEnabled = isAccessibilityServiceEnabled(),
        usageAccessGranted = hasUsageAccess(),
        overlayGranted = Settings.canDrawOverlays(appContext),
        ignoringBatteryOptimizations = isIgnoringBatteryOptimizations(),
    )

    fun isAccessibilityServiceEnabled(): Boolean {
        val enabledSetting = Settings.Secure.getInt(
            appContext.contentResolver,
            Settings.Secure.ACCESSIBILITY_ENABLED,
            0,
        )
        if (enabledSetting != 1) return false
        val enabledServices = Settings.Secure.getString(
            appContext.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        val expected = ComponentName(appContext, DaycapAccessibilityService::class.java)
        val expectedFlat = expected.flattenToString()
        val expectedShort = expected.flattenToShortString()
        return enabledServices.split(':').any { it == expectedFlat || it == expectedShort }
    }

    @Suppress("DEPRECATION")
    fun hasUsageAccess(): Boolean {
        val appOps = appContext.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            appContext.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun isIgnoringBatteryOptimizations(): Boolean {
        val powerManager = appContext.getSystemService(PowerManager::class.java) ?: return false
        return powerManager.isIgnoringBatteryOptimizations(appContext.packageName)
    }

    fun isInteractive(): Boolean {
        val powerManager = appContext.getSystemService(PowerManager::class.java) ?: return false
        return powerManager.isInteractive
    }

    fun isKeyguardLocked(): Boolean {
        val keyguard = appContext.getSystemService(KeyguardManager::class.java) ?: return false
        return keyguard.isKeyguardLocked
    }

    fun isNotificationPermissionGranted(): Boolean =
        NotificationManagerCompat.from(appContext).areNotificationsEnabled()

    fun usageAccessSettingsIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun accessibilitySettingsIntent(): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun overlaySettingsIntent(): Intent =
        Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            "package:${appContext.packageName}".toUri(),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun batteryOptimizationSettingsIntent(): Intent {
        if (!isIgnoringBatteryOptimizations()) {
            val directRequest = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                "package:${appContext.packageName}".toUri(),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (directRequest.resolveActivity(appContext.packageManager) != null) {
                return directRequest
            }
        }
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun appDetailsSettingsIntent(): Intent =
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            "package:${appContext.packageName}".toUri(),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
