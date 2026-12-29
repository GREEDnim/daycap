package dev.greednim.daycap.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import dev.greednim.daycap.ui.components.StatusPill
import dev.greednim.daycap.ui.components.StatusTone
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
    val passPackages = remember(passesToday) { passesToday.map { it.packageName }.toSet() }
    val sortedRules = remember(rules, usageMap) {
        rules.sortedWith(
            compareByDescending<Rule> { it.enabled }
                .thenByDescending { usageMap[it.packageName] ?: 0L }
                .thenBy { it.appName.lowercase() },
        )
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
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.weight(1f))
            StatusPill(
                text = if (currentSettings.isStrictArmed) "STRICT MODE" else "STANDARD",
                tone = if (currentSettings.isStrictArmed) StatusTone.WARNING else StatusTone.POSITIVE,
            )
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = "Today",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = DaycapFormat.formatDay(today),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(18.dp))

        DaycapCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPill(
                    text = if (protection.blockingActive && !needsAttention) "PROTECTED" else "ATTENTION",
                    tone = if (protection.blockingActive && !needsAttention) {
                        StatusTone.POSITIVE
                    } else {
                        StatusTone.WARNING
                    },
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (currentSettings.isStrictArmed) "Strict enforcement" else "Overlay enforcement",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = protection.summary,
                style = MaterialTheme.typography.titleMedium,
                color = if (needsAttention) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            if (strictOverlayMissing) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Strict mode is degraded: allow Display over other apps for the hard block screen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            diagnostics.degradedReasons.forEach { reason ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        val overlayReady = permissions.overlayGranted || !currentSettings.isStrictArmed
        val setupComplete = permissions.blockingReady &&
            overlayReady &&
            diagnostics.serviceConnected
        if (setupComplete) {
            DaycapCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Setup complete",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(2.dp))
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
                    }
                    StatusPill("Ready", StatusTone.POSITIVE)
                }
            }
        } else {
            DaycapCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Finish setup",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    StatusPill("Action needed", StatusTone.WARNING)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Tap an item to open the right settings screen, then come back.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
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
        }

        if (streak != null) {
            Spacer(Modifier.height(12.dp))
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
                Spacer(Modifier.height(10.dp))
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
                                text = "Current streak",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = DaycapFormat.formatDays(streak.currentStreak),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Best · 60 days",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = DaycapFormat.formatDays(streak.bestStreak),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = when {
                            streak.todayKept != true ->
                                "A daily limit was exceeded today, so the current streak is 0. " +
                                    "Tomorrow starts fresh."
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
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val totalMs = usageMap.values.sum()
            val limitedMs = rules.sumOf { usageMap[it.packageName] ?: 0L }
            StatCard(
                label = "Tracked today",
                value = DaycapFormat.formatDuration(totalMs),
                modifier = Modifier.weight(1f),
            )
            StatCard(
                label = "In limited apps",
                value = DaycapFormat.formatDuration(limitedMs),
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(18.dp))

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
                Spacer(Modifier.height(16.dp))
                DaycapPrimaryButton(text = "Choose an app", onClick = onAddLimit)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

        Spacer(Modifier.height(24.dp))
        Text(
            text = "No account. No network. No polling loop.",
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
    }
}
