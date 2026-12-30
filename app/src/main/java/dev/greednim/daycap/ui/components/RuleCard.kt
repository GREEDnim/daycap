package dev.greednim.daycap.ui.components

import androidx.compose.ui.draw.clip
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import dev.greednim.daycap.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.greednim.daycap.domain.UsageBaseline
import dev.greednim.daycap.domain.model.EmergencyPass
import dev.greednim.daycap.domain.model.Rule
import dev.greednim.daycap.ui.DaycapFormat
import dev.greednim.daycap.ui.theme.DaycapTheme
import dev.greednim.daycap.ui.theme.DaycapType
import dev.greednim.daycap.ui.theme.Space
import java.time.ZoneId
import kotlinx.coroutines.delay

/** Ruled summary row for one app rule, tap to edit. */
@Composable
fun RuleCard(
    rule: Rule,
    usageMs: Long,
    pass: EmergencyPass?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nowMs by produceState(
        initialValue = System.currentTimeMillis(),
        key1 = pass?.id,
        key2 = pass?.expiresAtEpochMs,
    ) {
        while (pass != null) {
            value = System.currentTimeMillis()
            if (value >= pass.expiresAtEpochMs) break
            delay(1_000L)
        }
    }
    val passActive = pass != null && pass.isActiveAt(nowMs)
    val zoneId = ZoneId.systemDefault()
    val freshToday = UsageBaseline.isActive(rule, nowMs, zoneId)
    val countedUsageMs = UsageBaseline.countedUsageMs(rule, usageMs, nowMs, zoneId)
    val limitMs = rule.dailyLimitMinutes.toLong() * 60_000L
    val overLimit = rule.enabled && limitMs > 0 && countedUsageMs >= limitMs
    val targetProgress = if (limitMs > 0) {
        (countedUsageMs.toFloat() / limitMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val progress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 300f),
        label = "ruleProgress",
    )
    val details = buildList {
        if (rule.dailyLimitMinutes > 0) add(DaycapFormat.formatLimit(rule.dailyLimitMinutes))
        if (freshToday && rule.dailyLimitMinutes > 0) add(stringResource(R.string.fresh_start_today))
        rule.schedules.filter { it.enabled }.forEach { schedule ->
            add(
                stringResource(R.string.quiet_hours) + DaycapFormat.formatSchedule(
                    schedule.startMinute,
                    schedule.endMinute,
                    schedule.daysMask,
                ),
            )
        }
        if (isEmpty()) add(stringResource(R.string.no_limit_set))
    }.joinToString(" · ")
    val usageLabel = if (rule.dailyLimitMinutes > 0) {
        DaycapFormat.formatRemaining(rule.dailyLimitMinutes, countedUsageMs)
    } else {
        stringResource(R.string.used_x_today, DaycapFormat.formatDuration(countedUsageMs))
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.edit_rule),
                onClick = onClick,
            ),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, DaycapTheme.extended.hairline),
        shadowElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Space.lg, vertical = Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(packageName = rule.packageName, size = 36.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = Space.md),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    Text(
                        text = rule.appName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (passActive) {
                        StatusPill(
                            stringResource(R.string.pass_countdown, DaycapFormat.formatCountdown(pass!!.expiresAtEpochMs - nowMs)),
                            StatusTone.POSITIVE,
                        )
                    } else if (pass != null) {
                        StatusPill(stringResource(R.string.pass_used), StatusTone.NEUTRAL)
                    }
                    if (!rule.enabled) {
                        StatusPill(stringResource(R.string.paused), StatusTone.NEUTRAL)
                    }
                    if (overLimit && !passActive) {
                        StatusPill(stringResource(R.string.over_limit_3), StatusTone.WARNING)
                    }
                }
                Spacer(Modifier.height(Space.xs))
                Text(
                    text = details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (rule.dailyLimitMinutes > 0) {
                    Spacer(Modifier.height(Space.sm))
                    val barColor = when {
                        overLimit -> DaycapTheme.extended.signal
                        !rule.enabled -> DaycapTheme.extended.dotOff
                        else -> DaycapTheme.extended.dotOn
                    }
                    val trackShape = RoundedCornerShape(2.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(trackShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        if (progress > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progress)
                                    .fillMaxHeight()
                                    .clip(trackShape)
                                    .background(barColor),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(Space.sm))
                Text(
                    text = usageLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (overLimit) {
                        DaycapTheme.extended.signal
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}
