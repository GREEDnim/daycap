package dev.greednim.daycap.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
    val protection by viewModel.protection.collectAsStateWithLifecycle()
    val insights by viewModel.insights.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val expandedWidth = LocalConfiguration.current.screenWidthDp >= 600
    val currentSettings = settings ?: return

    LaunchedEffect(Unit) {
        viewModel.refreshToday()
        viewModel.refreshInsights(force = false)
    }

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
    val setupComplete = permissions.blockingReady &&
        diagnostics.serviceConnected &&
        !protection.requiresOverlayForStrict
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
            "Pass active · $appName · until ${DaycapFormat.formatClockTime(openPass.expiresAtEpochMs)}"
        }
        activeQuietRule != null -> buildString {
            append("Quiet hours · ${activeQuietRule.appName}")
            activeQuietEnd?.let { append(" · until ${DaycapFormat.formatClockTime(it)}") }
        }
        anyOverLimit -> "Over limit today · ${overLimitNames.joinToString(", ")}"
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
        insights == null -> "Loading…"
        streak == null || !streak.hasStarted -> "No limit yet"
        streak.todayExempt -> "No active limit today"
        streak.todayKept == true ->
            "Best ${DaycapFormat.formatStreakDays(streak.bestStreak, StreakCalculator.BEST_STREAK_WINDOW_DAYS)} · kept today"
        else ->
            "Over limit today · best ${DaycapFormat.formatStreakDays(streak.bestStreak, StreakCalculator.BEST_STREAK_WINDOW_DAYS)}"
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
        else -> buildString {
            append("Yesterday · ")
            if (yesterdayStatus == dev.greednim.daycap.domain.DayStatus.SKIPPED) {
                append(DaycapFormat.formatDuration(yesterdayUsageMs ?: 0L))
                append(" · no active limits")
            } else {
                append(DaycapFormat.formatDuration(yesterdayUsageMs ?: 0L))
                when (yesterdayStatus) {
                    dev.greednim.daycap.domain.DayStatus.KEPT -> append(" · limits kept")
                    dev.greednim.daycap.domain.DayStatus.BROKEN -> append(" · over limit")
                    else -> Unit
                }
            }
        }
    }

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

        Spacer(Modifier.height(Space.xl))
        Text(
            text = "Today",
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = DaycapFormat.formatDay(today).uppercase(),
            style = DaycapType.MonoCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Protection problem / setup stay first so broken enforcement is never buried.
        if (needsAttention) {
            Spacer(Modifier.height(Space.lg))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, DaycapTheme.extended.signal, MaterialTheme.shapes.extraSmall)
                    .background(DaycapTheme.extended.signalSoft)
                    .padding(Space.md),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "●",
                        style = DaycapType.MonoLabel,
                        color = DaycapTheme.extended.signal,
                    )
                    Spacer(Modifier.width(Space.sm))
                    Text(
                        text = protection.summary,
                        style = MaterialTheme.typography.titleMedium,
                        color = DaycapTheme.extended.signal,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (protection.requiresOverlayForStrict) {
                    Spacer(Modifier.height(Space.xs))
                    Text(
                        text = "Strict mode needs Display over other apps for its full-screen block.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DaycapTheme.extended.signal,
                    )
                }
                diagnostics.degradedReasons.forEach { reason ->
                    Spacer(Modifier.height(Space.xs))
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = DaycapTheme.extended.signal,
                    )
                }
            }
        }

        if (!setupComplete) {
            Spacer(Modifier.height(Space.lg))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "FINISH SETUP",
                    style = DaycapType.MonoLabel,
                    color = if (needsAttention) DaycapTheme.extended.signal else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                StatusPill("Needed", StatusTone.WARNING)
            }
            Spacer(Modifier.height(Space.sm))
            Text(
                text = "Tap a permission to open its settings page, then come back.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Space.sm))
            PermissionChecklist(
                permissions = permissions,
                strictArmed = currentSettings.isStrictArmed,
                serviceConnected = diagnostics.serviceConnected,
                onPermissionClick = { target: PermissionTarget ->
                    context.startActivity(viewModel.settingsIntent(target))
                },
                onAppInfoClick = {
                    context.startActivity(viewModel.settingsIntent(PermissionTarget.APP_DETAILS))
                },
            )
        }

        // Signature hero: today's tracked time + 24-cell day matrix.
        Spacer(Modifier.height(Space.xl))
        HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
        Spacer(Modifier.height(Space.md))
        Text(
            text = "TIME TRACKED TODAY",
            style = DaycapType.MonoCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.sm))
        Text(
            text = if (usageLoaded) DaycapFormat.formatDuration(totalMs) else "—",
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
        )
        Spacer(Modifier.height(Space.xs))
        Text(
            text = "Apps Daycap can block",
            style = DaycapType.MonoCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.md))
        TimeMatrix(
            progress = dayProgress,
            signalCell = if (anyOverLimit) currentNow.hour else null,
        )
        Spacer(Modifier.height(Space.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "DAY PROGRESS",
                style = DaycapType.MonoCaption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${(dayProgress * 100).toInt()}% of day elapsed",
                style = DaycapType.MonoCaption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Compact summary: limited-app time + streak.
        Spacer(Modifier.height(Space.xl))
        HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
        Spacer(Modifier.height(Space.md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            StatCard(
                label = "In limited apps",
                value = if (usageLoaded) DaycapFormat.formatDuration(limitedMs) else "—",
                modifier = Modifier.weight(1f),
            )
            StatCard(
                label = "Streak",
                value = streakValue,
                caption = streakCaption,
                modifier = Modifier.weight(1f),
            )
        }
        if (exceptionLine != null) {
            Spacer(Modifier.height(Space.sm))
            Text(
                text = exceptionLine,
                style = DaycapType.MonoLabel,
                color = if (exceptionWarning) {
                    DaycapTheme.extended.signal
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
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
        Spacer(Modifier.height(Space.xl))
        SectionHeader(
            title = "Limits",
            actionLabel = if (rulesLoaded && rules.isNotEmpty()) "Manage" else null,
            onAction = if (rulesLoaded && rules.isNotEmpty()) onOpenLimits else null,
        )
        Spacer(Modifier.height(Space.xs))

        if (!rulesLoaded) {
            Spacer(Modifier.height(Space.sm))
            Text(
                text = "Loading limits…",
                style = DaycapType.MonoCaption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (rules.isEmpty()) {
            Spacer(Modifier.height(Space.sm))
            DaycapCard {
                Text(
                    text = "No limits yet",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Pick an app and set a daily limit or quiet hours. Daycap blocks it as soon as a limit is reached.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Space.lg))
                DaycapPrimaryButton(text = "Choose an app", onClick = onAddLimit)
            }
        } else {
            Spacer(Modifier.height(Space.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Open Limits",
                        onClick = onOpenLimits,
                    )
                    .padding(vertical = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (activeCount) {
                            0 -> "No active rules"
                            1 -> "1 active rule"
                            else -> "$activeCount active rules"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = when {
                            activeCount == 0 -> "All rules are paused. Turn one back on in Limits."
                            pausedCount > 0 -> "$pausedCount paused. View and edit in Limits."
                            else -> "View and edit in Limits."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(Space.xxl))
    }
}
