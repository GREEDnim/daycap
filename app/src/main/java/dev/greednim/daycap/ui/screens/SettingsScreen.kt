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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.greednim.daycap.ui.AppViewModel
import dev.greednim.daycap.ui.DaycapFormat
import dev.greednim.daycap.ui.PermissionTarget
import dev.greednim.daycap.ui.components.DaycapCard
import dev.greednim.daycap.ui.components.DaycapOutlinedButton
import dev.greednim.daycap.ui.components.PermissionChecklist
import dev.greednim.daycap.ui.components.PinSetDialog
import dev.greednim.daycap.ui.components.PinVerifyDialog
import dev.greednim.daycap.ui.components.SectionHeader
import dev.greednim.daycap.ui.components.StatusPill
import dev.greednim.daycap.ui.components.StatusTone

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
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.weight(1f))
            StatusPill("v0.1.0", StatusTone.NEUTRAL)
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = "Permissions, strict mode, and protection diagnostics.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(20.dp))
        SectionHeader(title = "Permissions")
        DaycapCard {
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
        }

        Spacer(Modifier.height(20.dp))
        SectionHeader(title = "Strict mode")
        DaycapCard {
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
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = current.isStrictArmed,
                    enabled = current.hasPin,
                    onCheckedChange = { checked ->
                        if (checked) {
                            viewModel.setStrictMode(true)
                        } else {
                            showDisableStrict = true
                        }
                    },
                )
            }

            if (!current.hasPin) {
                Spacer(Modifier.height(14.dp))
                DaycapOutlinedButton(
                    text = "Set PIN",
                    onClick = { showSetPin = true },
                )
            }

            if (current.isStrictArmed) {
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                Spacer(Modifier.height(12.dp))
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
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = current.strictAutoHome,
                        onCheckedChange = { viewModel.setStrictAutoHome(it) },
                    )
                }
                if (!permissions.overlayGranted) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Display over other apps is off. Strict mode will fall back to the " +
                            "accessibility overlay without the hard block screen.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (current.hasPin) {
                    TextButton(onClick = { showChangePin = true }) {
                        Text("Change PIN", style = MaterialTheme.typography.labelLarge)
                    }
                    if (!current.isStrictArmed) {
                        TextButton(onClick = { showRemovePin = true }) {
                            Text(
                                text = "Remove PIN",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
            if (current.isStrictArmed) {
                Text(
                    text = "Turn off strict mode to remove the PIN.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Forgot PIN? Clear Daycap's app data or reinstall to reset it.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(20.dp))
        SectionHeader(title = "Diagnostics")
        DaycapCard {
            Text(
                text = "Live enforcement state from the accessibility service.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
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
                Spacer(Modifier.height(4.dp))
                diagnostics.degradedReasons.forEach { reason ->
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(4.dp))
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        SectionHeader(title = "About")
        DaycapCard {
            Text(
                text = "Daycap 0.1.0",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Local-only personal blocker. No account, no network, no analytics, " +
                    "no ads. Data stays on this device.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(28.dp))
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
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = if (warning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}
