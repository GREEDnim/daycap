package dev.greednim.daycap.ui.screens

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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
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

private val howItWorks = listOf(
    "Event-driven Accessibility service detects the foreground app instantly — no polling loop.",
    "Daily limits reset at midnight; quiet hours can span overnight.",
    "A 5-minute emergency pass bypasses a daily limit once, never quiet hours.",
    "Strict mode swaps the overlay for a full-screen block and protects rule changes with a PIN.",
)

private val STEP_LABELS = listOf("WELCOME", "USAGE ACCESS", "ACCESSIBILITY", "OPTIONAL")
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
        2 -> permissions.accessibilityEnabled
        else -> permissions.blockingReady
    }
    val ctaLabel = when (step) {
        0 -> "Get started"
        1 -> if (permissions.usageAccessGranted) "Continue" else "Grant usage access to continue"
        2 -> if (permissions.accessibilityEnabled) "Continue" else "Enable Accessibility to continue"
        else -> if (permissions.blockingReady) "Start using Daycap" else "Required permissions missing"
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
                        contentDescription = "Back",
                    )
                }
                Spacer(Modifier.size(Space.xs))
            }
            Text(
                text = "DAYCAP",
                style = DaycapType.MonoLabel,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.weight(1f))
            StatusDot(label = "LOCAL ONLY", active = true)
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
            text = "STEP 0${step + 1} / 0${LAST_STEP + 1} · ${STEP_LABELS[step]}",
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
                        2 -> AccessibilityStep(
                            granted = permissions.accessibilityEnabled,
                            onOpen = {
                                context.startActivity(
                                    viewModel.settingsIntent(PermissionTarget.ACCESSIBILITY),
                                )
                            },
                            onOpenAppInfo = {
                                context.startActivity(
                                    viewModel.settingsIntent(PermissionTarget.APP_DETAILS),
                                )
                            },
                        )
                        else -> OptionalStep(
                            overlayGranted = permissions.overlayGranted,
                            batteryGranted = permissions.ignoringBatteryOptimizations,
                            blockingReady = permissions.blockingReady,
                            onOpenOverlay = {
                                context.startActivity(
                                    viewModel.settingsIntent(PermissionTarget.OVERLAY),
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
            Text(
                text = "NO ACCOUNT · NO NETWORK · NO POLLING LOOP",
                modifier = Modifier.fillMaxWidth(),
                style = DaycapType.MonoCaption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Space.md))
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
    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(Space.xxl))
        Text(
            text = "Quiet the noise.\nKeep your day.",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(Space.md))
        Text(
            text = "Daycap blocks apps at their daily limit or during quiet hours, " +
                "and gets out of the way the rest of the time.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.xxl))
        SectionHeader(title = "How it works")
        Spacer(Modifier.height(Space.md))
        howItWorks.forEachIndexed { index, line ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Box(
                    modifier = Modifier
                        .padding(top = 7.dp)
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
        title = "Count today's screen time",
        description = "Daycap needs Usage access to see which apps you open and for how long. " +
            "This powers daily limits, quiet hours and streaks — everything stays on this phone.",
    )
    PermissionGateCard(
        title = "Usage access",
        description = "Required — counts today's screen time per app.",
        granted = granted,
        actionLabel = "Open usage access",
        onAction = onOpen,
    )
    Spacer(Modifier.height(Space.md))
    Text(
        text = "Return to Daycap after granting access — this screen updates automatically.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun AccessibilityStep(
    granted: Boolean,
    onOpen: () -> Unit,
    onOpenAppInfo: () -> Unit,
) {
    StepIntro(
        title = "Detect the app in front",
        description = "Daycap uses an event-driven Accessibility service to notice which app comes " +
            "to the foreground so blocks happen instantly. It only receives window-change events — " +
            "it never reads screen content or keystrokes.",
    )
    PermissionGateCard(
        title = "Accessibility service",
        description = "Required — detects the foreground app so blocks are instant.",
        granted = granted,
        actionLabel = "Open accessibility",
        onAction = onOpen,
    )
    if (!granted) {
        Spacer(Modifier.height(Space.md))
        Text(
            text = "Sideloaded on Android 13+? If Daycap is greyed out in Accessibility, " +
                "allow restricted settings first.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onOpenAppInfo) {
            Text(
                text = "OPEN APP INFO",
                style = DaycapType.MonoLabel,
                color = DaycapTheme.extended.signal,
            )
        }
    }
}

@Composable
private fun OptionalStep(
    overlayGranted: Boolean,
    batteryGranted: Boolean,
    blockingReady: Boolean,
    onOpenOverlay: () -> Unit,
    onOpenBattery: () -> Unit,
) {
    StepIntro(
        title = "Make blocking stronger",
        description = "Two optional permissions make enforcement harder to bypass. " +
            "You can change these later in Settings.",
    )
    PermissionGateCard(
        title = "Display over other apps",
        description = "Needed for strict mode's full-screen hard block. The normal block overlay works without it.",
        granted = overlayGranted,
        actionLabel = "Open display settings",
        onAction = onOpenOverlay,
        grantedLabel = "READY",
        ungrantedLabel = "OPTIONAL",
        ungrantedTone = StatusTone.NEUTRAL,
    )
    Spacer(Modifier.height(Space.md))
    PermissionGateCard(
        title = "Battery unrestricted",
        description = "Keeps Nothing OS from pausing the Accessibility service in the background.",
        granted = batteryGranted,
        actionLabel = "Open battery settings",
        onAction = onOpenBattery,
        grantedLabel = "READY",
        ungrantedLabel = "OPTIONAL",
        ungrantedTone = StatusTone.NEUTRAL,
    )
    Spacer(Modifier.height(Space.lg))
    if (blockingReady) {
        StatusDot(label = "REQUIRED PERMISSIONS READY", active = true)
    } else {
        Text(
            text = "Usage access and Accessibility are required before blocking can work.",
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
    grantedLabel: String = "READY",
    ungrantedLabel: String = "NEEDED",
    ungrantedTone: StatusTone = StatusTone.WARNING,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.extraSmall)
            .border(1.dp, DaycapTheme.extended.hairline, MaterialTheme.shapes.extraSmall)
            .padding(Space.lg),
    ) {
        StatusPill(
            text = if (granted) grantedLabel else ungrantedLabel,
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
