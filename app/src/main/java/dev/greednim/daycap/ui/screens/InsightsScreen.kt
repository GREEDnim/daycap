package dev.greednim.daycap.ui.screens

import androidx.annotation.StringRes
import dev.greednim.daycap.R
import androidx.compose.ui.res.stringResource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.greednim.daycap.domain.AppUsageInsight
import dev.greednim.daycap.domain.DayStatus
import dev.greednim.daycap.domain.DayStreak
import dev.greednim.daycap.domain.StreakCalculator
import dev.greednim.daycap.domain.StreakSummary
import dev.greednim.daycap.domain.UsageBaseline
import dev.greednim.daycap.ui.AppViewModel
import dev.greednim.daycap.ui.DaycapFormat
import dev.greednim.daycap.ui.PermissionTarget
import dev.greednim.daycap.ui.components.AppIcon
import dev.greednim.daycap.ui.components.ChartDay
import dev.greednim.daycap.ui.components.DaycapCard
import dev.greednim.daycap.ui.components.DaycapHeader
import dev.greednim.daycap.ui.components.DaycapOutlinedButton
import dev.greednim.daycap.ui.components.SectionHeader
import dev.greednim.daycap.ui.components.SegmentedControl
import dev.greednim.daycap.ui.components.StatCard
import dev.greednim.daycap.ui.components.StatusPill
import dev.greednim.daycap.ui.components.StatusTone
import dev.greednim.daycap.ui.components.StreakDots
import dev.greednim.daycap.ui.components.StreakLegend
import dev.greednim.daycap.ui.components.UsageAccessOffCard
import dev.greednim.daycap.ui.components.UsageBarChart
import dev.greednim.daycap.ui.theme.DaycapTheme
import dev.greednim.daycap.ui.theme.DaycapType
import dev.greednim.daycap.ui.theme.Space
import java.time.LocalDate
import java.time.ZoneId

private const val STREAK_DOTS_DAYS = 30

private enum class BreakdownFilter(@param:StringRes val labelRes: Int) {
    ALL(R.string.filter_all),
    LIMITED(R.string.filter_limited),
    OVER(R.string.over_limit_4),
}

/** 1 / 7 / 30 day segmented toggle shared by Insights and per-app detail. */
@Composable
internal fun RangeToggle(
    selectedDays: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val days = listOf(1, 7, 30)
    SegmentedControl(
        options = listOf(
            stringResource(R.string.range_1d),
            stringResource(R.string.range_7d),
            stringResource(R.string.range_30d),
        ),
        selectedIndex = days.indexOf(selectedDays).coerceAtLeast(0),
        onSelect = { onSelect(days[it]) },
        modifier = modifier,
    )
}

@Composable
fun InsightsScreen(
    viewModel: AppViewModel,
    onOpenApp: (String, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val insights by viewModel.insights.collectAsStateWithLifecycle()
    val insightsFailed by viewModel.insightsFailed.collectAsStateWithLifecycle()
    val protection by viewModel.protection.collectAsStateWithLifecycle()
    var rangeDays by rememberSaveable { mutableStateOf(7) }
    var appQuery by rememberSaveable { mutableStateOf("") }
    var appFilter by rememberSaveable { mutableStateOf(BreakdownFilter.ALL) }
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
                status = day.status,
            )
        }
    }
    // Dots always describe a fixed trailing 30 days, independent of the chart range.
    val dotDays = remember(data) {
        data?.let {
            StreakCalculator.dayStatuses(
                startDay = it.today.minusDays((STREAK_DOTS_DAYS - 1).toLong()),
                endDay = it.today,
                usageByDay = it.usageByDay,
                snapshots = it.snapshots,
                rules = it.rules,
                zoneId = zone,
            )
        }.orEmpty()
    }
    val today = data?.today
    val visibleApps = remember(report) {
        report?.apps.orEmpty().filter { it.totalMs >= 60_000L || it.hasRule }
    }
    val hiddenSubMinute = remember(report) {
        report?.apps.orEmpty().count { it.totalMs < 60_000L && !it.hasRule }
    }
    val filteredApps = remember(visibleApps, appQuery, appFilter, today) {
        val needle = appQuery.trim()
        visibleApps.filter { app ->
            val matchesQuery = needle.isEmpty() ||
                app.appName.contains(needle, ignoreCase = true) ||
                app.packageName.contains(needle, ignoreCase = true)
            val matchesFilter = when (appFilter) {
                BreakdownFilter.ALL -> true
                BreakdownFilter.LIMITED ->
                    app.cappedDays > 0 || (today != null && app.dailyLimitMinutes[today] != null)
                BreakdownFilter.OVER ->
                    app.daysOverLimit > 0 || (today != null && isOverLimitToday(app, today))
            }
            matchesQuery && matchesFilter
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .then(
                if (LocalConfiguration.current.screenWidthDp >= 600) {
                    Modifier.navigationBarsPadding()
                } else {
                    Modifier
                },
            ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    ) {
        item(key = "header") {
            DaycapHeader(status = protection)
            Spacer(Modifier.height(Space.md))
            Text(
                text = stringResource(R.string.insights),
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(Space.xs))
            Text(
                text = if (rangeDays == 1) {
                    stringResource(R.string.screen_time_and_limits_for_today)
                } else {
                    stringResource(R.string.screen_time_and_limits_over_the, rangeDays)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Space.lg))
            RangeToggle(
                selectedDays = rangeDays,
                onSelect = { rangeDays = it },
            )
            if (data != null) {
                Spacer(Modifier.height(Space.sm))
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
        }

        if (data == null || report == null || streak == null) {
            if (insightsFailed) {
                item(key = "load-error") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = Space.xxl),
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
                }
            } else {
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
                                text = stringResource(R.string.loading_history),
                                style = DaycapType.MonoCaption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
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
                DaycapCard {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = (if (rangeDays == 1) {
                                    stringResource(R.string.today)
                                } else {
                                    stringResource(R.string.average_daily)
                                }).uppercase(),
                                style = DaycapType.MonoCaption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(Space.sm))
                            Text(
                                text = DaycapFormat.formatDuration(report.averageDailyMs),
                                style = DaycapType.TabularStat,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .padding(horizontal = Space.md)
                                .width(1.dp)
                                .height(40.dp)
                                .background(DaycapTheme.extended.hairline),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.days_all_limits_kept).uppercase(),
                                style = DaycapType.MonoCaption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(Space.sm))
                            Text(
                                text = if (report.applicableDays == 0) {
                                    "—"
                                } else {
                                    stringResource(R.string.x_of_y, report.keptDays, report.applicableDays)
                                },
                                style = DaycapType.TabularStat,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            item(key = "streak") {
                Spacer(Modifier.height(Space.md))
                StreakHistoryBlock(streak = streak, dotDays = dotDays)
            }
            item(key = "chart") {
                Spacer(Modifier.height(Space.md))
                DaycapCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.daily_screen_time),
                            style = DaycapType.SectionTitle,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        StatusPill(
                            text = stringResource(R.string.days, rangeDays),
                            tone = StatusTone.NEUTRAL,
                        )
                    }
                    Spacer(Modifier.height(Space.md))
                    UsageBarChart(days = chartDays, chartHeight = 170.dp)
                    Spacer(Modifier.height(Space.md))
                    Text(
                        text = stringResource(R.string.screen_time_for_apps_daycap_can),
                        style = DaycapType.MonoCaption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item(key = "apps-header") {
                Spacer(Modifier.height(Space.xl))
                SectionHeader(title = stringResource(R.string.app_breakdown))
                Spacer(Modifier.height(Space.md))
                OutlinedTextField(
                    value = appQuery,
                    onValueChange = { appQuery = it },
                    placeholder = { Text(stringResource(R.string.search_apps), style = DaycapType.MonoLabel) },
                    singleLine = true,
                    leadingIcon = {
                        Icon(imageVector = Icons.Filled.Search, contentDescription = null)
                    },
                    trailingIcon = if (appQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { appQuery = "" }) {
                                Icon(imageVector = Icons.Filled.Close, contentDescription = stringResource(R.string.clear_search))
                            }
                        }
                    } else {
                        null
                    },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(Space.sm))
                BreakdownFilterRow(selected = appFilter, onSelect = { appFilter = it })
                if (hiddenSubMinute > 0) {
                    Spacer(Modifier.height(Space.xs))
                    Text(
                        text = stringResource(
                            R.string.hidden_sub_minute,
                            hiddenSubMinute,
                            stringResource(if (hiddenSubMinute == 1) R.string.app_word_single else R.string.app_word_plural),
                        ),
                        style = DaycapType.MonoCaption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (visibleApps.isEmpty()) {
                item(key = "apps-empty") {
                    Spacer(Modifier.height(Space.lg))
                    Text(
                        text = if (report.totalMs > 0L) {
                            stringResource(R.string.no_apps_over_a_minute)
                        } else {
                            stringResource(R.string.no_app_usage_in_this_range)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(Space.xs))
                    Text(
                        text = if (hiddenSubMinute > 0) {
                            stringResource(R.string.sub_minute_usage_is_hidden)
                        } else {
                            stringResource(R.string.apps_with_a_minute_or_more)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (filteredApps.isEmpty()) {
                item(key = "apps-no-match") {
                    Spacer(Modifier.height(Space.lg))
                    Text(
                        text = stringResource(R.string.no_apps_match),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(Space.xs))
                    Text(
                        text = stringResource(R.string.try_a_different_search_or_filter),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = {
                            appQuery = ""
                            appFilter = BreakdownFilter.ALL
                        },
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                    ) {
                        Text(stringResource(R.string.clear_filters), style = DaycapType.MonoLabel)
                    }
                }
            } else {
                items(
                    items = filteredApps,
                    key = { it.packageName },
                    contentType = { "app" },
                ) { app ->
                    AppBreakdownRow(
                        app = app,
                        overLimitToday = today != null && isOverLimitToday(app, today),
                        onClick = { onOpenApp(app.packageName, rangeDays) },
                        modifier = Modifier.animateItem(),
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
private fun BreakdownFilterRow(
    selected: BreakdownFilter,
    onSelect: (BreakdownFilter) -> Unit,
) {
    SegmentedControl(
        options = BreakdownFilter.entries.map { stringResource(it.labelRes) },
        selectedIndex = selected.ordinal,
        onSelect = { onSelect(BreakdownFilter.entries[it]) },
    )
}

private fun isOverLimitToday(app: AppUsageInsight, today: LocalDate): Boolean {
    val limitMinutes = app.dailyLimitMinutes[today] ?: return false
    if (limitMinutes <= 0) return false
    val raw = app.dailyUsageMs[today] ?: 0L
    val baseline = app.dailyBaselineUsageMs[today] ?: 0L
    return UsageBaseline.countedUsageMs(raw, baseline) >= limitMinutes * 60_000L
}

@Composable
private fun StreakHistoryBlock(
    streak: StreakSummary,
    dotDays: List<DayStreak>,
) {
    DaycapCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.streak),
            style = DaycapType.SectionTitle,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        when {
            !streak.hasStarted -> StatusPill(stringResource(R.string.not_started), StatusTone.NEUTRAL)
            streak.todayStatus == DayStatus.SKIPPED -> StatusPill(stringResource(R.string.no_active_limit), StatusTone.NEUTRAL)
            streak.todayKept == true -> StatusPill(stringResource(R.string.kept_today), StatusTone.POSITIVE)
            else -> StatusPill(stringResource(R.string.over_limit_today), StatusTone.WARNING)
        }
    }
    if (!streak.hasStarted) {
        Spacer(Modifier.height(Space.sm))
        Text(
            text = stringResource(R.string.set_a_daily_limit_to_start) +
                stringResource(R.string.limited_app_stays_within_its_limit),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Spacer(Modifier.height(Space.lg))
        Row(modifier = Modifier.fillMaxWidth()) {
            StreakValue(
                label = stringResource(R.string.current_streak),
                value = DaycapFormat.formatStreakDays(
                    streak.currentStreak,
                    StreakCalculator.BEST_STREAK_WINDOW_DAYS,
                ),
                modifier = Modifier.weight(1f),
            )
            StreakValue(
                label = stringResource(R.string.best_60_days),
                value = DaycapFormat.formatStreakDays(
                    streak.bestStreak,
                    StreakCalculator.BEST_STREAK_WINDOW_DAYS,
                ),
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(Space.lg))
        Text(
            text = stringResource(R.string.last_days, STREAK_DOTS_DAYS),
            style = DaycapType.MonoCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.sm))
        StreakDots(days = dotDays)
        Spacer(Modifier.height(Space.md))
        StreakLegend()
        Spacer(Modifier.height(Space.sm))
        Text(
            text = when {
                streak.todayStatus == DayStatus.SKIPPED ->
                    stringResource(R.string.no_daily_limit_is_active_today)
                streak.todayKept == true ->
                    stringResource(R.string.today_counts_while_every_limited_app)
                else ->
                    stringResource(R.string.a_daily_limit_was_exceeded_today) +
                        stringResource(R.string.tomorrow_starts_fresh)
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
            text = label.uppercase(),
            style = DaycapType.MonoCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.sm))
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
    overLimitToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
    HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.open_app_details),
                onClick = onClick,
            )
            .padding(vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(packageName = app.packageName, size = 40.dp)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = Space.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (overLimitToday) {
                    Spacer(Modifier.width(Space.xs))
                    StatusPill(stringResource(R.string.over_limit_3), StatusTone.WARNING)
                }
            }
            Text(
                text = (if (app.cappedDays > 0) {
                    stringResource(R.string.limit_summary, app.latestLimitMinutes ?: 0, app.daysUnderLimit, app.cappedDays)
                } else if (app.hasRule) {
                    stringResource(R.string.quiet_hours_only)
                } else {
                    stringResource(R.string.no_daily_limit)
                }).uppercase(),
                style = DaycapType.MonoCaption,
                color = if (overLimitToday) {
                    DaycapTheme.extended.signal
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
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
                text = stringResource(R.string.avg_day, avgLabel),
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
}
