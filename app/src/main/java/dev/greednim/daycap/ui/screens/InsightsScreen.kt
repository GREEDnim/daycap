package dev.greednim.daycap.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
import dev.greednim.daycap.ui.components.SectionHeader
import dev.greednim.daycap.ui.components.StatCard
import dev.greednim.daycap.ui.components.StatusDot
import dev.greednim.daycap.ui.components.StatusPill
import dev.greednim.daycap.ui.components.StatusTone
import dev.greednim.daycap.ui.components.StreakDots
import dev.greednim.daycap.ui.components.StreakLegend
import dev.greednim.daycap.ui.components.UsageBarChart
import dev.greednim.daycap.ui.theme.DaycapTheme
import dev.greednim.daycap.ui.theme.DaycapType
import dev.greednim.daycap.ui.theme.Space
import java.time.ZoneId

/** 1 / 7 / 30 day segmented toggle shared by Insights and per-app detail. */
@Composable
internal fun RangeToggle(
    selectedDays: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .border(1.dp, DaycapTheme.extended.hairline, MaterialTheme.shapes.extraSmall),
    ) {
        listOf(1, 7, 30).forEach { days ->
            val selected = selectedDays == days
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                    )
                    .clickable { onSelect(days) }
                    .semantics {
                        role = Role.Tab
                        this.selected = selected
                    }
                    .padding(horizontal = Space.lg),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (days == 1) "1 DAY" else "$days DAYS",
                    style = DaycapType.MonoLabel,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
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

    val data = insights
    val zone = ZoneId.systemDefault()
    val report = remember(data, rangeDays) {
        data?.let {
            StreakCalculator.insightsReport(
                startDay = it.today.minusDays((rangeDays - 1).toLong()),
                endDay = it.today,
                usageByDay = it.usageByDay,
                snapshots = it.snapshots,
                rules = it.rules,
                zoneId = zone,
                appLabels = it.appLabels,
            )
        }
    }
    val streak = remember(data) {
        data?.let {
            StreakCalculator.streakSummary(
                today = it.today,
                usageByDay = it.usageByDay,
                snapshots = it.snapshots,
                rules = it.rules,
                zoneId = zone,
            )
        }
    }
    val chartDays = remember(report) {
        val days = report?.days.orEmpty()
        val labels = DaycapFormat.chartDayLabels(days.map { it.day })
        days.mapIndexed { index, day ->
            ChartDay(
                day = day.day,
                usageMs = day.totalMs,
                label = labels.getOrElse(index) { "" },
            )
        }
    }
    val dotDays = remember(report) {
        report?.days.orEmpty().map { DayStreak(day = it.day, status = it.status) }
    }
    val visibleApps = remember(report) {
        report?.apps.orEmpty().filter { it.totalMs >= 60_000L }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    ) {
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "DAYCAP",
                    style = DaycapType.MonoLabel,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.weight(1f))
                StatusDot(
                    label = if (rangeDays == 1) "1 day" else "$rangeDays days",
                    active = true,
                )
            }
            Spacer(Modifier.height(Space.xl))
            Text(
                text = "Insights",
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = if (rangeDays == 1) {
                    "Screen time and limits for today."
                } else {
                    "Screen time and limits over the last $rangeDays days."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Space.lg))
            RangeToggle(
                selectedDays = rangeDays,
                onSelect = { rangeDays = it },
            )
            Spacer(Modifier.height(Space.lg))
        }

        if (data == null || report == null || streak == null) {
            item(key = "loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(Space.md))
                        Text(
                            text = "LOADING HISTORY",
                            style = DaycapType.MonoCaption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            if (!data.usageAccessGranted) {
                item(key = "usage-off") {
                    UsageAccessOffCard(
                        onOpenUsageAccess = {
                            context.startActivity(viewModel.settingsIntent(PermissionTarget.USAGE_ACCESS))
                        },
                    )
                    Spacer(Modifier.height(Space.lg))
                }
            }
            item(key = "stats") {
                HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
                Spacer(Modifier.height(Space.md))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Space.lg),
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
            }
            item(key = "streak") {
                Spacer(Modifier.height(Space.xl))
                StreakHistoryBlock(streak = streak, dotDays = dotDays)
            }
            item(key = "chart-header") {
                Spacer(Modifier.height(Space.xl))
                SectionHeader(title = "Daily screen time")
                Spacer(Modifier.height(Space.lg))
            }
            item(key = "chart") {
                UsageBarChart(days = chartDays, chartHeight = 180.dp)
            }
            item(key = "chart-caption") {
                Spacer(Modifier.height(Space.md))
                Text(
                    text = "Screen time for apps Daycap can block. Time inside a Daycap block is excluded.",
                    style = DaycapType.MonoCaption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item(key = "apps-header") {
                Spacer(Modifier.height(Space.xl))
                SectionHeader(title = "App breakdown")
            }
            if (visibleApps.isEmpty()) {
                item(key = "apps-empty") {
                    Spacer(Modifier.height(Space.lg))
                    Text(
                        text = "No app usage in this range",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(Space.xs))
                    Text(
                        text = "Apps with a minute or more of screen time appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(visibleApps, key = { it.packageName }) { app ->
                    AppBreakdownRow(
                        app = app,
                        onClick = { onOpenApp(app.packageName) },
                    )
                }
            }
        }
        item(key = "footer") {
            Spacer(Modifier.height(Space.xl))
        }
    }
}

@Composable
private fun UsageAccessOffCard(onOpenUsageAccess: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, DaycapTheme.extended.signal, MaterialTheme.shapes.extraSmall)
            .background(DaycapTheme.extended.signalSoft)
            .padding(Space.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Usage access is off",
                style = MaterialTheme.typography.titleMedium,
                color = DaycapTheme.extended.signal,
                modifier = Modifier.weight(1f),
            )
            StatusPill("Saved data", StatusTone.WARNING)
        }
        Spacer(Modifier.height(Space.xs))
        Text(
            text = "Showing saved history only. Today's usage may be missing until " +
                "Usage access is turned back on.",
            style = MaterialTheme.typography.bodyMedium,
            color = DaycapTheme.extended.signal,
        )
        Spacer(Modifier.height(Space.xs))
        TextButton(
            onClick = onOpenUsageAccess,
            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
        ) {
            Text("OPEN USAGE ACCESS", style = DaycapType.MonoLabel, color = DaycapTheme.extended.signal)
        }
    }
}

@Composable
private fun StreakHistoryBlock(
    streak: StreakSummary,
    dotDays: List<DayStreak>,
) {
    HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
    Spacer(Modifier.height(Space.md))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "STREAK",
            style = DaycapType.MonoLabel,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        when {
            !streak.hasStarted -> StatusPill("Not started", StatusTone.NEUTRAL)
            streak.todayKept == true -> StatusPill("Kept today", StatusTone.POSITIVE)
            else -> StatusPill("Over limit today", StatusTone.WARNING)
        }
    }
    if (!streak.hasStarted) {
        Spacer(Modifier.height(Space.sm))
        Text(
            text = "Set a daily limit to start a streak. A day counts when every " +
                "limited app stays within its limit.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Spacer(Modifier.height(Space.lg))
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
        Spacer(Modifier.height(Space.lg))
        StreakDots(days = dotDays)
        Spacer(Modifier.height(Space.md))
        StreakLegend()
        Spacer(Modifier.height(Space.sm))
        Text(
            text = if (streak.todayKept == true) {
                "Today counts while every limited app stays within its limit."
            } else {
                "A daily limit was exceeded today, so the streak resets. " +
                    "Tomorrow starts fresh."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
            text = label.uppercase(),
            style = DaycapType.MonoCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = value,
            style = DaycapType.TabularStat,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun AppBreakdownRow(
    app: AppUsageInsight,
    onClick: () -> Unit,
) {
    HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(packageName = app.packageName, size = 40.dp)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = Space.md),
        ) {
            Text(
                text = app.appName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = (if (app.cappedDays > 0) {
                    "${app.latestLimitMinutes ?: 0}m limit · ${app.daysUnderLimit} of " +
                        "${app.cappedDays} under"
                } else {
                    "No daily limit"
                }).uppercase(),
                style = DaycapType.MonoCaption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val avgLabel = if (app.averageMs < 60_000L) {
            "<1m"
        } else {
            DaycapFormat.formatDuration(app.averageMs)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = DaycapFormat.formatDuration(app.totalMs),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = "AVG $avgLabel/DAY",
                style = DaycapType.MonoCaption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(Space.xs))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
