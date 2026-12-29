package dev.greednim.daycap.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.greednim.daycap.domain.AppUsageInsight
import dev.greednim.daycap.domain.DayStreak
import dev.greednim.daycap.domain.StreakCalculator
import dev.greednim.daycap.domain.StreakSummary
import dev.greednim.daycap.ui.AppViewModel
import dev.greednim.daycap.ui.DaycapFormat
import dev.greednim.daycap.ui.InsightsData
import dev.greednim.daycap.ui.PermissionTarget
import dev.greednim.daycap.ui.components.AppIcon
import dev.greednim.daycap.ui.components.ChartDay
import dev.greednim.daycap.ui.components.DaycapCard
import dev.greednim.daycap.ui.components.SectionHeader
import dev.greednim.daycap.ui.components.StatCard
import dev.greednim.daycap.ui.components.StatusPill
import dev.greednim.daycap.ui.components.StatusTone
import dev.greednim.daycap.ui.components.StreakDots
import dev.greednim.daycap.ui.components.StreakLegend
import dev.greednim.daycap.ui.components.UsageBarChart
import java.time.ZoneId

/** 7 / 30 day toggle shared by Insights and per-app detail. */
@Composable
internal fun RangeToggle(
    selectedDays: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(7, 30).forEach { days ->
            FilterChip(
                selected = selectedDays == days,
                onClick = { onSelect(days) },
                label = { Text("$days days") },
            )
        }
    }
}

@Composable
fun InsightsScreen(
    viewModel: AppViewModel,
    onOpenApp: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val insights by viewModel.insights.collectAsStateWithLifecycle()
    var rangeDays by rememberSaveable { mutableStateOf(7) }
    val context = LocalContext.current

    LaunchedEffect(Unit) { viewModel.refreshInsights(force = false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "DAYCAP",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.weight(1f))
            StatusPill(text = "$rangeDays days", tone = StatusTone.NEUTRAL)
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "Insights",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = "Screen time and limit history for the last $rangeDays days.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        RangeToggle(
            selectedDays = rangeDays,
            onSelect = { rangeDays = it },
        )
        Spacer(Modifier.height(12.dp))

        val data = insights
        if (data == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Loading history…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            InsightsContent(
                data = data,
                rangeDays = rangeDays,
                onOpenApp = onOpenApp,
                onOpenUsageAccess = {
                    context.startActivity(viewModel.settingsIntent(PermissionTarget.USAGE_ACCESS))
                },
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun InsightsContent(
    data: InsightsData,
    rangeDays: Int,
    onOpenApp: (String) -> Unit,
    onOpenUsageAccess: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val report = remember(data, rangeDays) {
        val startDay = data.today.minusDays((rangeDays - 1).toLong())
        StreakCalculator.insightsReport(
            startDay = startDay,
            endDay = data.today,
            usageByDay = data.usageByDay,
            snapshots = data.snapshots,
            rules = data.rules,
            zoneId = zone,
            appLabels = data.appLabels,
        )
    }
    val streak = remember(data) {
        StreakCalculator.streakSummary(
            today = data.today,
            usageByDay = data.usageByDay,
            snapshots = data.snapshots,
            rules = data.rules,
            zoneId = zone,
        )
    }
    val chartDays = remember(report.days) {
        val labels = DaycapFormat.chartDayLabels(report.days.map { it.day })
        report.days.mapIndexed { index, day ->
            ChartDay(
                day = day.day,
                usageMs = day.totalMs,
                label = labels.getOrElse(index) { "" },
            )
        }
    }
    val dotDays = remember(report.days) {
        report.days.map { DayStreak(day = it.day, status = it.status) }
    }

    if (!data.usageAccessGranted) {
        DaycapCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Usage access is off",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                StatusPill("Cached data", StatusTone.WARNING)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Showing previously cached history only. Today's usage may be missing until " +
                    "usage access is granted again.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = onOpenUsageAccess,
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
            ) {
                Text("Open usage access", style = MaterialTheme.typography.labelLarge)
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatCard(
            label = "Average daily",
            value = DaycapFormat.formatDuration(report.averageDailyMs),
            modifier = Modifier.weight(1f),
        )
        StatCard(
            label = "Days all limits kept",
            value = if (report.applicableDays == 0) {
                "—"
            } else {
                "${report.keptDays} of ${report.applicableDays}"
            },
            modifier = Modifier.weight(1f),
        )
    }

    Spacer(Modifier.height(12.dp))

    StreakHistoryCard(
        streak = streak,
        dotDays = dotDays,
    )

    Spacer(Modifier.height(18.dp))
    SectionHeader(title = "Daily screen time")
    Spacer(Modifier.height(4.dp))
    DaycapCard {
        UsageBarChart(days = chartDays, chartHeight = 180.dp)
        Spacer(Modifier.height(10.dp))
        Text(
            text = "All tracked apps, excluding Daycap itself and time blocked under a Daycap overlay.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    Spacer(Modifier.height(18.dp))
    SectionHeader(title = "App breakdown")
    Spacer(Modifier.height(4.dp))
    if (report.apps.isEmpty()) {
        DaycapCard {
            Text(
                text = "No app usage yet",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Apps you use will appear here once usage history is available.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        DaycapCard {
            report.apps.forEachIndexed { index, app ->
                if (index > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.18f),
                            ),
                    )
                }
                AppBreakdownRow(
                    app = app,
                    onClick = { onOpenApp(app.packageName) },
                )
            }
        }
    }
}

@Composable
private fun StreakHistoryCard(
    streak: StreakSummary,
    dotDays: List<DayStreak>,
) {
    DaycapCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Streak",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            when {
                !streak.hasStarted -> StatusPill("Not started", StatusTone.NEUTRAL)
                streak.todayKept == true -> StatusPill("Kept today", StatusTone.POSITIVE)
                else -> StatusPill("Over limit today", StatusTone.WARNING)
            }
        }
        if (!streak.hasStarted) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Add an enabled daily limit to start a streak. A day counts when every " +
                    "limited app stays at or under its cap.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                StreakValue(
                    label = "Current streak",
                    value = DaycapFormat.formatDays(streak.currentStreak),
                    modifier = Modifier.weight(1f),
                )
                StreakValue(
                    label = "Best · 60 days",
                    value = DaycapFormat.formatDays(streak.bestStreak),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(14.dp))
            StreakDots(days = dotDays)
            Spacer(Modifier.height(10.dp))
            StreakLegend()
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (streak.todayKept == true) {
                    "Today counts while every limited app is under its cap."
                } else {
                    "A daily limit was exceeded today, so the current streak is 0. " +
                        "Tomorrow starts fresh."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun StreakValue(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun AppBreakdownRow(
    app: AppUsageInsight,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(packageName = app.packageName, size = 40.dp)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
        ) {
            Text(
                text = app.appName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (app.cappedDays > 0) {
                    "${app.latestLimitMinutes ?: 0}m cap · ${app.daysUnderLimit} of " +
                        "${app.cappedDays} under"
                } else {
                    "No daily cap"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = DaycapFormat.formatDuration(app.totalMs),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = "avg ${DaycapFormat.formatDuration(app.averageMs)}/day",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = "›",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
