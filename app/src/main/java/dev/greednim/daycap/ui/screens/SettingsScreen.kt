package dev.greednim.daycap.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.greednim.daycap.enforcement.BlockActivity
import dev.greednim.daycap.enforcement.BlockContent
import dev.greednim.daycap.ui.AppViewModel
import dev.greednim.daycap.ui.DaycapFormat
import dev.greednim.daycap.ui.PermissionTarget
import dev.greednim.daycap.ui.components.DaycapHeader
import dev.greednim.daycap.ui.components.DaycapOutlinedButton
import dev.greednim.daycap.ui.components.PermissionChecklist
import dev.greednim.daycap.ui.components.PinSetDialog
import dev.greednim.daycap.ui.components.PinVerifyDialog
import dev.greednim.daycap.ui.components.SectionHeader
import dev.greednim.daycap.ui.theme.DaycapTheme
import dev.greednim.daycap.ui.theme.DaycapType
import dev.greednim.daycap.ui.theme.Space
import java.time.LocalDate

@Composable
fun SettingsScreen(
    viewModel: AppViewModel,
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
    val protection by viewModel.protection.collectAsStateWithLifecycle()
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val current = settings ?: return

    var showSetPin by remember { mutableStateOf(false) }
    var showChangePin by remember { mutableStateOf(false) }
    var showRemovePin by remember { mutableStateOf(false) }
    var showEnableStrict by remember { mutableStateOf(false) }
    var showDisableStrict by remember { mutableStateOf(false) }
    var showDiagnostics by rememberSaveable { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            viewModel.exportData(uri) { ok ->
                viewModel.showMessage(if (ok) "Data exported" else "Couldn't export data")
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .then(
                if (LocalConfiguration.current.screenWidthDp >= 600) {
                    Modifier.navigationBarsPadding()
                } else {
                    Modifier
                },
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        DaycapHeader(status = protection)
        Spacer(Modifier.height(Space.xl))
        Text(
            text = "Settings",
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = "Permissions, strict mode, and service status.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(Space.xl))
        SectionHeader(title = "Permissions")
        Spacer(Modifier.height(Space.xs))
        PermissionChecklist(
            permissions = permissions,
            strictArmed = current.isStrictArmed,
            serviceConnected = diagnostics.serviceConnected,
            onPermissionClick = { target: PermissionTarget ->
                context.startActivity(viewModel.settingsIntent(target))
            },
            onAppInfoClick = {
                context.startActivity(viewModel.settingsIntent(PermissionTarget.APP_DETAILS))
            },
        )
        Spacer(Modifier.height(Space.xs))
        Text(
            text = "Tap a permission to open its settings page.",
            style = DaycapType.MonoCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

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
                        "Full-screen block with no emergency pass. Rule changes need your PIN."
                    } else {
                        "Set a 4–6 digit PIN, then turn on strict mode."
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
                        showEnableStrict = true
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
                        text = "Send blocked apps straight Home instead of showing the block screen.",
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
            if (protection.requiresOverlayForStrict) {
                Spacer(Modifier.height(Space.sm))
                Text(
                    text = "Display over other apps is off. Strict mode will fall back to " +
                        "the standard block screen.",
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
        if (current.hasPin) {
            Spacer(Modifier.height(Space.xs))
            Text(
                text = "Forgot PIN? Clear Daycap's app data or reinstall to reset it.",
                style = DaycapType.MonoCaption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(Space.xl))
        SectionHeader(title = "Service status")
        Spacer(Modifier.height(Space.md))
        Text(
            text = "What the blocking service is doing right now.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.md))
        DiagnosticRow(
            label = "Blocking service",
            value = if (diagnostics.serviceConnected) "Connected" else "Not connected",
            warning = !diagnostics.serviceConnected,
        )
        DiagnosticRow(
            label = "Active block",
            value = diagnostics.blockedPackage?.let { pkg ->
                val mode = diagnostics.presentation?.name?.replace('_', ' ')?.lowercase()
                if (mode != null) "$pkg · $mode" else pkg
            } ?: "None",
        )
        if (showDiagnostics) {
            DiagnosticRow(
                label = "Rules loaded",
                value = diagnostics.rulesCount.toString(),
            )
            DiagnosticRow(
                label = "Saved rules",
                value = rules.size.toString(),
            )
            DiagnosticRow(
                label = "Last app seen",
                value = diagnostics.lastForegroundPackage ?: "—",
            )
            DiagnosticRow(
                label = "Last decision",
                value = diagnostics.lastDecision ?: "—",
            )
            DiagnosticRow(
                label = "Decision time",
                value = diagnostics.lastDecisionAtMs?.let { DaycapFormat.formatClockTime(it) } ?: "—",
            )
            DiagnosticRow(
                label = "Next timer",
                value = diagnostics.nextBoundaryAtMs?.let { DaycapFormat.formatClockTime(it) } ?: "—",
            )
            DiagnosticRow(
                label = "Block overlay",
                value = diagnostics.activeOverlayPackage ?: "None",
            )
        }
        TextButton(
            onClick = { showDiagnostics = !showDiagnostics },
            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
        ) {
            Text(
                text = if (showDiagnostics) "HIDE TECHNICAL DETAILS" else "SHOW TECHNICAL DETAILS",
                style = DaycapType.MonoLabel,
            )
        }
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

        Spacer(Modifier.height(Space.md))
        DaycapOutlinedButton(
            text = "Test block screen",
            onClick = {
                val content = BlockContent(
                    packageName = context.packageName,
                    appName = "Preview",
                    label = "BLOCK PREVIEW",
                    reason = "This is how a blocked app will look.",
                    usage = "No app is blocked during this preview. Back or Go home returns to Home.",
                    showPass = false,
                )
                context.startActivity(BlockActivity.createIntent(context, content))
            },
        )
        Spacer(Modifier.height(Space.xs))
        Text(
            text = "Preview the full-screen block. Back or Go home returns to Home.",
            style = DaycapType.MonoCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(Space.xl))
        SectionHeader(title = "Data")
        Spacer(Modifier.height(Space.md))
        Text(
            text = "Export your rules and 60 days of usage as JSON.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.md))
        DaycapOutlinedButton(
            text = "Export data",
            onClick = { exportLauncher.launch("daycap-export-${LocalDate.now()}.json") },
        )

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
            text = "Daycap runs entirely on this phone. Your limits, history, and settings stay here.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.xxl))
    }

    if (showSetPin) {
        PinSetDialog(
            title = "Set strict PIN",
            message = "Choose a 4–6 digit PIN. You'll need it for strict mode and rule changes.",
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
            destructive = true,
            onDismiss = { showRemovePin = false },
            onVerified = { showRemovePin = false },
            verify = viewModel::removePin,
        )
    }
    if (showEnableStrict) {
        AlertDialog(
            onDismissRequest = { showEnableStrict = false },
            title = { Text("Turn on strict mode?", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    text = "Blocked apps get a full-screen block with no 5-minute pass, " +
                        "and rule changes will need your PIN.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEnableStrict = false
                        viewModel.setStrictMode(true)
                    },
                ) {
                    Text("Turn on")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEnableStrict = false }) { Text("Cancel") }
            },
        )
    }
    if (showDisableStrict) {
        PinVerifyDialog(
            title = "Turn off strict mode",
            message = "Enter your PIN to turn off strict mode.",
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
