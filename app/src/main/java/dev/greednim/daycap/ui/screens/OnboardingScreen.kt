package dev.greednim.daycap.ui.screens

import androidx.compose.foundation.shape.RoundedCornerShape
import dev.greednim.daycap.R
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.greednim.daycap.ui.AppViewModel
import dev.greednim.daycap.ui.PermissionTarget
import dev.greednim.daycap.ui.components.DaycapOutlinedButton
import dev.greednim.daycap.ui.components.DaycapPrimaryButton
import dev.greednim.daycap.ui.components.SectionHeader
import dev.greednim.daycap.ui.components.StatusDot
import dev.greednim.daycap.ui.components.StatusPill
import dev.greednim.daycap.ui.components.StatusTone
import dev.greednim.daycap.ui.theme.DaycapTheme
import dev.greednim.daycap.ui.theme.DaycapType
import dev.greednim.daycap.ui.theme.Space

private val STEP_LABEL_RES = listOf(
    R.string.welcome,
    R.string.usage_access_2,
    R.string.display_over_other_apps_2,
    R.string.optional,
)
private const val LAST_STEP = 3

@Composable
fun OnboardingScreen(
    viewModel: AppViewModel,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var step by rememberSaveable { mutableIntStateOf(0) }

    BackHandler(enabled = step > 0) { step -= 1 }

    val canAdvance = when (step) {
        0 -> true
        1 -> permissions.usageAccessGranted
        2 -> permissions.overlayGranted
        else -> permissions.blockingReady
    }
    val ctaLabel = when (step) {
        0 -> stringResource(R.string.get_started)
        1 -> if (permissions.usageAccessGranted) stringResource(R.string.continue_label) else stringResource(R.string.grant_usage_access_to_continue)
        2 -> if (permissions.overlayGranted) stringResource(R.string.continue_label) else stringResource(R.string.allow_display_over_other_apps_to)
        else -> if (permissions.blockingReady) stringResource(R.string.start_using_daycap) else stringResource(R.string.grant_required_access_to_continue)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (step > 0) {
                IconButton(onClick = { step -= 1 }, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                    )
                }
                Spacer(Modifier.size(Space.xs))
            }
            Text(
                text = stringResource(R.string.daycap),
                style = DaycapType.MonoLabel,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.weight(1f))
            StatusDot(label = stringResource(R.string.setup), active = true)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Space.xs),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            repeat(LAST_STEP + 1) { index ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .background(
                            if (index <= step) {
                                DaycapTheme.extended.dotOn
                            } else {
                                DaycapTheme.extended.dotOff
                            },
                        ),
                )
            }
        }
        Spacer(Modifier.height(Space.sm))
        Text(
            text = stringResource(
                R.string.onboarding_step_progress,
                step + 1,
                LAST_STEP + 1,
                stringResource(STEP_LABEL_RES[step]),
            ),
            style = DaycapType.MonoCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Box(modifier = Modifier.weight(1f)) {
            AnimatedContent(
                targetState = step,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(90)) },
                label = "onboardingStep",
            ) { current ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                ) {
                    when (current) {
                        0 -> WelcomeStep()
                        1 -> UsageAccessStep(
                            granted = permissions.usageAccessGranted,
                            onOpen = {
                                context.startActivity(
                                    viewModel.settingsIntent(PermissionTarget.USAGE_ACCESS),
                                )
                            },
                        )
                        2 -> OverlayStep(
                            granted = permissions.overlayGranted,
                            onOpen = {
                                context.startActivity(
                                    viewModel.settingsIntent(PermissionTarget.OVERLAY),
                                )
                            },
                        )
                        else -> OptionalStep(
                            notificationsGranted = permissions.notificationsGranted,
                            batteryGranted = permissions.ignoringBatteryOptimizations,
                            blockingReady = permissions.blockingReady,
                            onOpenNotifications = {
                                context.startActivity(
                                    viewModel.settingsIntent(PermissionTarget.NOTIFICATIONS),
                                )
                            },
                            onOpenBattery = {
                                context.startActivity(
                                    viewModel.settingsIntent(PermissionTarget.BATTERY),
                                )
                            },
                        )
                    }
                    Spacer(Modifier.height(Space.xl))
                }
            }
        }

        Column(modifier = Modifier.padding(bottom = Space.lg)) {
            DaycapPrimaryButton(
                text = ctaLabel,
                onClick = {
                    if (step < LAST_STEP) step += 1 else onDone()
                },
                enabled = canAdvance,
            )
        }
    }
}

@Composable
private fun WelcomeStep() {
    val howItWorks = listOf(
        stringResource(R.string.daycap_notices_which_app_is_open),
        stringResource(R.string.daily_limits_reset_at_midnight_quiet),
        stringResource(R.string.one_5_minute_pass_extends_a),
        stringResource(R.string.strict_mode_uses_a_full_screen),
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(Space.xxl))
        Text(
            text = stringResource(R.string.quiet_the_noise_nkeep_your_day),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(Space.md))
        Text(
            text = stringResource(R.string.daycap_blocks_apps_at_their_daily) +
                stringResource(R.string.and_stays_out_of_the_way),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.xxl))
        SectionHeader(title = stringResource(R.string.how_it_works))
        Spacer(Modifier.height(Space.md))
        howItWorks.forEachIndexed { index, line ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Box(
                    modifier = Modifier
                        .padding(top = Space.sm)
                        .size(6.dp)
                        .background(DaycapTheme.extended.dotOn, MaterialTheme.shapes.extraSmall),
                )
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (index != howItWorks.lastIndex) Spacer(Modifier.height(Space.md))
        }
    }
}

@Composable
private fun UsageAccessStep(
    granted: Boolean,
    onOpen: () -> Unit,
) {
    StepIntro(
        title = stringResource(R.string.measure_your_screen_time),
        description = stringResource(R.string.daycap_needs_usage_access_to_measure) +
            stringResource(R.string.that_powers_daily_limits_quiet_hours),
    )
    PermissionGateCard(
        title = stringResource(R.string.usage_access),
        description = stringResource(R.string.required_measures_how_long_each_app),
        granted = granted,
        actionLabel = stringResource(R.string.open_usage_access_2),
        onAction = onOpen,
    )
    Spacer(Modifier.height(Space.md))
    Text(
        text = stringResource(R.string.come_back_after_granting_access_this),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun OverlayStep(
    granted: Boolean,
    onOpen: () -> Unit,
) {
    StepIntro(
        title = stringResource(R.string.show_blocks_over_other_apps),
        description = stringResource(R.string.daycap_draws_a_full_screen_block) +
            stringResource(R.string.it_checks_which_app_is_open),
    )
    PermissionGateCard(
        title = stringResource(R.string.display_over_other_apps),
        description = stringResource(R.string.required_lets_daycap_show_the_block),
        granted = granted,
        actionLabel = stringResource(R.string.open_display_settings),
        onAction = onOpen,
    )
}

@Composable
private fun OptionalStep(
    notificationsGranted: Boolean,
    batteryGranted: Boolean,
    blockingReady: Boolean,
    onOpenNotifications: () -> Unit,
    onOpenBattery: () -> Unit,
) {
    StepIntro(
        title = stringResource(R.string.keep_the_service_reliable),
        description = stringResource(R.string.these_permissions_are_optional_the_notification) +
            stringResource(R.string.and_unrestricted_battery_helps_keep_the),
    )
    PermissionGateCard(
        title = stringResource(R.string.notifications_title),
        description = stringResource(R.string.shows_the_ongoing_protection_notification_while),
        granted = notificationsGranted,
        actionLabel = stringResource(R.string.open_notification_settings),
        onAction = onOpenNotifications,
        grantedLabel = stringResource(R.string.ready_uppercase),
        ungrantedLabel = stringResource(R.string.optional),
        ungrantedTone = StatusTone.NEUTRAL,
    )
    Spacer(Modifier.height(Space.md))
    PermissionGateCard(
        title = stringResource(R.string.battery_unrestricted),
        description = stringResource(R.string.keeps_the_system_from_pausing_the),
        granted = batteryGranted,
        actionLabel = stringResource(R.string.open_battery_settings),
        onAction = onOpenBattery,
        grantedLabel = stringResource(R.string.ready_uppercase),
        ungrantedLabel = stringResource(R.string.optional),
        ungrantedTone = StatusTone.NEUTRAL,
    )
    Spacer(Modifier.height(Space.lg))
    if (blockingReady) {
        StatusDot(label = stringResource(R.string.required_access_ready), active = true)
    } else {
        Text(
            text = stringResource(R.string.grant_usage_access_and_display_over),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, DaycapTheme.extended.signal, MaterialTheme.shapes.extraSmall)
                .background(DaycapTheme.extended.signalSoft)
                .padding(Space.md),
            style = MaterialTheme.typography.bodyMedium,
            color = DaycapTheme.extended.signal,
        )
    }
}

@Composable
private fun StepIntro(title: String, description: String) {
    Spacer(Modifier.height(Space.xl))
    Text(
        text = title,
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Spacer(Modifier.height(Space.md))
    Text(
        text = description,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Space.xl))
}

@Composable
private fun PermissionGateCard(
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    grantedLabel: String? = null,
    ungrantedLabel: String? = null,
    ungrantedTone: StatusTone = StatusTone.WARNING,
) {
    val resolvedGrantedLabel = grantedLabel ?: stringResource(R.string.ready_uppercase)
    val resolvedUngrantedLabel = ungrantedLabel ?: stringResource(R.string.needed_uppercase)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
            .border(1.dp, DaycapTheme.extended.hairline, RoundedCornerShape(14.dp))
            .padding(Space.lg),
    ) {
        StatusPill(
            text = if (granted) resolvedGrantedLabel else resolvedUngrantedLabel,
            tone = if (granted) StatusTone.POSITIVE else ungrantedTone,
        )
        Spacer(Modifier.height(Space.md))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(Space.xs))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!granted) {
            Spacer(Modifier.height(Space.lg))
            DaycapOutlinedButton(
                text = actionLabel,
                onClick = onAction,
            )
        }
    }
}
