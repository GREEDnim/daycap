package dev.greednim.daycap.ui.screens

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
import dev.greednim.daycap.R
import androidx.compose.ui.res.stringResource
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
        limitOutOfRange -> stringResource(R.string.max_1440_minutes_24_hours)
        showErrors && limitMissing -> stringResource(R.string.enter_minutes_or_0_for_no)
        showErrors && noEffect -> stringResource(R.string.add_quiet_hours_or_set_a)
        else -> null
    }
    val limitHint = when {
        limitValue == 0 && schedule.enabled -> stringResource(R.string.no_daily_limit_quiet_hours_only)
        else -> stringResource(R.string.s_0_means_no_daily_limit)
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
    val startSwitchLabel = if (existingFreshToday) stringResource(R.string.fresh_start_today) else stringResource(R.string.start_counting_from_now)
    val startSwitchNote = when {
        !startFromNow -> stringResource(R.string.today_s_full_usage_counts_toward)
        existingFreshToday -> "Started fresh at ${
            DaycapFormat.formatClockTime(existing?.freshStartAtEpochMs ?: existingNowMs, zoneId)
        } · ${DaycapFormat.formatDuration(existing?.freshStartUsageMs ?: 0L)} earlier usage ignored until midnight."
        usedTodayMs > 0L -> "Earlier usage today won't count (${
            DaycapFormat.formatDuration(usedTodayMs)
        } ignored). Resets at midnight."
        else -> stringResource(R.string.earlier_usage_today_won_t_count)
    }

    val ruleSavedMessage = stringResource(R.string.rule_saved)
    val ruleDeletedMessage = stringResource(R.string.rule_deleted)
    val couldNotSaveMessage = stringResource(R.string.could_not_save_this_rule_try)
    val couldNotDeleteMessage = stringResource(R.string.could_not_delete_this_rule_try)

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
                viewModel.showMessage(ruleSavedMessage)
                onDone()
            } else {
                actionError = couldNotSaveMessage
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
                viewModel.showMessage(ruleDeletedMessage)
                onDone()
            } else {
                actionError = couldNotDeleteMessage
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
            text = if (existing == null) stringResource(R.string.new_rule) else stringResource(R.string.edit_rule),
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(Space.xs))
        Text(
            text = if (existing == null) {
                stringResource(R.string.decide_when_gets_blocked, appName)
            } else {
                stringResource(R.string.changes_apply_right_away)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.lg))

        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(packageName = packageName, size = 52.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = Space.md),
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

        Spacer(Modifier.height(Space.lg))

        EditorSection {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.rule_active),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(Space.xs))
                    Text(
                        text = if (enabled) {
                            stringResource(R.string.limits_and_quiet_hours_are_enforced)
                        } else {
                            stringResource(R.string.paused_this_app_is_not_blocked)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(Space.md))
                val ruleActiveLabel = stringResource(R.string.rule_active)
                Switch(
                    checked = enabled,
                    enabled = !saving && !deleting,
                    modifier = Modifier.semantics { contentDescription = ruleActiveLabel },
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

        Spacer(Modifier.height(Space.md))

        EditorSection {
            Text(
                text = stringResource(R.string.daily_limit_2),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(Space.xs))
            Text(
                text = stringResource(R.string.minutes_this_app_can_be_used),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Space.md))
            OutlinedTextField(
                value = limitText,
                onValueChange = { input ->
                    if (input.length <= 4 && input.all(Char::isDigit)) {
                        limitText = input
                        actionError = null
                    }
                },
                label = { Text(stringResource(R.string.daily_limit_minutes)) },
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
            Spacer(Modifier.height(Space.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                LIMIT_PRESETS.forEach { preset ->
                    PresetChip(
                        label = stringResource(R.string.preset_minutes, preset),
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
                    stringResource(R.string.used_x_today_uppercase, DaycapFormat.formatDuration(usedTodayMs))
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
                        Spacer(Modifier.height(Space.xs))
                        Text(
                            text = startSwitchNote,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(Space.md))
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

        Spacer(Modifier.height(Space.md))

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
            Spacer(Modifier.height(Space.md))
            val passToday = passesToday.firstOrNull { it.packageName == packageName }
            val passElsewhere = passesToday.firstOrNull { it.packageName != packageName }
            val anyPass = passToday ?: passElsewhere
            val now = System.currentTimeMillis()
            EditorSection {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.emergency_pass),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    when {
                        strictArmed -> StatusPill(stringResource(R.string.off), StatusTone.NEUTRAL)
                        anyPass == null -> StatusPill(stringResource(R.string.available), StatusTone.POSITIVE)
                        passToday?.isActiveAt(now) == true -> StatusPill(stringResource(R.string.active), StatusTone.POSITIVE)
                        else -> StatusPill(stringResource(R.string.used), StatusTone.NEUTRAL)
                    }
                }
                Spacer(Modifier.height(Space.sm))
                val passTime = anyPass?.let {
                    "${DaycapFormat.formatClockTime(it.grantedAtEpochMs)}–" +
                        DaycapFormat.formatClockTime(it.expiresAtEpochMs)
                }
                Text(
                    text = when {
                        strictArmed ->
                            stringResource(R.string.strict_mode_disables_emergency_passes_a)
                        passToday == null && passElsewhere == null ->
                            stringResource(R.string.one_5_minute_pass_per_day) +
                                stringResource(R.string.quiet_hours_are_never_bypassed)
                        passToday != null && passToday.isActiveAt(now) ->
                            stringResource(
                                R.string.active_now_until,
                                DaycapFormat.formatClockTime(passToday.expiresAtEpochMs),
                            ) + stringResource(R.string.quiet_hours_still_apply)
                        passToday != null ->
                            stringResource(R.string.used_today_for_your_next_pass, passTime.orEmpty(), appName)
                        else ->
                            stringResource(R.string.today_s_pass_was_used_on, passTime.orEmpty()) +
                                "${viewModel.appLabel(passElsewhere?.packageName.orEmpty())}. " +
                                stringResource(R.string.only_one_pass_is_available_per)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(Space.lg))

        if (strictArmed) {
            Text(
                text = stringResource(R.string.strict_mode_is_on_saving_or),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Space.md))
        }

        AnimatedVisibility(
            visible = actionError != null,
            enter = fadeIn(tween(160)) + expandVertically(tween(200)),
            exit = fadeOut(tween(110)) + shrinkVertically(tween(160)),
        ) {
            Column {
                actionError?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = DaycapTheme.extended.signal,
                    )
                    Spacer(Modifier.height(Space.md))
                }
            }
        }

        DaycapPrimaryButton(
            text = when {
                saving -> stringResource(R.string.saving)
                else -> stringResource(R.string.save_rule)
            },
            onClick = ::requestSave,
            enabled = !saving && !deleting,
        )

        if (existing != null) {
            Spacer(Modifier.height(Space.md))
            DaycapOutlinedButton(
                text = if (deleting) stringResource(R.string.removing) else stringResource(R.string.delete_rule),
                onClick = { showDeleteConfirm = true },
                enabled = !saving && !deleting,
                destructive = true,
            )
        }

        Spacer(Modifier.height(Space.xl))
    }

    if (showSavePin) {
        PinVerifyDialog(
            title = stringResource(R.string.confirm_change),
            message = stringResource(R.string.enter_your_pin_to_save_this, appName),
            confirmLabel = stringResource(R.string.save),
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
            title = { Text(stringResource(R.string.delete_rule_2), style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    text = stringResource(R.string.daycap_will_stop_blocking_and_remove, appName),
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
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    if (showDeletePin) {
        PinVerifyDialog(
            title = stringResource(R.string.confirm_delete),
            message = stringResource(R.string.enter_your_pin_to_remove_this, appName),
            confirmLabel = stringResource(R.string.delete),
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
            title = { Text(stringResource(R.string.discard_changes), style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    text = stringResource(R.string.your_changes_to_this_rule_won),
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
                    Text(stringResource(R.string.discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirm = false }) { Text(stringResource(R.string.keep_editing)) }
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
