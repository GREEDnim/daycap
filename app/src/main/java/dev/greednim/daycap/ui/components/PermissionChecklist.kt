package dev.greednim.daycap.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
    onPermissionClick: (PermissionTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        PermissionRow(
            title = "Usage access",
            detail = "Measures screen time and sees which app is open.",
            statusText = if (permissions.usageAccessGranted) "Ready" else "Needed",
            tone = if (permissions.usageAccessGranted) StatusTone.POSITIVE else StatusTone.WARNING,
            onClick = { onPermissionClick(PermissionTarget.USAGE_ACCESS) },
        )
        ChecklistDivider()
        PermissionRow(
            title = "Display over other apps",
            detail = "Required — shows the block screen over the app that hit a limit or quiet hours.",
            statusText = if (permissions.overlayGranted) "Ready" else "Needed",
            tone = if (permissions.overlayGranted) StatusTone.POSITIVE else StatusTone.WARNING,
            onClick = { onPermissionClick(PermissionTarget.OVERLAY) },
        )
        ChecklistDivider()
        PermissionRow(
            title = "Notifications",
            detail = "Shows the ongoing protection notification while the blocking service runs.",
            statusText = if (permissions.notificationsGranted) "Ready" else "Optional",
            tone = if (permissions.notificationsGranted) StatusTone.POSITIVE else StatusTone.NEUTRAL,
            onClick = { onPermissionClick(PermissionTarget.NOTIFICATIONS) },
        )
        ChecklistDivider()
        PermissionRow(
            title = "Battery unrestricted",
            detail = "Optional — keeps Nothing OS from pausing the blocking service in the background.",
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
