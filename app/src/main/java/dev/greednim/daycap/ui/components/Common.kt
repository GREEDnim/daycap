package dev.greednim.daycap.ui.components

import dev.greednim.daycap.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.greednim.daycap.enforcement.ProtectionStatus
import dev.greednim.daycap.ui.theme.DaycapTheme
import dev.greednim.daycap.ui.theme.DaycapType
import dev.greednim.daycap.ui.theme.Space

/** Minimal raised surface with a hairline functional border. */
@Composable
fun DaycapCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, DaycapTheme.extended.hairline),
    ) {
        Column(modifier = Modifier.padding(Space.lg), content = content)
    }
}

/** Ruled metric block — no boxed card, tabular mono numerals. Callers draw the shared full-width rule above the row. */
@Composable
fun StatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    caption: String? = null,
) {
    Column(modifier = modifier) {
        Text(
            text = label.uppercase(),
            style = DaycapType.MonoCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = value,
            style = DaycapType.TabularStat,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        if (caption != null) {
            Spacer(Modifier.height(Space.xs))
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Space.xs, bottom = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title.uppercase(),
                style = DaycapType.MonoLabel,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            if (actionLabel != null && onAction != null) {
                TextButton(
                    onClick = onAction,
                    contentPadding = PaddingValues(horizontal = Space.sm, vertical = Space.xs),
                ) {
                    Text(actionLabel.uppercase(), style = DaycapType.MonoLabel)
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
    }
}

enum class StatusTone {
    POSITIVE,
    WARNING,
    NEUTRAL,
}

/** Sharp mono status tag; paired with a label so state never relies on color alone. */
@Composable
fun StatusPill(
    text: String,
    tone: StatusTone,
    modifier: Modifier = Modifier,
) {
    val foreground by animateColorAsState(
        targetValue = when (tone) {
            StatusTone.POSITIVE -> MaterialTheme.colorScheme.onSurface
            StatusTone.WARNING -> DaycapTheme.extended.signal
            StatusTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(180),
        label = "statusPillForeground",
    )
    val background by animateColorAsState(
        targetValue = when (tone) {
            StatusTone.POSITIVE -> MaterialTheme.colorScheme.surfaceVariant
            StatusTone.WARNING -> DaycapTheme.extended.signalSoft
            StatusTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = tween(180),
        label = "statusPillBackground",
    )
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraSmall,
        color = background,
    ) {
        Text(
            text = text.uppercase(),
            modifier = Modifier.padding(horizontal = Space.sm, vertical = Space.xs),
            style = DaycapType.MonoCaption,
            color = foreground,
            maxLines = 1,
        )
    }
}

/** Shared top row: wordmark + one protection status across the main tabs. */
@Composable
fun DaycapHeader(
    status: ProtectionStatus,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.daycap),
            style = DaycapType.MonoLabel,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.weight(1f))
        StatusDot(label = status.headerLabel, active = status.headerActive)
    }
}

/** Wordmark + single status dot — Signal Dot's header signature. */
@Composable
fun StatusDot(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val dotColor by animateColorAsState(
        targetValue = if (active) DaycapTheme.extended.dotOn else DaycapTheme.extended.signal,
        animationSpec = tween(220),
        label = "statusDot",
    )
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(MaterialTheme.shapes.extraSmall)
                .background(dotColor),
        )
        Text(
            text = label.uppercase(),
            style = DaycapType.MonoCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** 24-cell time matrix: elapsed hours as filled cells, optional signal cell. */
@Composable
fun TimeMatrix(
    progress: Float,
    modifier: Modifier = Modifier,
    signalCell: Int? = null,
) {
    val context = LocalContext.current
    val reducedMotion = android.provider.Settings.Global.getFloat(
        context.contentResolver,
        android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f
    val target by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = if (reducedMotion) {
            spring(dampingRatio = 1f, stiffness = 1000f)
        } else {
            spring(dampingRatio = 0.9f, stiffness = 260f)
        },
        label = "timeMatrix",
    )
    val filled = (target * 24f).toInt().coerceIn(0, 24)
    val dayProgressDescription = if (signalCell != null) {
        stringResource(R.string.day_progress_of_24_hours_elapsed, filled)
    } else {
        stringResource(R.string.day_progress_of_24_hours_elapsed_2, filled)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics {
                contentDescription = dayProgressDescription
            },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (cell in 0 until 24) {
            val color = when {
                signalCell == cell -> DaycapTheme.extended.signal
                cell < filled -> DaycapTheme.extended.dotOn
                else -> DaycapTheme.extended.dotOff
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(10.dp)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(color),
            )
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("00:00", style = DaycapType.MonoCaption, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("12:00", style = DaycapType.MonoCaption, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("24:00", style = DaycapType.MonoCaption, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun DaycapPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun DaycapOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val content = if (destructive) DaycapTheme.extended.signal else MaterialTheme.colorScheme.onSurface
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, if (destructive) content else DaycapTheme.extended.hairline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = content),
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun DaycapTopBar(
    onBack: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        if (trailing != null) {
            Spacer(Modifier.width(Space.sm))
            trailing()
        }
    }
}
