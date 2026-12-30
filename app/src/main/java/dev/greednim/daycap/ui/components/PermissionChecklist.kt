package dev.greednim.daycap.ui.components

import dev.greednim.daycap.R
import androidx.compose.ui.res.stringResource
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
            title = stringResource(R.string.usage_access),
            detail = stringResource(R.string.measures_screen_time_and_sees_which),
            statusText = if (permissions.usageAccessGranted) stringResource(R.string.ready) else stringResource(R.string.needed),
            tone = if (permissions.usageAccessGranted) StatusTone.POSITIVE else StatusTone.WARNING,
            onClick = { onPermissionClick(PermissionTarget.USAGE_ACCESS) },
        )
        ChecklistDivider()
        PermissionRow(
            title = stringResource(R.string.display_over_other_apps),
            detail = stringResource(R.string.required_shows_the_block_screen_over),
            statusText = if (permissions.overlayGranted) stringResource(R.string.ready) else stringResource(R.string.needed),
            tone = if (permissions.overlayGranted) StatusTone.POSITIVE else StatusTone.WARNING,
            onClick = { onPermissionClick(PermissionTarget.OVERLAY) },
        )
        ChecklistDivider()
        PermissionRow(
            title = stringResource(R.string.notifications_title),
            detail = stringResource(R.string.shows_the_ongoing_protection_notification_while),
            statusText = if (permissions.notificationsGranted) stringResource(R.string.ready) else stringResource(R.string.optional_title),
            tone = if (permissions.notificationsGranted) StatusTone.POSITIVE else StatusTone.NEUTRAL,
            onClick = { onPermissionClick(PermissionTarget.NOTIFICATIONS) },
        )
        ChecklistDivider()
        PermissionRow(
            title = stringResource(R.string.battery_unrestricted),
            detail = stringResource(R.string.optional_keeps_the_system_from_pausing),
            statusText = if (permissions.ignoringBatteryOptimizations) stringResource(R.string.ready) else stringResource(R.string.optional_title),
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
                onClickLabel = stringResource(R.string.open_settings),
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
                text = stringResource(R.string.open_uppercase),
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
