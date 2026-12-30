package dev.greednim.daycap.ui.screens

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
import dev.greednim.daycap.R
import androidx.compose.ui.res.stringResource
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.greednim.daycap.BuildConfig
import dev.greednim.daycap.ui.AppViewModel
import dev.greednim.daycap.ui.DaycapFormat
import dev.greednim.daycap.ui.PermissionTarget
import dev.greednim.daycap.ui.components.DaycapCard
import dev.greednim.daycap.ui.components.DaycapHeader
import dev.greednim.daycap.ui.components.DaycapIcons
import dev.greednim.daycap.ui.components.IconTile
import dev.greednim.daycap.ui.components.SegmentedControl
import dev.greednim.daycap.ui.components.DaycapOutlinedButton
import dev.greednim.daycap.ui.components.DaycapPrimaryButton
import dev.greednim.daycap.ui.components.PermissionChecklist
import dev.greednim.daycap.ui.components.PinSetDialog
import dev.greednim.daycap.ui.components.PinVerifyDialog
import dev.greednim.daycap.ui.components.SectionHeader
import dev.greednim.daycap.ui.components.StatusPill
import dev.greednim.daycap.ui.components.StatusTone
import dev.greednim.daycap.ui.theme.DaycapTheme
import dev.greednim.daycap.ui.theme.DaycapType
import dev.greednim.daycap.ui.theme.ThemeMode
import dev.greednim.daycap.ui.theme.Space
import dev.greednim.daycap.update.UpdateState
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
    val exportedMessage = stringResource(R.string.data_exported)
    val exportFailedMessage = stringResource(R.string.couldn_t_export_data)
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            viewModel.exportData(uri) { ok ->
                viewModel.showMessage(if (ok) exportedMessage else exportFailedMessage)
            }
        }
    }
    val strictModeLabel = stringResource(R.string.strict_mode)

    LazyColumn(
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
            ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    ) {
        item(key = "header") {
            DaycapHeader(status = protection)
            Spacer(Modifier.height(Space.md))
            Text(
                text = stringResource(R.string.settings),
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(Space.xs))
            Text(
                text = stringResource(R.string.settings_subtitle_v2),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        item(key = "appearance") {
            // Appearance: System / Light / Dark
            Spacer(Modifier.height(Space.lg))
            DaycapCard {
                Text(
                    text = stringResource(R.string.appearance_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(Space.sm))
                val themeOptions = listOf(
                    stringResource(R.string.theme_system),
                    stringResource(R.string.theme_light),
                    stringResource(R.string.theme_dark),
                )
                val selectedThemeIndex = when (current.themeMode) {
                    ThemeMode.LIGHT -> 1
                    ThemeMode.DARK -> 2
                    else -> 0
                }
                SegmentedControl(
                    options = themeOptions,
                    selectedIndex = selectedThemeIndex,
                    icons = listOf(DaycapIcons.Auto, DaycapIcons.Sun, DaycapIcons.Moon),
                    onSelect = { index ->
                        viewModel.setThemeMode(
                            when (index) {
                                1 -> ThemeMode.LIGHT
                                2 -> ThemeMode.DARK
                                else -> ThemeMode.SYSTEM
                            },
                        )
                    },
                )
            }
        }

        item(key = "permissions") {
            Spacer(Modifier.height(Space.lg))
            SectionHeader(title = stringResource(R.string.permissions_title))
            Spacer(Modifier.height(Space.xs))
            DaycapCard {
                PermissionChecklist(
                    permissions = permissions,
                    onPermissionClick = { target: PermissionTarget ->
                        context.startActivity(viewModel.settingsIntent(target))
                    },
                )
            }
            Spacer(Modifier.height(Space.xs))
            Text(
                text = stringResource(R.string.tap_a_permission_to_open_its),
                style = DaycapType.MonoCaption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        item(key = "strict") {
            Spacer(Modifier.height(Space.lg))
            SectionHeader(title = stringResource(R.string.strict_mode))
            Spacer(Modifier.height(Space.xs))
            DaycapCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(icon = DaycapIcons.Lock)
                    Spacer(Modifier.width(Space.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.strict_mode),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(Space.xs))
                        Text(
                            text = if (current.hasPin) {
                                stringResource(R.string.full_screen_block_with_no_emergency)
                            } else {
                                stringResource(R.string.set_a_4_6_digit_pin)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(Space.md))
                    Switch(
                        checked = current.isStrictArmed,
                        enabled = current.hasPin,
                        modifier = Modifier.semantics { contentDescription = strictModeLabel },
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
                        text = stringResource(R.string.set_pin),
                        onClick = { showSetPin = true },
                    )
                }

                if (current.isStrictArmed) {
                    Spacer(Modifier.height(Space.md))
                    HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
                    Spacer(Modifier.height(Space.md))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.auto_return_home),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(Space.xs))
                            Text(
                                text = stringResource(R.string.send_blocked_apps_straight_home_instead),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(Space.md))
                        val autoHomeLabel = stringResource(R.string.auto_return_home)
                        Switch(
                            checked = current.strictAutoHome,
                            onCheckedChange = { viewModel.setStrictAutoHome(it) },
                            modifier = Modifier.semantics { contentDescription = autoHomeLabel },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                uncheckedBorderColor = DaycapTheme.extended.hairline,
                            ),
                        )
                    }
                }

                if (current.hasPin) {
                    Spacer(Modifier.height(Space.sm))
                    HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Space.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { showChangePin = true }) {
                            Text(stringResource(R.string.change_pin), style = DaycapType.MonoLabel)
                        }
                        if (!current.isStrictArmed) {
                            TextButton(onClick = { showRemovePin = true }) {
                                Text(
                                    text = stringResource(R.string.remove_pin),
                                    style = DaycapType.MonoLabel,
                                    color = DaycapTheme.extended.signal,
                                )
                            }
                        }
                    }
                    if (current.isStrictArmed) {
                        Text(
                            text = stringResource(R.string.turn_off_strict_mode_to_remove),
                            style = DaycapType.MonoCaption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(Space.xs))
                    Text(
                        text = stringResource(R.string.forgot_pin_clear_daycap_s_app),
                        style = DaycapType.MonoCaption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item(key = "service") {
            Spacer(Modifier.height(Space.lg))
            SectionHeader(title = stringResource(R.string.service_status))
            Spacer(Modifier.height(Space.xs))
            DaycapCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(icon = DaycapIcons.Pulse)
                    Spacer(Modifier.width(Space.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.blocking_service),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(Space.xs))
                        Text(
                            text = if (diagnostics.serviceConnected) {
                                stringResource(R.string.service_connected_sub)
                            } else {
                                stringResource(R.string.service_disconnected_sub)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StatusPill(
                        text = if (diagnostics.serviceConnected) {
                            stringResource(R.string.connected)
                        } else {
                            stringResource(R.string.not_connected)
                        },
                        tone = if (diagnostics.serviceConnected) StatusTone.POSITIVE else StatusTone.WARNING,
                    )
                }
                if (diagnostics.blockedPackage != null) {
                    Spacer(Modifier.height(Space.sm))
                    HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
                    Spacer(Modifier.height(Space.xs))
                    DiagnosticRow(
                        label = stringResource(R.string.active_block),
                        value = diagnostics.blockedPackage?.let { pkg ->
                            val mode = diagnostics.presentation?.name?.replace('_', ' ')?.lowercase()
                            if (mode != null) stringResource(R.string.text, pkg, mode) else pkg
                        } ?: stringResource(R.string.none),
                    )
                }
                AnimatedVisibility(
                    visible = showDiagnostics,
                    enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(180)),
                ) {
                    Column {
                    Spacer(Modifier.height(Space.sm))
                    HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
                    DiagnosticRow(
                        label = stringResource(R.string.rules_loaded),
                        value = diagnostics.rulesCount.toString(),
                    )
                    DiagnosticRow(
                        label = stringResource(R.string.saved_rules),
                        value = rules.size.toString(),
                    )
                    DiagnosticRow(
                        label = stringResource(R.string.last_app_seen),
                        value = diagnostics.lastForegroundPackage ?: "—",
                    )
                    DiagnosticRow(
                        label = stringResource(R.string.last_decision),
                        value = diagnostics.lastDecision ?: "—",
                    )
                    DiagnosticRow(
                        label = stringResource(R.string.decision_time),
                        value = diagnostics.lastDecisionAtMs?.let { DaycapFormat.formatClockTime(it) } ?: "—",
                    )
                    DiagnosticRow(
                        label = stringResource(R.string.next_timer),
                        value = diagnostics.nextBoundaryAtMs?.let { DaycapFormat.formatClockTime(it) } ?: "—",
                    )
                    DiagnosticRow(
                        label = stringResource(R.string.block_overlay),
                        value = diagnostics.activeOverlayPackage ?: stringResource(R.string.none),
                    )
                    }
                }
                Spacer(Modifier.height(Space.xs))
                TextButton(
                    onClick = { showDiagnostics = !showDiagnostics },
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = if (showDiagnostics) {
                            stringResource(R.string.hide_technical_details)
                        } else {
                            stringResource(R.string.show_technical_details)
                        },
                        style = DaycapType.MonoLabel,
                    )
                }
                if (diagnostics.degradedReasons.isNotEmpty()) {
                    diagnostics.degradedReasons.forEach { reason ->
                        Text(
                            text = reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = DaycapTheme.extended.signal,
                        )
                        Spacer(Modifier.height(Space.xs))
                    }
                }
            }
        }

        item(key = "data") {
            Spacer(Modifier.height(Space.lg))
            SectionHeader(title = stringResource(R.string.data_title))
            Spacer(Modifier.height(Space.xs))
            DaycapCard {
                Text(
                    text = stringResource(R.string.export_your_rules_and_60_days),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Space.md))
                DaycapOutlinedButton(
                    text = stringResource(R.string.export_data),
                    onClick = { exportLauncher.launch("daycap-export-${LocalDate.now()}.json") },
                )
            }
        }

        item(key = "updates") {
            Spacer(Modifier.height(Space.lg))
            SectionHeader(title = stringResource(R.string.updates_title))
            Spacer(Modifier.height(Space.xs))
            DaycapCard {
                UpdateSection(viewModel)
            }
        }

        item(key = "about") {
            Spacer(Modifier.height(Space.lg))
            SectionHeader(title = stringResource(R.string.about_title))
            Spacer(Modifier.height(Space.xs))
            DaycapCard {
                Text(
                    text = stringResource(R.string.daycap_version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(Space.xs))
                Text(
                    text = stringResource(R.string.daycap_runs_entirely_on_this_phone),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item(key = "footer") {
            Spacer(Modifier.height(Space.xxl))
        }
    }

    if (showSetPin) {
        PinSetDialog(
            title = stringResource(R.string.set_strict_pin),
            message = stringResource(R.string.choose_a_4_6_digit_pin),
            requireCurrent = false,
            confirmLabel = stringResource(R.string.set_pin),
            onDismiss = { showSetPin = false },
            onSubmit = { _, newPin, done -> viewModel.setPin(newPin, done) },
        )
    }
    if (showChangePin) {
        PinSetDialog(
            title = stringResource(R.string.change_pin_2),
            message = stringResource(R.string.enter_your_current_pin_then_choose),
            requireCurrent = true,
            confirmLabel = stringResource(R.string.change_pin_2),
            onDismiss = { showChangePin = false },
            onSubmit = { currentPin, newPin, done -> viewModel.changePin(currentPin, newPin, done) },
        )
    }
    if (showRemovePin) {
        PinVerifyDialog(
            title = stringResource(R.string.remove_pin_2),
            message = stringResource(R.string.enter_your_current_pin_to_remove),
            confirmLabel = stringResource(R.string.remove_pin_2),
            destructive = true,
            onDismiss = { showRemovePin = false },
            onVerified = { showRemovePin = false },
            verify = viewModel::removePin,
        )
    }
    if (showEnableStrict) {
        AlertDialog(
            onDismissRequest = { showEnableStrict = false },
            title = { Text(stringResource(R.string.turn_on_strict_mode), style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    text = stringResource(R.string.blocked_apps_get_a_full_screen) +
                        stringResource(R.string.and_rule_changes_will_need_your),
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
                    Text(stringResource(R.string.turn_on))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEnableStrict = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
    if (showDisableStrict) {
        PinVerifyDialog(
            title = stringResource(R.string.turn_off_strict_mode),
            message = stringResource(R.string.enter_your_pin_to_turn_off),
            confirmLabel = stringResource(R.string.turn_off),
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
private fun UpdateSection(viewModel: AppViewModel) {
    val context = LocalContext.current
    val state by viewModel.updateState.collectAsStateWithLifecycle()

    when (val current = state) {
        UpdateState.Checking -> LabelText(stringResource(R.string.checking_for_updates))
        UpdateState.UpToDate -> LabelText(stringResource(R.string.you_re_on_the_latest_version))
        UpdateState.Idle -> Unit
        is UpdateState.Available -> {
            Text(
                text = stringResource(R.string.update_available_version, current.release.versionName),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            current.release.changelog?.trim()?.takeIf { it.isNotEmpty() }?.let { body ->
                Spacer(Modifier.height(Space.xs))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(Space.md))
            DaycapPrimaryButton(text = stringResource(R.string.download_update), onClick = { viewModel.downloadUpdate() })
        }
        is UpdateState.Downloading -> {
            LabelText(stringResource(R.string.downloading_version, current.release.versionName, (current.progress * 100).toInt()))
            Spacer(Modifier.height(Space.sm))
            LinearProgressIndicator(
                progress = { current.progress },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        is UpdateState.ReadyToInstall -> {
            LabelText(stringResource(R.string.downloaded_ready, current.release.versionName))
            Spacer(Modifier.height(Space.md))
            DaycapPrimaryButton(text = stringResource(R.string.install_update), onClick = {
                if (viewModel.canRequestInstall()) {
                    viewModel.updateInstallIntent()?.let { context.startActivity(it) }
                } else {
                    context.startActivity(viewModel.unknownSourcesIntent())
                }
            })
            if (!viewModel.canRequestInstall()) {
                Spacer(Modifier.height(Space.xs))
                Text(
                    text = stringResource(R.string.allow_install_unknown_apps_for_daycap),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        is UpdateState.Failed -> {
            Text(
                text = current.message,
                style = MaterialTheme.typography.bodyMedium,
                color = DaycapTheme.extended.signal,
            )
            Spacer(Modifier.height(Space.md))
            if (current.release != null) {
                DaycapPrimaryButton(text = stringResource(R.string.download_update), onClick = { viewModel.downloadUpdate() })
            } else {
                DaycapOutlinedButton(text = stringResource(R.string.try_again), onClick = { viewModel.checkForUpdates() })
            }
        }
    }

    if (state !is UpdateState.Checking &&
        state !is UpdateState.Available &&
        state !is UpdateState.Downloading &&
        state !is UpdateState.ReadyToInstall
    ) {
        Spacer(Modifier.height(Space.md))
        DaycapOutlinedButton(text = stringResource(R.string.check_for_updates), onClick = { viewModel.checkForUpdates() })
    }
}

@Composable
private fun LabelText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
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
        Spacer(Modifier.height(Space.xs))
        Text(
            text = value,
            style = DaycapType.MonoLabel,
            color = if (warning) DaycapTheme.extended.signal else MaterialTheme.colorScheme.onSurface,
        )
    }
}
