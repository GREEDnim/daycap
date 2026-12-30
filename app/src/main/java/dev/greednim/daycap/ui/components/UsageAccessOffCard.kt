package dev.greednim.daycap.ui.components

import dev.greednim.daycap.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.greednim.daycap.ui.theme.DaycapTheme
import dev.greednim.daycap.ui.theme.DaycapType
import dev.greednim.daycap.ui.theme.Space

/** Shared warning card shown on history screens when Usage access is off. */
@Composable
fun UsageAccessOffCard(
    onOpenUsageAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, DaycapTheme.extended.signal, MaterialTheme.shapes.extraSmall)
            .background(DaycapTheme.extended.signalSoft)
            .padding(Space.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.usage_access_is_off),
                style = MaterialTheme.typography.titleMedium,
                color = DaycapTheme.extended.signal,
                modifier = Modifier.weight(1f),
            )
            StatusPill(stringResource(R.string.saved_data), StatusTone.WARNING)
        }
        Spacer(Modifier.height(Space.xs))
        Text(
            text = stringResource(R.string.showing_saved_history_only_today_s) +
                stringResource(R.string.usage_access_is_turned_back_on),
            style = MaterialTheme.typography.bodyMedium,
            color = DaycapTheme.extended.signal,
        )
        Spacer(Modifier.height(Space.xs))
        TextButton(
            onClick = onOpenUsageAccess,
            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
        ) {
            Text(stringResource(R.string.open_usage_access), style = DaycapType.MonoLabel, color = DaycapTheme.extended.signal)
        }
    }
}
