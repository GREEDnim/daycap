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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.greednim.daycap.enforcement.PermissionStatus
import dev.greednim.daycap.ui.PermissionTarget
import dev.greednim.daycap.ui.theme.DaycapType

@Composable
fun PermissionChecklist(
    permissions: PermissionStatus,
    strictArmed: Boolean,
    serviceConnected: Boolean,
    onPermissionClick: (PermissionTarget) -> Unit,
    onAppInfoClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        PermissionRow(
            title = "Usage access",
            detail = "Measures how long each app is open.",
            statusText = if (permissions.usageAccessGranted) "Ready" else "Needed",
            tone = if (permissions.usageAccessGranted) StatusTone.POSITIVE else StatusTone.WARNING,
            onClick = { onPermissionClick(PermissionTarget.USAGE_ACCESS) },
        )
        ChecklistDivider()
        val accessibilityReady = permissions.accessibilityEnabled && serviceConnected
        PermissionRow(
            title = "Accessibility",
            detail = if (permissions.accessibilityEnabled && !serviceConnected) {
                "Accessibility is enabled. Waiting for the blocking service to connect."
            } else {
                "Sees which app is open so blocks appear right away. Never reads screen content."
            },
            statusText = when {
                !permissions.accessibilityEnabled -> "Needed"
                !serviceConnected -> "Not connected"
                else -> "Ready"
            },
            tone = if (accessibilityReady) StatusTone.POSITIVE else StatusTone.WARNING,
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
                    text = "Sideloaded on Android 13 or newer? If Daycap is greyed out under Accessibility, allow restricted settings first.",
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
            detail = "Needed for strict mode's full-screen block. Standard blocking works without it.",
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
            detail = "Optional — keeps Nothing OS from pausing Daycap in the background.",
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                role = Role.Button,
                onClickLabel = "Open settings",
                onClick = onClick,
            )
            .padding(vertical = 12.dp),
    ) {
        StatusPill(text = statusText, tone = tone)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "OPEN",
                style = DaycapType.MonoCaption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = detail,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
