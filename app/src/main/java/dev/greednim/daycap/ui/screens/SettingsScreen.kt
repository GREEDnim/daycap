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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.greednim.daycap.ui.AppViewModel
import dev.greednim.daycap.ui.DaycapFormat
import dev.greednim.daycap.ui.PermissionTarget
import dev.greednim.daycap.ui.components.DaycapOutlinedButton
import dev.greednim.daycap.ui.components.PermissionChecklist
import dev.greednim.daycap.ui.components.PinSetDialog
import dev.greednim.daycap.ui.components.PinVerifyDialog
import dev.greednim.daycap.ui.components.SectionHeader
import dev.greednim.daycap.ui.components.StatusDot
import dev.greednim.daycap.ui.theme.DaycapTheme
import dev.greednim.daycap.ui.theme.DaycapType
import dev.greednim.daycap.ui.theme.Space

@Composable
fun SettingsScreen(
    viewModel: AppViewModel,
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val current = settings ?: return

    var showSetPin by remember { mutableStateOf(false) }
    var showChangePin by remember { mutableStateOf(false) }
    var showRemovePin by remember { mutableStateOf(false) }
    var showDisableStrict by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "DAYCAP",
                style = DaycapType.MonoLabel,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.weight(1f))
            StatusDot(label = "v0.1.0", active = true)
        }
        Spacer(Modifier.height(Space.xl))
        Text(
            text = "Settings",
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = "Permissions, strict mode, and protection diagnostics.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(Space.xl))
        SectionHeader(title = "Permissions")
        Spacer(Modifier.height(Space.xs))
        PermissionChecklist(
            permissions = permissions,
            strictArmed = current.isStrictArmed,
            onPermissionClick = { target: PermissionTarget ->
                context.startActivity(viewModel.settingsIntent(target))
            },
            onAppInfoClick = {
                context.startActivity(viewModel.settingsIntent(PermissionTarget.APP_DETAILS))
            },
        )
        Spacer(Modifier.height(Space.sm))
        TextButton(
            onClick = { viewModel.reopenOnboarding() },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 4.dp),
        ) {
            Text("OPEN SETUP GUIDE", style = DaycapType.MonoLabel)
        }

        Spacer(Modifier.height(Space.xl))
        SectionHeader(title = "Strict mode")
        Spacer(Modifier.height(Space.md))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Strict mode",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (current.hasPin) {
                        "Hard full-screen block with no emergency pass. Rule changes require your PIN."
                    } else {
                        "Set a 4–6 digit PIN first to enable the hard full-screen block."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(Space.md))
            Switch(
                checked = current.isStrictArmed,
                enabled = current.hasPin,
                modifier = Modifier.semantics { contentDescription = "Strict mode" },
                onCheckedChange = { checked ->
                    if (checked) {
                        viewModel.setStrictMode(true)
                    } else {
                        showDisableStrict = true
                    }
                },
                colors = SwitchDefaults.colors(
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    uncheckedBorderColor = DaycapTheme.extended.hairline,
                ),
            )
        }

        if (!current.hasPin) {
            Spacer(Modifier.height(Space.md))
            DaycapOutlinedButton(
                text = "Set PIN",
                onClick = { showSetPin = true },
            )
        }

        if (current.isStrictArmed) {
            Spacer(Modifier.height(Space.lg))
            HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
            Spacer(Modifier.height(Space.md))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-return Home",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Send blocked apps straight Home instead of showing the hard block screen.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(Space.md))
                Switch(
                    checked = current.strictAutoHome,
                    onCheckedChange = { viewModel.setStrictAutoHome(it) },
                    modifier = Modifier.semantics { contentDescription = "Auto-return Home" },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        uncheckedBorderColor = DaycapTheme.extended.hairline,
                    ),
                )
            }
            if (!permissions.overlayGranted) {
                Spacer(Modifier.height(Space.sm))
                Text(
                    text = "Display over other apps is off. Strict mode will fall back to the " +
                        "accessibility overlay without the hard block screen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = DaycapTheme.extended.signal,
                )
            }
        }

        Spacer(Modifier.height(Space.md))
        HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
        Spacer(Modifier.height(Space.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (current.hasPin) {
                TextButton(onClick = { showChangePin = true }) {
                    Text("CHANGE PIN", style = DaycapType.MonoLabel)
                }
                if (!current.isStrictArmed) {
                    TextButton(onClick = { showRemovePin = true }) {
                        Text(
                            text = "REMOVE PIN",
                            style = DaycapType.MonoLabel,
                            color = DaycapTheme.extended.signal,
                        )
                    }
                }
            }
        }
        if (current.isStrictArmed) {
            Text(
                text = "Turn off strict mode to remove the PIN.",
                style = DaycapType.MonoCaption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(Space.xs))
        Text(
            text = "Forgot PIN? Clear Daycap's app data or reinstall to reset it.",
            style = DaycapType.MonoCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(Space.xl))
        SectionHeader(title = "Diagnostics")
        Spacer(Modifier.height(Space.md))
        Text(
            text = "Live enforcement state from the accessibility service.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.md))
        DiagnosticRow(
            label = "Service",
            value = if (diagnostics.serviceConnected) "Connected" else "Not connected",
            warning = !diagnostics.serviceConnected,
        )
        DiagnosticRow(
            label = "Rules loaded",
            value = diagnostics.rulesCount.toString(),
        )
        DiagnosticRow(
            label = "Active rules in store",
            value = rules.size.toString(),
        )
        DiagnosticRow(
            label = "Last foreground",
            value = diagnostics.lastForegroundPackage ?: "—",
        )
        DiagnosticRow(
            label = "Last decision",
            value = diagnostics.lastDecision ?: "—",
        )
        DiagnosticRow(
            label = "Last decision at",
            value = diagnostics.lastDecisionAtMs?.let { DaycapFormat.formatClockTime(it) } ?: "—",
        )
        DiagnosticRow(
            label = "Next boundary",
            value = diagnostics.nextBoundaryAtMs?.let { DaycapFormat.formatClockTime(it) } ?: "—",
        )
        DiagnosticRow(
            label = "Active block",
            value = diagnostics.blockedPackage?.let { pkg ->
                val mode = diagnostics.presentation?.name?.replace('_', ' ')?.lowercase()
                if (mode != null) "$pkg · $mode" else pkg
            } ?: "None",
        )
        DiagnosticRow(
            label = "Overlay",
            value = diagnostics.activeOverlayPackage ?: "None",
        )
        if (diagnostics.degradedReasons.isNotEmpty()) {
            Spacer(Modifier.height(Space.sm))
            diagnostics.degradedReasons.forEach { reason ->
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = DaycapTheme.extended.signal,
                )
                Spacer(Modifier.height(Space.xs))
            }
        }

        Spacer(Modifier.height(Space.xl))
        SectionHeader(title = "About")
        Spacer(Modifier.height(Space.md))
        Text(
            text = "Daycap 0.1.0",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(Space.xs))
        Text(
            text = "Local-only personal blocker. No account, no network, no analytics, " +
                "no ads. Data stays on this device.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.xxl))
        Text(
            text = "NO ACCOUNT · NO NETWORK · NO POLLING LOOP",
            modifier = Modifier.fillMaxWidth(),
            style = DaycapType.MonoCaption,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.lg))
    }

    if (showSetPin) {
        PinSetDialog(
            title = "Set strict PIN",
            message = "Choose a 4–6 digit PIN. Strict mode and rule changes will require it.",
            requireCurrent = false,
            confirmLabel = "Set PIN",
            onDismiss = { showSetPin = false },
            onSubmit = { _, newPin, done -> viewModel.setPin(newPin, done) },
        )
    }
    if (showChangePin) {
        PinSetDialog(
            title = "Change PIN",
            message = "Enter your current PIN, then choose a new 4–6 digit PIN.",
            requireCurrent = true,
            confirmLabel = "Change PIN",
            onDismiss = { showChangePin = false },
            onSubmit = { currentPin, newPin, done -> viewModel.changePin(currentPin, newPin, done) },
        )
    }
    if (showRemovePin) {
        PinVerifyDialog(
            title = "Remove PIN",
            message = "Enter your current PIN to remove it.",
            confirmLabel = "Remove PIN",
            onDismiss = { showRemovePin = false },
            onVerified = { showRemovePin = false },
            verify = viewModel::removePin,
        )
    }
    if (showDisableStrict) {
        PinVerifyDialog(
            title = "Turn off strict mode",
            message = "Enter your PIN to return to the normal block overlay.",
            confirmLabel = "Turn off",
            onDismiss = { showDisableStrict = false },
            onVerified = {
                showDisableStrict = false
                viewModel.setStrictMode(false)
            },
            verify = viewModel::verifyPin,
        )
    }
}

@Composable
private fun DiagnosticRow(
    label: String,
    value: String,
    warning: Boolean = false,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = Space.xs)) {
        Text(
            text = label.uppercase(),
            style = DaycapType.MonoCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = DaycapType.MonoLabel,
            color = if (warning) DaycapTheme.extended.signal else MaterialTheme.colorScheme.onSurface,
        )
    }
}
