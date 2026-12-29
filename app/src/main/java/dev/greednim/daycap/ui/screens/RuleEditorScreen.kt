package dev.greednim.daycap.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.greednim.daycap.domain.UsageBaseline
import dev.greednim.daycap.domain.model.Rule
import dev.greednim.daycap.domain.model.ScheduleDraft
import java.time.ZoneId
import dev.greednim.daycap.ui.AppViewModel
import dev.greednim.daycap.ui.DaycapFormat
import dev.greednim.daycap.ui.components.AppIcon
import dev.greednim.daycap.ui.components.DaycapOutlinedButton
import dev.greednim.daycap.ui.components.DaycapPrimaryButton
import dev.greednim.daycap.ui.components.DaycapTopBar
import dev.greednim.daycap.ui.components.PinVerifyDialog
import dev.greednim.daycap.ui.components.ScheduleEditor
import dev.greednim.daycap.ui.components.ScheduleUiState
import dev.greednim.daycap.ui.components.StatusPill
import dev.greednim.daycap.ui.components.StatusTone
import dev.greednim.daycap.ui.theme.DaycapTheme
import dev.greednim.daycap.ui.theme.DaycapType
import dev.greednim.daycap.ui.theme.Space

private val LIMIT_PRESETS = listOf(15, 30, 45, 60, 90, 120)
private const val MAX_DAILY_LIMIT_MINUTES = 1440

private val ScheduleUiStateSaver: Saver<ScheduleUiState, Any> = listSaver(
    save = { state ->
        listOf(state.exists, state.enabled, state.startMinute, state.endMinute, state.daysMask)
    },
    restore = { values ->
        ScheduleUiState(
            exists = values[0] as Boolean,
            enabled = values[1] as Boolean,
            startMinute = values[2] as Int,
            endMinute = values[3] as Int,
            daysMask = values[4] as Int,
        )
    },
)

@Composable
fun RuleEditorScreen(
    viewModel: AppViewModel,
    packageName: String,
    onBack: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val rulesLoaded by viewModel.rulesLoaded.collectAsStateWithLifecycle()

    LaunchedEffect(packageName) { viewModel.refreshToday() }

    if (!rulesLoaded) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }

    val existing = rules.firstOrNull { it.packageName == packageName }
    val appName = existing?.appName ?: viewModel.appLabel(packageName)
    key(packageName, existing?.id) {
        RuleEditorContent(
            viewModel = viewModel,
            packageName = packageName,
            appName = appName,
            existing = existing,
            onBack = onBack,
            onDone = onDone,
            modifier = modifier,
        )
    }
}

@Composable
private fun RuleEditorContent(
    viewModel: AppViewModel,
    packageName: String,
    appName: String,
    existing: Rule?,
    onBack: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val passesToday by viewModel.todayPasses.collectAsStateWithLifecycle()
    val usage by viewModel.todayUsage.collectAsStateWithLifecycle()
    val usedTodayMs = usage?.usageByPackage?.get(packageName) ?: 0L
    val strictArmed = settings?.isStrictArmed == true
    val zoneId = remember { ZoneId.systemDefault() }
    val existingNowMs = System.currentTimeMillis()
    val existingFreshToday = existing != null &&
        UsageBaseline.isActive(existing, existingNowMs, zoneId)

    val initialSchedule = remember(existing?.id) {
        existing?.schedules?.firstOrNull()?.let { schedule ->
            ScheduleUiState(
                exists = true,
                enabled = schedule.enabled,
                startMinute = schedule.startMinute,
                endMinute = schedule.endMinute,
                daysMask = schedule.daysMask,
            )
        } ?: ScheduleUiState()
    }
    var enabled by rememberSaveable { mutableStateOf(existing?.enabled ?: true) }
    var limitText by rememberSaveable {
        mutableStateOf(existing?.dailyLimitMinutes?.toString() ?: "30")
    }
    var schedule by rememberSaveable(stateSaver = ScheduleUiStateSaver) {
        mutableStateOf(initialSchedule)
    }
    var startFromNow by rememberSaveable(existing?.id) {
        mutableStateOf(existing == null || existingFreshToday)
    }
    var showErrors by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var showSavePin by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showDeletePin by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }

    val initialEnabled = existing?.enabled ?: true
    val initialLimitText = existing?.dailyLimitMinutes?.toString() ?: "30"
    val initialStartFromNow = existing == null || existingFreshToday
    val dirty = enabled != initialEnabled ||
        limitText != initialLimitText ||
        schedule != initialSchedule ||
        startFromNow != initialStartFromNow

    fun requestBack() {
        if (saving || deleting) return
        if (dirty) {
            showDiscardConfirm = true
        } else {
            onBack()
        }
    }

    BackHandler(
        enabled = !showSavePin && !showDeleteConfirm && !showDeletePin && !showDiscardConfirm,
    ) {
        requestBack()
    }

    val limitValue = limitText.toIntOrNull()
    val limitOutOfRange = limitValue != null && limitValue > MAX_DAILY_LIMIT_MINUTES
    val limitMissing = limitValue == null
    val scheduleInvalid = schedule.enabled && !schedule.isValid
    val noEffect = limitValue == 0 && !schedule.enabled
    val canSave = !saving && !deleting &&
        limitValue != null &&
        limitValue in 0..MAX_DAILY_LIMIT_MINUTES &&
        !scheduleInvalid &&
        !noEffect

    val limitErrorText = when {
        limitOutOfRange -> "Max 1440 minutes (24 hours)."
        showErrors && limitMissing -> "Enter minutes, or 0 for no daily limit."
        showErrors && noEffect -> "Add quiet hours or set a daily limit."
        else -> null
    }
    val limitHint = when {
        limitValue == 0 && schedule.enabled -> "No daily limit — quiet hours only."
        else -> "0 means no daily limit."
    }
    val hasDailyCap = limitValue != null && limitValue > 0
    val previewUsedTodayMs = when {
        !hasDailyCap || !startFromNow -> usedTodayMs
        existingFreshToday -> UsageBaseline.countedUsageMs(
            rawUsageMs = usedTodayMs,
            baselineUsageMs = existing?.freshStartUsageMs ?: 0L,
        )
        else -> 0L
    }
    val startSwitchLabel = if (existingFreshToday) "Fresh start today" else "Start counting from now"
    val startSwitchNote = when {
        !startFromNow -> "Today's full usage counts toward this limit."
        existingFreshToday -> "Started fresh at ${
            DaycapFormat.formatClockTime(existing?.freshStartAtEpochMs ?: existingNowMs, zoneId)
        } · ${DaycapFormat.formatDuration(existing?.freshStartUsageMs ?: 0L)} earlier usage ignored until midnight."
        usedTodayMs > 0L -> "Earlier usage today won't count (${
            DaycapFormat.formatDuration(usedTodayMs)
        } ignored). Resets at midnight."
        else -> "Earlier usage today won't count. Resets at midnight."
    }

    fun performSave(minutes: Int, draft: ScheduleDraft?) {
        saving = true
        actionError = null
        viewModel.saveRule(
            packageName = packageName,
            appName = appName,
            enabled = enabled,
            dailyLimitMinutes = minutes,
            schedule = draft,
            startFromNow = startFromNow && minutes > 0,
        ) { ok ->
            saving = false
            if (ok) {
                viewModel.showMessage("Rule saved")
                onDone()
            } else {
                actionError = "Could not save this rule. Try again."
            }
        }
    }

    fun performDelete() {
        val ruleId = existing?.id ?: return
        deleting = true
        actionError = null
        viewModel.deleteRule(ruleId) { ok ->
            deleting = false
            if (ok) {
                viewModel.showMessage("Rule deleted")
                onDone()
            } else {
                actionError = "Could not delete this rule. Try again."
            }
        }
    }

    fun requestSave() {
        if (saving || deleting) return
        actionError = null
        if (!canSave) {
            showErrors = true
            return
        }
        val minutes = limitValue ?: return
        val draft = schedule.toDraftOrNull()
        if (schedule.enabled && draft == null) {
            showErrors = true
            return
        }
        if (strictArmed) {
            showSavePin = true
        } else {
            performSave(minutes, draft)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        DaycapTopBar(
            onBack = ::requestBack,
        )
        Text(
            text = if (existing == null) "New rule" else "Edit rule",
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (existing == null) {
                "Decide when $appName gets blocked."
            } else {
                "Changes apply right away."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(packageName = packageName, size = 52.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp),
            ) {
                Text(
                    text = appName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = packageName,
                    style = DaycapType.MonoCaption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        EditorSection {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Rule active",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (enabled) {
                            "Limits and quiet hours are enforced."
                        } else {
                            "Paused: this app is not blocked by this rule."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = enabled,
                    enabled = !saving && !deleting,
                    modifier = Modifier.semantics { contentDescription = "Rule active" },
                    onCheckedChange = {
                        enabled = it
                        actionError = null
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
        }

        Spacer(Modifier.height(12.dp))

        EditorSection {
            Text(
                text = "Daily limit",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Minutes this app can be used each day before Daycap blocks it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = limitText,
                onValueChange = { input ->
                    if (input.length <= 4 && input.all(Char::isDigit)) {
                        limitText = input
                        actionError = null
                    }
                },
                label = { Text("Daily limit (minutes)") },
                singleLine = true,
                enabled = !saving && !deleting,
                isError = limitErrorText != null,
                supportingText = { Text(limitErrorText ?: limitHint) },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LIMIT_PRESETS.forEach { preset ->
                    PresetChip(
                        label = "${preset}m",
                        selected = limitValue == preset,
                        enabled = !saving && !deleting,
                        onClick = {
                            limitText = preset.toString()
                            actionError = null
                        },
                    )
                }
            }
            Spacer(Modifier.height(Space.sm))
            val quietOnly = limitValue == null || limitValue <= 0
            Text(
                text = if (quietOnly) {
                    "USED ${DaycapFormat.formatDuration(usedTodayMs)} TODAY"
                } else {
                    DaycapFormat.formatRemaining(limitValue ?: 0, previewUsedTodayMs).uppercase()
                },
                style = DaycapType.MonoCaption,
                color = if (!quietOnly && DaycapFormat.minutesLeft(limitValue ?: 0, previewUsedTodayMs) == 0L) {
                    DaycapTheme.extended.signal
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            if (hasDailyCap) {
                Spacer(Modifier.height(Space.sm))
                HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
                Spacer(Modifier.height(Space.sm))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = startSwitchLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = startSwitchNote,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = startFromNow,
                        enabled = !saving && !deleting,
                        onCheckedChange = {
                            startFromNow = it
                            actionError = null
                        },
                        modifier = Modifier.semantics { contentDescription = startSwitchLabel },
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
        }

        Spacer(Modifier.height(12.dp))

        EditorSection {
            ScheduleEditor(
                state = schedule,
                enabled = !saving && !deleting,
                onStateChange = {
                    schedule = it
                    actionError = null
                },
            )
        }

        if (existing != null) {
            Spacer(Modifier.height(12.dp))
            val passToday = passesToday.firstOrNull { it.packageName == packageName }
            val passElsewhere = passesToday.firstOrNull { it.packageName != packageName }
            val anyPass = passToday ?: passElsewhere
            val now = System.currentTimeMillis()
            EditorSection {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Emergency pass",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    when {
                        strictArmed -> StatusPill("Off", StatusTone.NEUTRAL)
                        anyPass == null -> StatusPill("Available", StatusTone.POSITIVE)
                        passToday?.isActiveAt(now) == true -> StatusPill("Active", StatusTone.POSITIVE)
                        else -> StatusPill("Used", StatusTone.NEUTRAL)
                    }
                }
                Spacer(Modifier.height(6.dp))
                val passTime = anyPass?.let {
                    "${DaycapFormat.formatClockTime(it.grantedAtEpochMs)}–" +
                        DaycapFormat.formatClockTime(it.expiresAtEpochMs)
                }
                Text(
                    text = when {
                        strictArmed ->
                            "Strict mode disables emergency passes. A block cannot be bypassed."
                        passToday == null && passElsewhere == null ->
                            "One 5-minute pass per day can bypass a daily limit on one app. " +
                                "Quiet hours are never bypassed."
                        passToday != null && passToday.isActiveAt(now) ->
                            "Active now until ${DaycapFormat.formatClockTime(passToday.expiresAtEpochMs)}. " +
                                "Quiet hours still apply."
                        passToday != null ->
                            "Used today $passTime for $appName. Your next pass is available tomorrow."
                        else ->
                            "Today's pass was used $passTime on " +
                                "${viewModel.appLabel(passElsewhere?.packageName.orEmpty())}. " +
                                "Only one pass is available per day."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        if (strictArmed) {
            Text(
                text = "Strict mode is on — saving or deleting requires your PIN.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
        }

        actionError?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = DaycapTheme.extended.signal,
            )
            Spacer(Modifier.height(10.dp))
        }

        DaycapPrimaryButton(
            text = when {
                saving -> "Saving…"
                else -> "Save rule"
            },
            onClick = ::requestSave,
            enabled = !saving && !deleting,
        )

        if (existing != null) {
            Spacer(Modifier.height(12.dp))
            DaycapOutlinedButton(
                text = if (deleting) "Removing…" else "Delete rule",
                onClick = { showDeleteConfirm = true },
                enabled = !saving && !deleting,
                destructive = true,
            )
        }

        Spacer(Modifier.height(28.dp))
    }

    if (showSavePin) {
        PinVerifyDialog(
            title = "Confirm change",
            message = "Enter your PIN to save this rule for $appName.",
            confirmLabel = "Save",
            onDismiss = { showSavePin = false },
            onVerified = {
                showSavePin = false
                val minutes = limitValue ?: return@PinVerifyDialog
                performSave(minutes, schedule.toDraftOrNull())
            },
            verify = viewModel::verifyPin,
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete rule?", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    text = "Daycap will stop blocking $appName and remove its rule, including any daily limit and quiet hours.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        if (strictArmed) {
                            showDeletePin = true
                        } else {
                            performDelete()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showDeletePin) {
        PinVerifyDialog(
            title = "Confirm delete",
            message = "Enter your PIN to remove this rule for $appName.",
            confirmLabel = "Delete",
            destructive = true,
            onDismiss = { showDeletePin = false },
            onVerified = {
                showDeletePin = false
                performDelete()
            },
            verify = viewModel::verifyPin,
        )
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            title = { Text("Discard changes?", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    text = "Your changes to this rule won't be saved.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardConfirm = false
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("Discard")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirm = false }) { Text("Keep editing") }
            },
        )
    }
}

@Composable
private fun EditorSection(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
        Spacer(Modifier.height(Space.lg))
        content()
        Spacer(Modifier.height(Space.lg))
    }
}

@Composable
private fun PresetChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(48.dp)
            .background(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                MaterialTheme.shapes.extraSmall,
            )
            .border(
                1.dp,
                if (selected) MaterialTheme.colorScheme.primary else DaycapTheme.extended.hairline,
                MaterialTheme.shapes.extraSmall,
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = Space.md),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = DaycapType.MonoLabel,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}
