package dev.greednim.daycap.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.greednim.daycap.R
import dev.greednim.daycap.enforcement.PermissionStatus
import dev.greednim.daycap.ui.PermissionTarget
import dev.greednim.daycap.ui.theme.DaycapTheme
import dev.greednim.daycap.ui.theme.DaycapType
import dev.greednim.daycap.ui.theme.Space

/** Permission rows: status dot, name, short description, state label, chevron. */
@Composable
fun PermissionChecklist(
    permissions: PermissionStatus,
    onPermissionClick: (PermissionTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        PermissionRow(
            icon = DaycapIcons.Key,
            title = stringResource(R.string.usage_access),
            detail = stringResource(R.string.measures_screen_time_and_sees_which),
            state = if (permissions.usageAccessGranted) PermissionState.READY else PermissionState.NEEDED,
            onClick = { onPermissionClick(PermissionTarget.USAGE_ACCESS) },
        )
        ChecklistDivider()
        PermissionRow(
            icon = DaycapIcons.Display,
            title = stringResource(R.string.display_over_other_apps),
            detail = stringResource(R.string.required_shows_the_block_screen_over),
            state = if (permissions.overlayGranted) PermissionState.READY else PermissionState.NEEDED,
            onClick = { onPermissionClick(PermissionTarget.OVERLAY) },
        )
        ChecklistDivider()
        PermissionRow(
            icon = DaycapIcons.Bell,
            title = stringResource(R.string.notifications_title),
            detail = stringResource(R.string.shows_the_ongoing_protection_notification_while),
            state = if (permissions.notificationsGranted) PermissionState.READY else PermissionState.OPTIONAL,
            onClick = { onPermissionClick(PermissionTarget.NOTIFICATIONS) },
        )
        ChecklistDivider()
        PermissionRow(
            icon = DaycapIcons.Bolt,
            title = stringResource(R.string.battery_unrestricted),
            detail = stringResource(R.string.optional_keeps_the_system_from_pausing),
            state = if (permissions.ignoringBatteryOptimizations) PermissionState.READY else PermissionState.OPTIONAL,
            onClick = { onPermissionClick(PermissionTarget.BATTERY) },
        )
    }
}

private enum class PermissionState { READY, NEEDED, OPTIONAL }

@Composable
private fun ChecklistDivider() {
    HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
}

@Composable
private fun PermissionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    detail: String,
    state: PermissionState,
    onClick: () -> Unit,
) {
    val stateLabel = when (state) {
        PermissionState.READY -> stringResource(R.string.ready)
        PermissionState.NEEDED -> stringResource(R.string.needed)
        PermissionState.OPTIONAL -> stringResource(R.string.optional_title)
    }
    val signal = DaycapTheme.extended.signal
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon = icon, size = 30.dp, iconSize = 15.dp)
        Spacer(Modifier.width(Space.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(Space.xs))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
        }
        Spacer(Modifier.width(Space.sm))
        Text(
            text = stateLabel,
            style = DaycapType.MonoCaption,
            color = if (state == PermissionState.NEEDED) signal else muted,
            maxLines = 1,
        )
        Spacer(Modifier.width(Space.xs))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = muted,
            modifier = Modifier.size(18.dp),
        )
    }
}
