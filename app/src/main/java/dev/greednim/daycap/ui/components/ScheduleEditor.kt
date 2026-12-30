package dev.greednim.daycap.ui.components

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
import dev.greednim.daycap.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.greednim.daycap.domain.model.ScheduleDraft
import dev.greednim.daycap.ui.DaycapFormat
import dev.greednim.daycap.ui.theme.DaycapTheme
import dev.greednim.daycap.ui.theme.DaycapType
import dev.greednim.daycap.ui.theme.Space

data class ScheduleUiState(
    val exists: Boolean = false,
    val enabled: Boolean = false,
    val startMinute: Int = 22 * 60,
    val endMinute: Int = 7 * 60,
    val daysMask: Int = DaycapFormat.ALL_DAYS_MASK,
) {
    val isOvernight: Boolean get() = startMinute > endMinute
    val timesValid: Boolean get() = startMinute != endMinute
    val daysValid: Boolean get() = daysMask != 0
    val isValid: Boolean get() = timesValid && daysValid

    /** Null when the user has never configured a schedule for this rule. */
    fun toDraftOrNull(): ScheduleDraft? {
        if (!exists && !enabled) return null
        if (!isValid) return null
        return ScheduleDraft(
            enabled = enabled,
            startMinute = startMinute,
            endMinute = endMinute,
            daysMask = daysMask,
        )
    }

    companion object {
        fun from(draft: ScheduleDraft): ScheduleUiState = ScheduleUiState(
            exists = true,
            enabled = draft.enabled,
            startMinute = draft.startMinute,
            endMinute = draft.endMinute,
            daysMask = draft.daysMask,
        )
    }
}

@Composable
fun ScheduleEditor(
    state: ScheduleUiState,
    onStateChange: (ScheduleUiState) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }
    val quietHoursLabel = stringResource(R.string.quiet_hours_2)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.quiet_hours_2),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(Space.xs))
                Text(
                    text = stringResource(R.string.block_during_a_window_even_when),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = state.enabled,
                enabled = enabled,
                modifier = Modifier.semantics { contentDescription = quietHoursLabel },
                onCheckedChange = { checked ->
                    onStateChange(state.copy(enabled = checked, exists = state.exists || checked))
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

        AnimatedVisibility(
            visible = state.enabled,
            enter = fadeIn(tween(170)) + expandVertically(tween(240)),
            exit = fadeOut(tween(110)) + shrinkVertically(tween(200)),
        ) {
            Column {
            Spacer(Modifier.height(Space.lg))
            DayPresets(
                daysMask = state.daysMask,
                enabled = enabled,
                onSelect = { onStateChange(state.copy(daysMask = it)) },
            )
            Spacer(Modifier.height(Space.md))
            DaySelector(
                daysMask = state.daysMask,
                enabled = enabled,
                onDaysMaskChange = { onStateChange(state.copy(daysMask = it)) },
            )
            if (!state.daysValid) {
                Spacer(Modifier.height(Space.xs))
                Text(
                    text = stringResource(R.string.pick_at_least_one_day),
                    style = MaterialTheme.typography.bodyMedium,
                    color = DaycapTheme.extended.signal,
                )
            }
            Spacer(Modifier.height(Space.md))
            TimeRow(
                label = stringResource(R.string.starts),
                minute = state.startMinute,
                enabled = enabled,
            ) { pickingStart = true }
            TimeRow(
                label = stringResource(R.string.ends),
                minute = state.endMinute,
                enabled = enabled,
            ) { pickingEnd = true }
            Spacer(Modifier.height(Space.md))
            if (!state.timesValid) {
                Text(
                    text = stringResource(R.string.start_and_end_must_differ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = DaycapTheme.extended.signal,
                )
            } else if (state.daysValid) {
                Text(
                    text = DaycapFormat.formatSchedule(
                        startMinute = state.startMinute,
                        endMinute = state.endMinute,
                        daysMask = state.daysMask,
                    ),
                    style = DaycapType.MonoLabel,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (state.isOvernight) {
                    Text(
                        text = stringResource(R.string.overnight_window_ends_the_next_morning),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            }
        }
    }

    if (pickingStart) {
        TimePickerDialog(
            title = stringResource(R.string.start_time),
            currentMinute = state.startMinute,
            endContextStartMinute = null,
            onDismiss = { pickingStart = false },
        ) { minute ->
            pickingStart = false
            onStateChange(state.copy(startMinute = minute))
        }
    }
    if (pickingEnd) {
        TimePickerDialog(
            title = stringResource(R.string.end_time),
            currentMinute = state.endMinute,
            endContextStartMinute = state.startMinute,
            onDismiss = { pickingEnd = false },
        ) { minute ->
            pickingEnd = false
            onStateChange(state.copy(endMinute = minute))
        }
    }
}

private val DAY_LETTERS = listOf("M", "T", "W", "T", "F", "S", "S")
private val DAY_NAME_RES = listOf(
    R.string.monday, R.string.tuesday, R.string.wednesday, R.string.thursday,
    R.string.friday, R.string.saturday, R.string.sunday,
)

@Composable
private fun DayPresets(
    daysMask: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
) {
    val presets = listOf(
        stringResource(R.string.every_day) to DaycapFormat.ALL_DAYS_MASK,
        stringResource(R.string.weekdays) to DaycapFormat.WEEKDAYS_MASK,
        stringResource(R.string.weekends) to DaycapFormat.WEEKENDS_MASK,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        presets.forEach { (label, mask) ->
            val isSelected = daysMask == mask
            val selectDescription = stringResource(R.string.select, label)
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                    )
                    .border(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else DaycapTheme.extended.hairline,
                        MaterialTheme.shapes.small,
                    )
                    .clickable(enabled = enabled) { onSelect(mask) }
                    .semantics {
                        role = Role.Button
                        selected = isSelected
                        contentDescription = selectDescription
                    }
                    .padding(horizontal = Space.md),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = DaycapType.MonoLabel,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@Composable
private fun DaySelector(
    daysMask: Int,
    enabled: Boolean,
    onDaysMaskChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        for (index in 0..6) {
            val selected = (daysMask shr index) and 1 == 1
            val dayName = stringResource(DAY_NAME_RES[index])
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(
                        if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                    )
                    .clickable(enabled = enabled) {
                        onDaysMaskChange(daysMask xor (1 shl index))
                    }
                    .semantics {
                        role = Role.Checkbox
                        this.selected = selected
                        contentDescription = dayName
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = DAY_LETTERS[index],
                    style = DaycapType.MonoLabel,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@Composable
private fun TimeRow(
    label: String,
    minute: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(
                text = DaycapFormat.formatMinuteOfDay(minute),
                style = DaycapType.MonoLabel,
            )
        }
    }
}

@Composable
private fun TimePickerDialog(
    title: String,
    currentMinute: Int,
    endContextStartMinute: Int?,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
    val options = remember { DaycapFormat.minuteOptions() }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (currentMinute / DaycapFormat.MINUTE_STEP)
            .coerceIn(0, options.lastIndex),
    )
    var selectedMinute by remember(currentMinute) { mutableStateOf(currentMinute) }
    val crossesMidnight = endContextStartMinute != null && selectedMinute < endContextStartMinute

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                Text(
                    text = buildString {
                        append(stringResource(R.string.selected_time, DaycapFormat.formatMinuteOfDay(selectedMinute)))
                        if (crossesMidnight) append(stringResource(R.string.next_day))
                    },
                    style = DaycapType.MonoLabel,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(Space.sm))
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                ) {
                    items(options, key = { it }) { minute ->
                        val selected = minute == selectedMinute
                        val nextDay = endContextStartMinute != null && minute < endContextStartMinute
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(MaterialTheme.shapes.extraSmall)
                                .background(
                                    if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        Color.Transparent
                                    },
                                )
                                .clickable { selectedMinute = minute }
                                .padding(horizontal = Space.md),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = DaycapFormat.formatMinuteOfDay(minute),
                                style = DaycapType.MonoLabel,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.weight(1f),
                            )
                            if (nextDay) {
                                Text(
                                    text = stringResource(R.string.next_day_2),
                                    style = DaycapType.MonoCaption,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onPick(selectedMinute) }) {
                Text(stringResource(R.string.set))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
