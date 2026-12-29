package dev.greednim.daycap.ui.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.greednim.daycap.domain.model.Rule
import dev.greednim.daycap.ui.DaycapFormat

/** Summary row for one app rule, tap to edit. */
@Composable
fun RuleCard(
    rule: Rule,
    usageMs: Long,
    passUsed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val limitMs = rule.dailyLimitMinutes.toLong() * 60_000L
    val overLimit = rule.enabled && limitMs > 0 && usageMs >= limitMs
    val progress = if (limitMs > 0) {
        (usageMs.toFloat() / limitMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val details = buildList {
        if (rule.dailyLimitMinutes > 0) add(DaycapFormat.formatLimit(rule.dailyLimitMinutes))
        rule.schedules.filter { it.enabled }.forEach { schedule ->
            add(
                "Quiet hours " + DaycapFormat.formatSchedule(
                    schedule.startMinute,
                    schedule.endMinute,
                    schedule.daysMask,
                ),
            )
        }
        if (isEmpty()) add("No cap set")
    }.joinToString(" · ")
    val usageLabel = if (rule.dailyLimitMinutes > 0) {
        "Used ${DaycapFormat.formatDuration(usageMs)} of ${rule.dailyLimitMinutes} min today"
    } else {
        "Used ${DaycapFormat.formatDuration(usageMs)} today"
    }

    DaycapCard(modifier = modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(packageName = rule.packageName, size = 44.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = rule.appName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (passUsed) {
                        StatusPill("Pass used", StatusTone.NEUTRAL)
                    }
                    if (!rule.enabled) {
                        StatusPill("Paused", StatusTone.NEUTRAL)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = details,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (rule.dailyLimitMinutes > 0) {
                    Spacer(Modifier.height(10.dp))
                    val barColor = when {
                        overLimit -> MaterialTheme.colorScheme.error
                        !rule.enabled -> MaterialTheme.colorScheme.outline
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(100.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        if (progress > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progress)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(100.dp))
                                    .background(barColor),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = usageLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (overLimit) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}
