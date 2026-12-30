package dev.greednim.daycap.ui.screens

import dev.greednim.daycap.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import dev.greednim.daycap.domain.StreakCalculator
import dev.greednim.daycap.domain.model.Rule
import dev.greednim.daycap.ui.AppViewModel
import dev.greednim.daycap.ui.DaycapFormat
import dev.greednim.daycap.ui.InsightsData
import dev.greednim.daycap.ui.PermissionTarget
import dev.greednim.daycap.ui.components.AppIcon
import dev.greednim.daycap.ui.components.ChartDay
import dev.greednim.daycap.ui.components.DaycapOutlinedButton
import dev.greednim.daycap.ui.components.DaycapPrimaryButton
import dev.greednim.daycap.ui.components.DaycapTopBar
import dev.greednim.daycap.ui.components.SectionHeader
import dev.greednim.daycap.ui.components.StatCard
import dev.greednim.daycap.ui.components.StatusPill
import dev.greednim.daycap.ui.components.StatusTone
import dev.greednim.daycap.ui.components.UsageAccessOffCard
import dev.greednim.daycap.ui.components.UsageBarChart
import dev.greednim.daycap.ui.theme.DaycapTheme
import dev.greednim.daycap.ui.theme.DaycapType
import dev.greednim.daycap.ui.theme.Space
import java.time.ZoneId

@Composable
fun AppInsightsScreen(
    viewModel: AppViewModel,
    packageName: String,
    onBack: () -> Unit,
    onEditRule: () -> Unit,
    modifier: Modifier = Modifier,
    initialRangeDays: Int = 7,
) {
    val insights by viewModel.insights.collectAsStateWithLifecycle()
    val insightsFailed by viewModel.insightsFailed.collectAsStateWithLifecycle()
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    var rangeDays by rememberSaveable(initialRangeDays) { mutableStateOf(initialRangeDays) }
    val rule = remember(rules, packageName) {
        rules.firstOrNull { it.packageName == packageName }
    }
    val data = insights
    val appName = data?.appLabels?.get(packageName) ?: rule?.appName ?: packageName
    val context = LocalContext.current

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
            AppIcon(packageName = packageName, size = 48.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = Space.md),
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
                    style = DaycapType.MonoCaption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(Space.lg))
        RuleSummary(rule = rule, onEditRule = onEditRule)
        Spacer(Modifier.height(Space.xl))
        RangeToggle(
            selectedDays = rangeDays,
            onSelect = { rangeDays = it },
        )
        if (data != null) {
            Spacer(Modifier.height(Space.xs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (insightsFailed) {
                        stringResource(R.string.couldn_t_refresh_showing_saved_data)
                    } else {
                        stringResource(R.string.updated_at, DaycapFormat.formatClockTime(data.refreshedAtMs))
                    },
                    style = DaycapType.MonoCaption,
                    color = if (insightsFailed) {
                        DaycapTheme.extended.signal
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { viewModel.refreshInsights(force = true) },
                    contentPadding = PaddingValues(horizontal = Space.sm, vertical = 0.dp),
                ) {
                    Text(stringResource(R.string.refresh), style = DaycapType.MonoLabel)
                }
            }
        }
        Spacer(Modifier.height(Space.lg))

        if (data == null) {
            if (insightsFailed) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Space.xl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.couldn_t_load_history),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(Space.xs))
                    Text(
                        text = stringResource(R.string.check_usage_access_and_try_again),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(Space.md))
                    DaycapOutlinedButton(
                        text = stringResource(R.string.try_again),
                        onClick = { viewModel.refreshInsights(force = true) },
                    )
                }
            } else {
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
                            text = stringResource(R.string.loading_history),
                            style = DaycapType.MonoCaption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            AppInsightsContent(
                data = data,
                packageName = packageName,
                appName = appName,
                rangeDays = rangeDays,
                onOpenUsageAccess = {
                    context.startActivity(viewModel.settingsIntent(PermissionTarget.USAGE_ACCESS))
                },
            )
        }
        Spacer(Modifier.height(Space.xl))
    }
}

@Composable
private fun RuleSummary(rule: Rule?, onEditRule: () -> Unit) {
    HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
    if (rule == null) {
        Spacer(Modifier.height(Space.md))
        Text(
            text = stringResource(R.string.no_rule_for_this_app),
            style = DaycapType.MonoLabel,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.xs))
        Text(
            text = stringResource(R.string.usage_is_shown_for_reference_add) +
                stringResource(R.string.in_your_streak),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.md))
        DaycapPrimaryButton(text = stringResource(R.string.add_daily_limit), onClick = onEditRule)
        Spacer(Modifier.height(Space.md))
        return
    }
    Spacer(Modifier.height(Space.md))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.daily_limit),
            style = DaycapType.MonoLabel,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        StatusPill(
            text = if (rule.enabled) stringResource(R.string.active) else stringResource(R.string.paused),
            tone = if (rule.enabled) StatusTone.POSITIVE else StatusTone.NEUTRAL,
        )
    }
    Spacer(Modifier.height(Space.xs))
    Text(
        text = if (rule.dailyLimitMinutes > 0) {
            DaycapFormat.formatLimit(rule.dailyLimitMinutes)
        } else {
            stringResource(R.string.no_daily_limit)
        },
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
    val schedules = rule.schedules.filter { it.enabled }
    if (schedules.isNotEmpty()) {
        Spacer(Modifier.height(Space.md))
        Text(
            text = stringResource(R.string.quiet_hours_3),
            style = DaycapType.MonoCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.xs))
        schedules.forEach { schedule ->
            Text(
                text = DaycapFormat.formatSchedule(
                    schedule.startMinute,
                    schedule.endMinute,
                    schedule.daysMask,
                ),
                style = DaycapType.MonoLabel,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
    if (!rule.enabled) {
        Spacer(Modifier.height(Space.sm))
        Text(
            text = stringResource(R.string.this_rule_is_paused_and_not),
            style = DaycapType.MonoCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else if (rule.dailyLimitMinutes == 0) {
        Spacer(Modifier.height(Space.sm))
        Text(
            text = stringResource(R.string.no_daily_limit_only_quiet_hours),
            style = DaycapType.MonoCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(Space.md))
    DaycapOutlinedButton(text = stringResource(R.string.edit_rule), onClick = onEditRule)
    Spacer(Modifier.height(Space.md))
}

@Composable
private fun AppInsightsContent(
    data: InsightsData,
    packageName: String,
    appName: String,
    rangeDays: Int,
    onOpenUsageAccess: () -> Unit,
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
                baselineMs = insight.dailyBaselineUsageMs[day] ?: 0L,
            )
        }
    }

    if (!data.usageAccessGranted) {
        UsageAccessOffCard(onOpenUsageAccess = onOpenUsageAccess)
        Spacer(Modifier.height(Space.lg))
    }

    HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
    Spacer(Modifier.height(Space.md))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.lg),
    ) {
        StatCard(
            label = if (rangeDays == 1) stringResource(R.string.today) else stringResource(R.string.average_day),
            value = DaycapFormat.formatDuration(insight.averageMs),
            modifier = Modifier.weight(1f),
        )
        StatCard(
            label = stringResource(R.string.days_under_limit),
            value = if (insight.cappedDays == 0) {
                "—"
            } else {
                stringResource(R.string.x_of_y, insight.daysUnderLimit, insight.cappedDays)
            },
            modifier = Modifier.weight(1f),
        )
    }

    Spacer(Modifier.height(Space.xl))
    SectionHeader(title = stringResource(R.string.daily_usage))
    Spacer(Modifier.height(Space.lg))
    UsageBarChart(days = chartDays, chartHeight = 200.dp)
    Spacer(Modifier.height(Space.md))
    val freshStartNote = if (insight.dailyBaselineUsageMs.isNotEmpty()) {
        stringResource(R.string.on_fresh_start_days_the_dashed)
    } else {
        ""
    }
    Text(
        text = if (insight.dailyLimitMinutes.isNotEmpty()) {
            stringResource(R.string.dashed_line_is_that_day_s, freshStartNote) +
                stringResource(R.string.time_inside_a_daycap_block_is)
        } else {
            stringResource(R.string.no_daily_limit_applied_to_this)
        },
        style = DaycapType.MonoCaption,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
