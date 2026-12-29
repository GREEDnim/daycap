package dev.greednim.daycap.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.greednim.daycap.domain.StreakCalculator
import dev.greednim.daycap.domain.model.Rule
import dev.greednim.daycap.enforcement.ProtectionStatus
import dev.greednim.daycap.ui.AppViewModel
import dev.greednim.daycap.ui.DaycapFormat
import dev.greednim.daycap.ui.PermissionTarget
import dev.greednim.daycap.ui.components.DaycapCard
import dev.greednim.daycap.ui.components.DaycapPrimaryButton
import dev.greednim.daycap.ui.components.PermissionChecklist
import dev.greednim.daycap.ui.components.RuleCard
import dev.greednim.daycap.ui.components.SectionHeader
import dev.greednim.daycap.ui.components.StatCard
import dev.greednim.daycap.ui.components.StatusDot
import dev.greednim.daycap.ui.components.StatusPill
import dev.greednim.daycap.ui.components.StatusTone
import dev.greednim.daycap.ui.components.TimeMatrix
import dev.greednim.daycap.ui.theme.DaycapTheme
import dev.greednim.daycap.ui.theme.DaycapType
import dev.greednim.daycap.ui.theme.Space
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun TodayScreen(
    viewModel: AppViewModel,
    onAddLimit: () -> Unit,
    onOpenRule: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val usage by viewModel.todayUsage.collectAsStateWithLifecycle()
    val passesToday by viewModel.todayPasses.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
    val insights by viewModel.insights.collectAsStateWithLifecycle()
    val context = LocalContext.current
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

    val protection = remember(permissions, diagnostics) {
        ProtectionStatus(permissions = permissions, runtime = diagnostics)
    }
    val strictOverlayMissing = currentSettings.isStrictArmed && !permissions.overlayGranted
    val needsAttention = !protection.blockingActive || protection.degraded || strictOverlayMissing
    val today = usage?.day ?: LocalDate.now()
    val usageMap = usage?.usageByPackage.orEmpty()
    val totalMs = usageMap.values.sum()
    val passPackages = remember(passesToday) { passesToday.map { it.packageName }.toSet() }
    val sortedRules = remember(rules, usageMap) {
        rules.sortedWith(
            compareByDescending<Rule> { it.enabled }
                .thenByDescending { usageMap[it.packageName] ?: 0L }
                .thenBy { it.appName.lowercase() },
        )
    }
    val dayProgress = remember(today) {
        val now = java.time.LocalDateTime.now(ZoneId.systemDefault())
        (now.hour * 60 + now.minute) / (24f * 60f)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "DAYCAP",
                style = DaycapType.MonoLabel,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.weight(1f))
            StatusDot(
                label = if (currentSettings.isStrictArmed) "STRICT" else "STANDARD",
                active = !needsAttention,
            )
        }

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

        // Signature move: large tabular readout + 24-cell time matrix.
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
            text = DaycapFormat.formatDuration(totalMs),
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
        )
        Spacer(Modifier.height(Space.md))
        TimeMatrix(progress = dayProgress)
        Spacer(Modifier.height(Space.xl))

        // Protection state: one signal row, not a nested card with duplicate labels.
        if (needsAttention) {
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
                if (strictOverlayMissing) {
                    Spacer(Modifier.height(Space.xs))
                    Text(
                        text = "Strict mode is degraded: allow Display over other apps for the hard block screen.",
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
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusDot(label = "PROTECTION ACTIVE", active = true)
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (currentSettings.isStrictArmed) "Strict enforcement" else "Overlay enforcement",
                    style = DaycapType.MonoCaption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(
                modifier = Modifier.padding(top = Space.md),
                thickness = 1.dp,
                color = DaycapTheme.extended.hairline,
            )
        }

        Spacer(Modifier.height(Space.xl))

        val overlayReady = permissions.overlayGranted || !currentSettings.isStrictArmed
        val setupComplete = permissions.blockingReady &&
            overlayReady &&
            diagnostics.serviceConnected
        if (setupComplete) {
            Text(
                text = "SETUP COMPLETE",
                style = DaycapType.MonoLabel,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Space.xs))
            Text(
                text = when {
                    currentSettings.isStrictArmed && !permissions.ignoringBatteryOptimizations ->
                        "Strict mode is ready. Battery exemption is optional."
                    !permissions.ignoringBatteryOptimizations && !permissions.overlayGranted ->
                        "Required permissions are ready. Overlay and battery exemption are optional."
                    !permissions.ignoringBatteryOptimizations ->
                        "Required permissions are ready. Battery exemption is optional."
                    !permissions.overlayGranted ->
                        "Required permissions are ready. Overlay is optional unless you enable strict mode."
                    else -> "All permissions and battery exemption are ready."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "FINISH SETUP",
                    style = DaycapType.MonoLabel,
                    color = DaycapTheme.extended.signal,
                    modifier = Modifier.weight(1f),
                )
                StatusPill("Action needed", StatusTone.WARNING)
            }
            Spacer(Modifier.height(Space.sm))
            Text(
                text = "Tap an item to open the right settings screen, then come back.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Space.md))
            PermissionChecklist(
                permissions = permissions,
                strictArmed = currentSettings.isStrictArmed,
                onPermissionClick = { target: PermissionTarget ->
                    context.startActivity(viewModel.settingsIntent(target))
                },
                onAppInfoClick = {
                    context.startActivity(viewModel.settingsIntent(PermissionTarget.APP_DETAILS))
                },
            )
        }

        if (streak != null) {
            Spacer(Modifier.height(Space.xl))
            HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
            Spacer(Modifier.height(Space.md))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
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
            Spacer(Modifier.height(Space.md))
            if (!streak.hasStarted) {
                Text(
                    text = "Add an enabled daily limit to start a streak. A day counts when every limited app stays at or under its cap.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CURRENT STREAK",
                            style = DaycapType.MonoCaption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = DaycapFormat.formatDays(streak.currentStreak),
                            style = DaycapType.TabularStat,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "BEST · 60 DAYS",
                            style = DaycapType.MonoCaption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = DaycapFormat.formatDays(streak.bestStreak),
                            style = DaycapType.TabularStat,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Spacer(Modifier.height(Space.sm))
                Text(
                    text = when {
                        streak.todayKept != true ->
                            "A daily limit was exceeded today, so the current streak is 0. Tomorrow starts fresh."
                        streak.currentStreak <= 1 ->
                            "Today is kept. Every limited app is under its cap."
                        else ->
                            "Every limited app is under its cap today. Keep the run going."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(Space.xl))
        val limitedMs = rules.sumOf { usageMap[it.packageName] ?: 0L }
        StatCard(
            label = "In limited apps",
            value = DaycapFormat.formatDuration(limitedMs),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(Space.xl))

        SectionHeader(
            title = "Your limits",
            actionLabel = "Add app",
            onAction = onAddLimit,
        )

        if (sortedRules.isEmpty()) {
            DaycapCard {
                Text(
                    text = "No limits yet",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Pick an app to set a daily cap or quiet hours. Blocks happen instantly when a limit is reached.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Space.lg))
                DaycapPrimaryButton(text = "Choose an app", onClick = onAddLimit)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                sortedRules.forEach { rule ->
                    RuleCard(
                        rule = rule,
                        usageMs = usageMap[rule.packageName] ?: 0L,
                        passUsed = rule.packageName in passPackages,
                        onClick = { onOpenRule(rule.packageName) },
                    )
                }
            }
        }

        Spacer(Modifier.height(Space.xxl))
        Text(
            text = "NO ACCOUNT · NO NETWORK · NO POLLING LOOP",
            modifier = Modifier.fillMaxWidth(),
            style = DaycapType.MonoCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Space.sm))
    }
}
