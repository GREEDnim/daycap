package dev.greednim.daycap.ui.screens

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
import java.util.Locale
import java.time.format.DateTimeFormatter
import dev.greednim.daycap.ui.components.HeroCard
import dev.greednim.daycap.ui.components.AppIcon
import dev.greednim.daycap.domain.DayStatus
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.BorderStroke
import dev.greednim.daycap.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.greednim.daycap.domain.ScheduleMath
import dev.greednim.daycap.domain.StreakCalculator
import dev.greednim.daycap.domain.UsageBaseline
import dev.greednim.daycap.ui.AppViewModel
import dev.greednim.daycap.ui.DaycapFormat
import dev.greednim.daycap.ui.PermissionTarget
import dev.greednim.daycap.ui.components.DaycapCard
import dev.greednim.daycap.ui.components.DaycapHeader
import dev.greednim.daycap.ui.components.DaycapPrimaryButton
import dev.greednim.daycap.ui.components.PermissionChecklist
import dev.greednim.daycap.ui.components.SectionHeader
import dev.greednim.daycap.ui.components.StatCard
import dev.greednim.daycap.ui.components.StatusPill
import dev.greednim.daycap.ui.components.StatusTone
import dev.greednim.daycap.ui.components.TimeMatrix
import dev.greednim.daycap.ui.theme.DaycapTheme
import dev.greednim.daycap.ui.theme.DaycapType
import dev.greednim.daycap.ui.theme.Space
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.delay

@Composable
fun TodayScreen(
    viewModel: AppViewModel,
    onAddLimit: () -> Unit,
    onOpenLimits: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val rulesLoaded by viewModel.rulesLoaded.collectAsStateWithLifecycle()
    val usage by viewModel.todayUsage.collectAsStateWithLifecycle()
    val passesToday by viewModel.todayPasses.collectAsStateWithLifecycle()
    val hourly by viewModel.todayHourly.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
    val protection by viewModel.protection.collectAsStateWithLifecycle()
    val insights by viewModel.insights.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val expandedWidth = LocalConfiguration.current.screenWidthDp >= 600
    val currentSettings = settings ?: return

    val streak = remember(insights) {
        insights?.let { data ->
            StreakCalculator.streakSummary(
                today = data.today,
                usageByDay = data.usageByDay,
                snapshots = data.snapshots,
                rules = data.rules,
                zoneId = ZoneId.systemDefault(),
            )
        }
    }

    val needsAttention = protection.needsAttention
    val setupComplete = permissions.blockingReady && diagnostics.serviceConnected
    val today = usage?.day ?: LocalDate.now()
    val usageMap = usage?.usageByPackage.orEmpty()
    val usageLoaded = usage != null
    val totalMs = usageMap.values.sum()
    val limitedMs = rules.sumOf { usageMap[it.packageName] ?: 0L }
    val activeCount = rules.count { it.enabled }
    val pausedCount = rules.size - activeCount
    val initialDayProgress = LocalDateTime.now(ZoneId.systemDefault()).let { now ->
        (now.hour * 60 + now.minute) / (24f * 60f)
    }
    val dayProgress by produceState(initialValue = initialDayProgress, key1 = today) {
        while (true) {
            val now = LocalDateTime.now(ZoneId.systemDefault())
            value = (now.hour * 60 + now.minute) / (24f * 60f)
            val elapsedInMinuteMs = now.second * 1_000L + now.nano / 1_000_000L
            delay((60_000L - elapsedInMinuteMs).coerceAtLeast(1_000L))
        }
    }
    val currentNow = LocalDateTime.now(ZoneId.systemDefault())
    val nowEpochMs = System.currentTimeMillis()
    val nowZone = ZoneId.systemDefault()
    val overLimitRules = rules.filter { rule ->
        if (!rule.enabled || rule.dailyLimitMinutes <= 0) {
            false
        } else {
            val counted = UsageBaseline.countedUsageMs(
                rule = rule,
                rawUsageMs = usageMap[rule.packageName] ?: 0L,
                nowEpochMs = nowEpochMs,
                zoneId = nowZone,
            )
            counted >= rule.dailyLimitMinutes * 60_000L
        }
    }
    val overLimitNames = overLimitRules.map { it.appName }
    val anyOverLimit = overLimitRules.isNotEmpty()
    val openPass = passesToday.firstOrNull { it.isActiveAt(nowEpochMs) }
    val activeQuietRule = rules.firstOrNull { rule ->
        rule.enabled && rule.schedules.any { ScheduleMath.isActive(it, nowEpochMs, nowZone) }
    }
    val activeQuietEnd = activeQuietRule?.let { rule ->
        rule.schedules.firstOrNull { ScheduleMath.isActive(it, nowEpochMs, nowZone) }
            ?.let { ScheduleMath.activeEndEpochMs(it, nowEpochMs, nowZone) }
    }
    val exceptionLine = when {
        openPass != null -> {
            val appName = rules.firstOrNull { it.packageName == openPass.packageName }?.appName
                ?: viewModel.appLabel(openPass.packageName)
            stringResource(R.string.pass_active_until, appName, DaycapFormat.formatClockTime(openPass.expiresAtEpochMs))
        }
        activeQuietRule != null -> buildString {
            append(stringResource(R.string.quiet_hours_dot_app, activeQuietRule.appName))
            activeQuietEnd?.let { append(stringResource(R.string.dot_until, DaycapFormat.formatClockTime(it))) }
        }
        anyOverLimit -> stringResource(R.string.over_limit_today_list, overLimitNames.joinToString(", "))
        else -> null
    }
    val exceptionWarning = openPass == null && activeQuietRule == null && anyOverLimit
    val streakValue = if (streak == null || !streak.hasStarted || streak.todayExempt) {
        "—"
    } else {
        DaycapFormat.formatStreakDays(
            streak.currentStreak,
            StreakCalculator.BEST_STREAK_WINDOW_DAYS,
        )
    }
    val streakCaption = when {
        insights == null -> stringResource(R.string.loading)
        streak == null || !streak.hasStarted -> stringResource(R.string.no_limit_yet_2)
        streak.todayExempt -> stringResource(R.string.no_active_limit_today)
        streak.todayKept == true ->
            stringResource(R.string.best_kept_today, DaycapFormat.formatStreakDays(streak.bestStreak, StreakCalculator.BEST_STREAK_WINDOW_DAYS))
        else ->
            stringResource(R.string.over_limit_best, DaycapFormat.formatStreakDays(streak.bestStreak, StreakCalculator.BEST_STREAK_WINDOW_DAYS))
    }
    val todayDate = usage?.day ?: insights?.today ?: today
    val yesterday = todayDate.minusDays(1)
    val yesterdayUsageMs = insights?.usageByDay?.get(yesterday)?.values?.sum()
    val yesterdayStatus = remember(insights, yesterday) {
        insights?.let { data ->
            StreakCalculator.dayStatuses(
                startDay = yesterday,
                endDay = yesterday,
                usageByDay = data.usageByDay,
                snapshots = data.snapshots,
                rules = data.rules,
                zoneId = ZoneId.systemDefault(),
            ).singleOrNull()?.status
        }
    }
    val yesterdayLine = when {
        insights == null -> null
        yesterdayStatus == dev.greednim.daycap.domain.DayStatus.SKIPPED && (yesterdayUsageMs ?: 0L) <= 0L -> null
        else -> {
            val duration = DaycapFormat.formatDuration(yesterdayUsageMs ?: 0L)
            when (yesterdayStatus) {
                dev.greednim.daycap.domain.DayStatus.SKIPPED ->
                    stringResource(R.string.yesterday_no_active_limits, duration)
                dev.greednim.daycap.domain.DayStatus.KEPT ->
                    stringResource(R.string.yesterday_limits_kept, duration)
                dev.greednim.daycap.domain.DayStatus.BROKEN ->
                    stringResource(R.string.yesterday_over_limit, duration)
                else -> stringResource(R.string.yesterday_only, duration)
            }
        }
    }

    val strict = currentSettings.isStrictArmed
    val streakOverLimit = streak != null && streak.hasStarted &&
        streak.todayKept != true &&
        streak.todayStatus != dev.greednim.daycap.domain.DayStatus.SKIPPED
    val signal = DaycapTheme.extended.signal
    val sparkBars = remember(hourly) {
        val max = hourly.maxOrNull() ?: 0L
        if (max <= 0L) emptyList() else hourly.takeLast(7).map { (it.toFloat() / max).coerceIn(0f, 1f) }
    }
    val lastSixDays = remember(insights) {
        insights?.let { data ->
            StreakCalculator.dayStatuses(
                startDay = data.today.minusDays(5),
                endDay = data.today,
                usageByDay = data.usageByDay,
                snapshots = data.snapshots,
                rules = data.rules,
                zoneId = ZoneId.systemDefault(),
            ).associate { it.day to it.status }
        }.orEmpty()
    }
    val sparkExtra: (@Composable () -> Unit)? = if (sparkBars.isNotEmpty()) {
        { HourSparkline(sparkBars) }
    } else {
        null
    }
    val dotsExtra: (@Composable () -> Unit)? = if (lastSixDays.isNotEmpty()) {
        { StreakMiniDots(lastSixDays, todayDate) }
    } else {
        null
    }
    val headerDate = remember(todayDate) {
        todayDate.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault()))
    }
    val primaryRule = overLimitRules.firstOrNull() ?: rules.firstOrNull { it.enabled } ?: rules.firstOrNull()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .then(if (expandedWidth) Modifier.navigationBarsPadding() else Modifier)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        DaycapHeader(status = protection)
        Spacer(Modifier.height(Space.md))
        Text(
            text = stringResource(R.string.today),
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(Space.xs))
        Text(
            text = headerDate,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.md))

        // Protection status — the most important state on the screen.
        DaycapCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(MaterialTheme.shapes.extraLarge)
                        .background(if (needsAttention) signal else MaterialTheme.colorScheme.onSurface),
                )
                Spacer(Modifier.width(Space.md))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            needsAttention -> protection.summary
                            strict == true -> stringResource(R.string.status_protected)
                            else -> stringResource(R.string.status_protected)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = if (needsAttention) signal else MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(Space.xs))
                    Text(
                        text = when {
                            needsAttention -> stringResource(R.string.protection_needs_attention)
                            !setupComplete -> stringResource(R.string.protection_setup_pending)
                            strict == true -> stringResource(R.string.protection_strict_sub)
                            else -> stringResource(R.string.protection_standard_sub)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (needsAttention) {
                    StatusPill(stringResource(R.string.needed), StatusTone.WARNING)
                } else {
                    StatusPill(
                        text = if (strict == true) stringResource(R.string.strict_pill) else stringResource(R.string.standard_pill),
                        tone = StatusTone.POSITIVE,
                    )
                }
            }
            if (needsAttention && diagnostics.degradedReasons.isNotEmpty()) {
                diagnostics.degradedReasons.forEach { reason ->
                    Spacer(Modifier.height(Space.xs))
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = signal,
                    )
                }
            }
        }

        if (!setupComplete) {
            Spacer(Modifier.height(Space.md))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.finish_setup),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (needsAttention) signal else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                StatusPill(stringResource(R.string.needed), StatusTone.WARNING)
            }
            Spacer(Modifier.height(Space.xs))
            Text(
                text = stringResource(R.string.tap_a_permission_to_open_its_2),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Space.sm))
            DaycapCard(modifier = Modifier.padding(0.dp)) {
                PermissionChecklist(
                    permissions = permissions,
                    onPermissionClick = { target: PermissionTarget ->
                        context.startActivity(viewModel.settingsIntent(target))
                    },
                )
            }
        }

        // Signature hero: today's tracked time over the hourly activity ribbon.
        Spacer(Modifier.height(Space.md))
        HeroCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.time_tracked_today),
                    style = DaycapType.Eyebrow,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                StatusPill(
                    text = if (strict) stringResource(R.string.strict_pill) else stringResource(R.string.standard_pill),
                    tone = StatusTone.POSITIVE,
                )
            }
            Spacer(Modifier.height(Space.sm))
            Text(
                text = if (usageLoaded) DaycapFormat.formatDuration(totalMs) else "—",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
            )
            Spacer(Modifier.height(Space.md))
            HourRibbon(hours = hourly, currentHour = currentNow.hour, enabled = usageLoaded)
            Spacer(Modifier.height(Space.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                listOf("00:00", "06:00", "12:00", "18:00", "24:00").forEach { tick ->
                    Text(
                        text = tick,
                        style = DaycapType.MonoCaption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(Space.md))
            HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
            Spacer(Modifier.height(Space.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.apps_daycap_can_block),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.percent_day_elapsed, (dayProgress * 100).toInt()),
                    style = DaycapType.MonoCaption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Compact summary: limited-app time + streak.
        Spacer(Modifier.height(Space.md))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(Space.md),
            verticalAlignment = Alignment.Top,
        ) {
            StatCard(
                label = stringResource(R.string.in_limited_apps),
                value = if (usageLoaded) DaycapFormat.formatDuration(limitedMs) else "—",
                extra = sparkExtra,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            StatCard(
                label = stringResource(R.string.streak),
                value = streakValue,
                caption = streakCaption,
                captionColor = if (streakOverLimit) signal else Color.Unspecified,
                extra = dotsExtra,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
        AnimatedVisibility(
            visible = exceptionLine != null,
            enter = fadeIn(tween(180)) + expandVertically(tween(220)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(180)),
        ) {
            Column {
                Spacer(Modifier.height(Space.sm))
                val line = exceptionLine
                if (line != null) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (exceptionWarning) DaycapTheme.extended.signalSoft else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (exceptionWarning) signal.copy(alpha = 0.24f) else DaycapTheme.extended.hairline,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Space.md, vertical = Space.md),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(MaterialTheme.shapes.extraLarge)
                                    .background(if (exceptionWarning) signal else MaterialTheme.colorScheme.onSurface),
                            )
                            Spacer(Modifier.width(Space.sm))
                            Text(
                                text = line,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (exceptionWarning) signal else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
        if (yesterdayLine != null) {
            Spacer(Modifier.height(Space.xs))
            Text(
                text = yesterdayLine,
                style = DaycapType.MonoCaption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Today stays a status dashboard; the full rule list and editing live in Limits.
        Spacer(Modifier.height(Space.lg))
        SectionHeader(
            title = stringResource(R.string.limits),
            actionLabel = if (rulesLoaded && rules.isNotEmpty()) stringResource(R.string.manage) else null,
            onAction = if (rulesLoaded && rules.isNotEmpty()) onOpenLimits else null,
        )
        Spacer(Modifier.height(Space.xs))

        if (!rulesLoaded) {
            Text(
                text = stringResource(R.string.loading_limits),
                style = DaycapType.MonoCaption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (rules.isEmpty()) {
            DaycapCard {
                Text(
                    text = stringResource(R.string.no_limits_yet),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(Space.xs))
                Text(
                    text = stringResource(R.string.pick_an_app_and_set_a_2),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Space.md))
                DaycapPrimaryButton(text = stringResource(R.string.choose_an_app), onClick = onAddLimit)
            }
        } else if (primaryRule != null) {
            val rawUsage = usageMap[primaryRule.packageName] ?: 0L
            val countedUsage = UsageBaseline.countedUsageMs(primaryRule, rawUsage, nowEpochMs, nowZone)
            val limitMs = primaryRule.dailyLimitMinutes.toLong() * 60_000L
            val ruleOver = primaryRule.enabled && limitMs > 0 && countedUsage >= limitMs
            val ruleProgress = if (limitMs > 0) {
                (countedUsage.toFloat() / limitMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val ruleSub = buildList {
                if (primaryRule.dailyLimitMinutes > 0) add(DaycapFormat.formatLimit(primaryRule.dailyLimitMinutes))
                if (primaryRule.schedules.any { it.enabled }) add(stringResource(R.string.quiet_hours_only))
                if (ruleOver) add(stringResource(R.string.over_limit))
                if (!primaryRule.enabled) add(stringResource(R.string.paused))
            }.joinToString(" · ")
            DaycapCard(
                modifier = Modifier.clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.open_limits),
                    onClick = onOpenLimits,
                ),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(packageName = primaryRule.packageName, size = 34.dp)
                    Spacer(Modifier.width(Space.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (activeCount > 1 && primaryRule.enabled) {
                                "${primaryRule.appName} +${activeCount - 1}"
                            } else {
                                primaryRule.appName
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(Space.xs))
                        Text(
                            text = ruleSub,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ruleOver) signal else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (primaryRule.dailyLimitMinutes > 0) {
                    Spacer(Modifier.height(Space.sm))
                    val trackShape = RoundedCornerShape(2.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(trackShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        if (ruleProgress > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ruleProgress)
                                    .height(4.dp)
                                    .clip(trackShape)
                                    .background(if (ruleOver) signal else MaterialTheme.colorScheme.onSurface),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(Space.xxl))
    }
}

@Composable
private fun HourRibbon(
    hours: List<Long>,
    currentHour: Int,
    enabled: Boolean,
) {
    val maxMs = if (enabled) hours.maxOrNull() ?: 0L else 0L
    // Animated values are read inside the Canvas draw scope so spring updates
    // only invalidate drawing, never recompose the 24 bars each frame.
    val fractions = (0 until 24).map { hour ->
        val value = hours.getOrElse(hour) { 0L }
        val target = if (maxMs > 0L) (value.toFloat() / maxMs.toFloat()).coerceIn(0f, 1f) else 0f
        animateFloatAsState(
            targetValue = target,
            animationSpec = spring(dampingRatio = 0.9f, stiffness = 260f),
            label = "ribbonBar$hour",
        )
    }
    val dotOn = DaycapTheme.extended.dotOn
    val signal = DaycapTheme.extended.signal
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp),
    ) {
        val gap = 2.dp.toPx()
        val barWidth = ((size.width - gap * 23f) / 24f).coerceAtLeast(1f)
        val corner = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        val minHeight = 3.dp.toPx()
        for (hour in 0 until 24) {
            val fraction = fractions[hour].value
            val isNow = hour == currentHour
            val color = when {
                fraction <= 0f -> dotOn.copy(alpha = 0.24f)
                isNow -> signal
                fraction < 0.3f -> dotOn.copy(alpha = 0.45f)
                else -> dotOn
            }
            val barHeight = if (fraction <= 0f) {
                minHeight
            } else {
                maxOf(4.dp.toPx(), fraction * size.height)
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(hour * (barWidth + gap), size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = corner,
            )
        }
    }
}

@Composable
private fun HourSparkline(bars: List<Float>) {
    val fractions = bars.map { target ->
        animateFloatAsState(
            targetValue = target,
            animationSpec = spring(dampingRatio = 0.9f, stiffness = 300f),
            label = "sparkBar",
        )
    }
    val color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
    val widthDp = bars.size * 4 + (bars.size - 1).coerceAtLeast(0) * 2
    Canvas(
        modifier = Modifier
            .width(widthDp.dp)
            .height(12.dp),
    ) {
        val barWidth = 4.dp.toPx()
        val gap = 2.dp.toPx()
        val corner = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
        fractions.forEachIndexed { index, state ->
            val barHeight = maxOf(3.dp.toPx(), state.value * size.height)
            drawRoundRect(
                color = color,
                topLeft = Offset(index * (barWidth + gap), size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = corner,
            )
        }
    }
}

@Composable
private fun StreakMiniDots(
    statuses: Map<LocalDate, DayStatus>,
    today: LocalDate,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (offset in 5 downTo 0) {
            val day = today.minusDays(offset.toLong())
            val status = statuses[day]
            val color = when (status) {
                DayStatus.KEPT -> DaycapTheme.extended.dotOn
                DayStatus.BROKEN -> DaycapTheme.extended.signal
                else -> DaycapTheme.extended.dotOff
            }
            val isToday = offset == 0
            val shape = RoundedCornerShape(2.dp)
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(shape)
                    .background(color)
                    .then(
                        if (isToday) {
                            Modifier.border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), shape)
                        } else {
                            Modifier
                        },
                    ),
            )
        }
    }
}
