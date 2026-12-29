package dev.greednim.daycap.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.greednim.daycap.ui.AppViewModel
import dev.greednim.daycap.ui.PermissionTarget
import dev.greednim.daycap.ui.components.DaycapPrimaryButton
import dev.greednim.daycap.ui.components.PermissionChecklist
import dev.greednim.daycap.ui.components.SectionHeader
import dev.greednim.daycap.ui.components.StatusDot
import dev.greednim.daycap.ui.theme.DaycapTheme
import dev.greednim.daycap.ui.theme.DaycapType
import dev.greednim.daycap.ui.theme.Space

private val howItWorks = listOf(
    "Event-driven Accessibility service detects the foreground app instantly — no polling loop.",
    "Daily limits reset at midnight; quiet hours can span overnight.",
    "A 5-minute emergency pass bypasses a daily limit once, never quiet hours.",
    "Strict mode swaps the overlay for a full-screen block and protects rule changes with a PIN.",
)

@Composable
fun OnboardingScreen(
    viewModel: AppViewModel,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val canContinue = permissions.blockingReady

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "DAYCAP",
                style = DaycapType.MonoLabel,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.weight(1f))
            StatusDot(label = "LOCAL ONLY", active = true)
        }

        Spacer(Modifier.height(Space.xxxl))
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
            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.md)) {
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

        Spacer(Modifier.height(Space.xxl))
        SectionHeader(title = "Setup checklist")
        Spacer(Modifier.height(Space.md))
        Text(
            text = "Allow these so Daycap can enforce limits. Tap any row to open its settings screen, then return here.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.sm))
        PermissionChecklist(
            permissions = permissions,
            strictArmed = false,
            onPermissionClick = { target: PermissionTarget ->
                context.startActivity(viewModel.settingsIntent(target))
            },
            onAppInfoClick = {
                context.startActivity(viewModel.settingsIntent(PermissionTarget.APP_DETAILS))
            },
        )

        Spacer(Modifier.height(Space.lg))
        if (!canContinue) {
            Text(
                text = "Usage access and Accessibility are required before blocking can work. " +
                    "Display over other apps is recommended for strict mode.",
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, DaycapTheme.extended.signal, MaterialTheme.shapes.extraSmall)
                    .background(DaycapTheme.extended.signalSoft)
                    .padding(Space.md),
                style = MaterialTheme.typography.bodyMedium,
                color = DaycapTheme.extended.signal,
            )
            Spacer(Modifier.height(Space.md))
        }
        DaycapPrimaryButton(
            text = "Start using Daycap",
            onClick = onDone,
            enabled = canContinue,
        )
        Spacer(Modifier.height(Space.sm))
        TextButton(
            onClick = onDone,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "SET UP LATER",
                style = DaycapType.MonoLabel,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(Space.md))
        HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
        Spacer(Modifier.height(Space.md))
        Text(
            text = "NO ACCOUNT · NO NETWORK · NO POLLING LOOP",
            modifier = Modifier.fillMaxWidth(),
            style = DaycapType.MonoCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Space.lg))
    }
}
