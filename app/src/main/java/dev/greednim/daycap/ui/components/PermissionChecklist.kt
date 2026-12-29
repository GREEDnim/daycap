package dev.greednim.daycap.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.greednim.daycap.enforcement.PermissionStatus
import dev.greednim.daycap.ui.PermissionTarget

@Composable
fun PermissionChecklist(
    permissions: PermissionStatus,
    strictArmed: Boolean,
    onPermissionClick: (PermissionTarget) -> Unit,
    onAppInfoClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        PermissionRow(
            title = "Usage access",
            detail = "Counts today's screen time and keeps daily limits accurate.",
            statusText = if (permissions.usageAccessGranted) "Ready" else "Needed",
            tone = if (permissions.usageAccessGranted) StatusTone.POSITIVE else StatusTone.WARNING,
            onClick = { onPermissionClick(PermissionTarget.USAGE_ACCESS) },
        )
        ChecklistDivider()
        PermissionRow(
            title = "Accessibility",
            detail = "Detects the foreground app so blocks appear instantly. Screen content is never read.",
            statusText = if (permissions.accessibilityEnabled) "Ready" else "Needed",
            tone = if (permissions.accessibilityEnabled) StatusTone.POSITIVE else StatusTone.WARNING,
            onClick = { onPermissionClick(PermissionTarget.ACCESSIBILITY) },
        )
        if (!permissions.accessibilityEnabled) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Sideloaded on Android 13+? If Daycap is greyed out in Accessibility, allow restricted settings.",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onAppInfoClick) { Text("App info") }
            }
        }
        ChecklistDivider()
        PermissionRow(
            title = "Display over other apps",
            detail = "Needed for the strict-mode hard screen. The normal block overlay does not need it.",
            statusText = when {
                permissions.overlayGranted -> "Ready"
                strictArmed -> "Needed"
                else -> "Optional"
            },
            tone = when {
                permissions.overlayGranted -> StatusTone.POSITIVE
                strictArmed -> StatusTone.WARNING
                else -> StatusTone.NEUTRAL
            },
            onClick = { onPermissionClick(PermissionTarget.OVERLAY) },
        )
        ChecklistDivider()
        PermissionRow(
            title = "Battery unrestricted",
            detail = "Optional: keeps Nothing OS from pausing the accessibility service.",
            statusText = if (permissions.ignoringBatteryOptimizations) "Ready" else "Optional",
            tone = if (permissions.ignoringBatteryOptimizations) StatusTone.POSITIVE else StatusTone.NEUTRAL,
            onClick = { onPermissionClick(PermissionTarget.BATTERY) },
        )
    }
}

@Composable
private fun ChecklistDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
}

@Composable
private fun PermissionRow(
    title: String,
    detail: String,
    statusText: String,
    tone: StatusTone,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        StatusPill(text = statusText, tone = tone)
    }
}
