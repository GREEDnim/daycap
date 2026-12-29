package dev.greednim.daycap.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.greednim.daycap.domain.StreakCalculator
import dev.greednim.daycap.domain.model.Rule
import dev.greednim.daycap.ui.AppViewModel
import dev.greednim.daycap.ui.DaycapFormat
import dev.greednim.daycap.ui.InsightsData
import dev.greednim.daycap.ui.components.AppIcon
import dev.greednim.daycap.ui.components.ChartDay
import dev.greednim.daycap.ui.components.DaycapCard
import dev.greednim.daycap.ui.components.DaycapTopBar
import dev.greednim.daycap.ui.components.SectionHeader
import dev.greednim.daycap.ui.components.StatCard
import dev.greednim.daycap.ui.components.StatusPill
import dev.greednim.daycap.ui.components.StatusTone
import dev.greednim.daycap.ui.components.UsageBarChart
import java.time.ZoneId

@Composable
fun AppInsightsScreen(
    viewModel: AppViewModel,
    packageName: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val insights by viewModel.insights.collectAsStateWithLifecycle()
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    var rangeDays by rememberSaveable { mutableStateOf(7) }
    val rule = remember(rules, packageName) {
        rules.firstOrNull { it.packageName == packageName }
    }
    val data = insights
    val appName = data?.appLabels?.get(packageName) ?: rule?.appName ?: packageName

    LaunchedEffect(Unit) { viewModel.refreshInsights(force = false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        DaycapTopBar(onBack = onBack)
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(packageName = packageName, size = 52.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp),
            ) {
                Text(
                    text = appName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = packageName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        RuleSummaryCard(rule = rule)
        Spacer(Modifier.height(14.dp))
        RangeToggle(
            selectedDays = rangeDays,
            onSelect = { rangeDays = it },
        )
        Spacer(Modifier.height(12.dp))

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
            AppInsightsContent(
                data = data,
                packageName = packageName,
                appName = appName,
                rangeDays = rangeDays,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun RuleSummaryCard(rule: Rule?) {
    if (rule == null) {
        DaycapCard {
            Text(
                text = "No rule for this app",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Usage is shown for reference. Add a daily limit to include this app " +
                    "in your streak.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    DaycapCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Daily limit",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (rule.dailyLimitMinutes > 0) {
                        DaycapFormat.formatLimit(rule.dailyLimitMinutes)
                    } else {
                        "No daily cap"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusPill(
                text = if (rule.enabled) "Active" else "Paused",
                tone = if (rule.enabled) StatusTone.POSITIVE else StatusTone.NEUTRAL,
            )
        }
        val schedules = rule.schedules.filter { it.enabled }
        if (schedules.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Quiet hours",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            schedules.forEach { schedule ->
                Text(
                    text = DaycapFormat.formatSchedule(
                        schedule.startMinute,
                        schedule.endMinute,
                        schedule.daysMask,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        if (!rule.enabled) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "This rule is paused and not enforced.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (rule.dailyLimitMinutes == 0) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "No daily cap: only quiet hours apply, so this app does not affect your streak.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AppInsightsContent(
    data: InsightsData,
    packageName: String,
    appName: String,
    rangeDays: Int,
) {
    val zone = ZoneId.systemDefault()
    val dayList = remember(data.today, rangeDays) {
        (0 until rangeDays).map { index ->
            data.today.minusDays((rangeDays - 1 - index).toLong())
        }
    }
    val insight = remember(data, packageName, appName, rangeDays) {
        StreakCalculator.appInsight(
            packageName = packageName,
            startDay = dayList.first(),
            endDay = dayList.last(),
            usageByDay = data.usageByDay,
            snapshots = data.snapshots,
            rules = data.rules,
            zoneId = zone,
            appLabel = appName,
        )
    }
    val chartDays = remember(insight, dayList) {
        val labels = DaycapFormat.chartDayLabels(dayList)
        dayList.mapIndexed { index, day ->
            ChartDay(
                day = day,
                usageMs = insight.dailyUsageMs[day] ?: 0L,
                limitMinutes = insight.dailyLimitMinutes[day],
                label = labels[index],
            )
        }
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
        }
        Spacer(Modifier.height(12.dp))
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatCard(
            label = "Average / day",
            value = DaycapFormat.formatDuration(insight.averageMs),
            modifier = Modifier.weight(1f),
        )
        StatCard(
            label = "Days under limit",
            value = if (insight.cappedDays == 0) {
                "—"
            } else {
                "${insight.daysUnderLimit} of ${insight.cappedDays}"
            },
            modifier = Modifier.weight(1f),
        )
    }

    Spacer(Modifier.height(18.dp))
    SectionHeader(title = "Daily usage")
    Spacer(Modifier.height(4.dp))
    DaycapCard {
        UsageBarChart(days = chartDays, chartHeight = 200.dp)
        Spacer(Modifier.height(10.dp))
        Text(
            text = if (insight.dailyLimitMinutes.isNotEmpty()) {
                "Dashed line is that day's daily limit; coral bars are days over it. " +
                    "Daycap overlay time is excluded."
            } else {
                "No daily limit applied to this app in this range. Daycap overlay time is excluded."
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
