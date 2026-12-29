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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.greednim.daycap.domain.StreakCalculator
import dev.greednim.daycap.enforcement.ProtectionStatus
import dev.greednim.daycap.ui.AppViewModel
import dev.greednim.daycap.ui.DaycapFormat
import dev.greednim.daycap.ui.PermissionTarget
import dev.greednim.daycap.ui.components.DaycapCard
import dev.greednim.daycap.ui.components.DaycapPrimaryButton
import dev.greednim.daycap.ui.components.PermissionChecklist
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
    onOpenLimits: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val usage by viewModel.todayUsage.collectAsStateWithLifecycle()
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
    val overlayReady = permissions.overlayGranted || !currentSettings.isStrictArmed
    val setupComplete = permissions.blockingReady && overlayReady && diagnostics.serviceConnected
    val today = usage?.day ?: LocalDate.now()
    val usageMap = usage?.usageByPackage.orEmpty()
    val totalMs = usageMap.values.sum()
    val limitedMs = rules.sumOf { usageMap[it.packageName] ?: 0L }
    val activeCount = rules.count { it.enabled }
    val pausedCount = rules.size - activeCount
    val dayProgress = remember(today) {
        val now = java.time.LocalDateTime.now(ZoneId.systemDefault())
        (now.hour * 60 + now.minute) / (24f * 60f)
    }
    val statusLabel = when {
        needsAttention -> "PROTECTION OFF"
        currentSettings.isStrictArmed -> "PROTECTED · STRICT"
        else -> "PROTECTED · STANDARD"
    }
    val streakValue = if (streak == null || !streak.hasStarted) {
        "—"
    } else {
        DaycapFormat.formatDays(streak.currentStreak)
    }
    val streakCaption = when {
        streak == null || !streak.hasStarted -> "No limit yet"
        streak.todayKept == true -> "Best ${DaycapFormat.formatDays(streak.bestStreak)} · kept today"
        else -> "Over limit today · best ${DaycapFormat.formatDays(streak.bestStreak)}"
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
            StatusDot(label = statusLabel, active = !needsAttention)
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
                if (strictOverlayMissing) {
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
            text = DaycapFormat.formatDuration(totalMs),
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
        )
        Spacer(Modifier.height(Space.md))
        TimeMatrix(progress = dayProgress)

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
                value = DaycapFormat.formatDuration(limitedMs),
                modifier = Modifier.weight(1f),
            )
            StatCard(
                label = "Streak",
                value = streakValue,
                caption = streakCaption,
                modifier = Modifier.weight(1f),
            )
        }

        // Today stays a status dashboard; the full rule list and editing live in Limits.
        Spacer(Modifier.height(Space.xl))
        SectionHeader(
            title = "Limits",
            actionLabel = if (rules.isEmpty()) null else "Manage",
            onAction = if (rules.isEmpty()) null else onOpenLimits,
        )
        Spacer(Modifier.height(Space.xs))

        if (rules.isEmpty()) {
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
                    .clickable(onClick = onOpenLimits)
                    .padding(vertical = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (activeCount) {
                            0 -> "No active limits"
                            1 -> "1 active limit"
                            else -> "$activeCount active limits"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = when {
                            activeCount == 0 -> "All limits are paused. Turn one back on in Limits."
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
