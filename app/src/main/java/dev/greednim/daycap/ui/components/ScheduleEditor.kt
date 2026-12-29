package dev.greednim.daycap.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.greednim.daycap.domain.model.ScheduleDraft
import dev.greednim.daycap.ui.DaycapFormat

data class ScheduleUiState(
    val exists: Boolean = false,
    val enabled: Boolean = false,
    val startMinute: Int = 22 * 60,
    val endMinute: Int = 7 * 60,
    val daysMask: Int = DaycapFormat.ALL_DAYS_MASK,
) {
    val isOvernight: Boolean get() = startMinute > endMinute
    val timesValid: Boolean get() = startMinute != endMinute
    val isValid: Boolean get() = timesValid && daysMask != 0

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
) {
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Quiet hours",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Block during a window, even when daily time remains.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = state.enabled,
                onCheckedChange = { checked ->
                    onStateChange(state.copy(enabled = checked, exists = state.exists || checked))
                },
            )
        }

        if (state.enabled) {
            Spacer(Modifier.height(16.dp))
            DaySelector(
                daysMask = state.daysMask,
                onDaysMaskChange = { onStateChange(state.copy(daysMask = it)) },
            )
            Spacer(Modifier.height(14.dp))
            TimeRow(label = "Starts", minute = state.startMinute) { pickingStart = true }
            Spacer(Modifier.height(8.dp))
            TimeRow(label = "Ends", minute = state.endMinute) { pickingEnd = true }
            Spacer(Modifier.height(10.dp))
            if (!state.timesValid) {
                Text(
                    text = "Start and end must differ.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            } else {
                Text(
                    text = DaycapFormat.formatSchedule(
                        startMinute = state.startMinute,
                        endMinute = state.endMinute,
                        daysMask = state.daysMask,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (state.isOvernight) {
                    Text(
                        text = "Overnight window — ends the next morning.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (pickingStart) {
        TimePickerDialog(
            title = "Start time",
            currentMinute = state.startMinute,
            onDismiss = { pickingStart = false },
        ) { minute ->
            pickingStart = false
            onStateChange(state.copy(startMinute = minute))
        }
    }
    if (pickingEnd) {
        TimePickerDialog(
            title = "End time",
            currentMinute = state.endMinute,
            onDismiss = { pickingEnd = false },
        ) { minute ->
            pickingEnd = false
            onStateChange(state.copy(endMinute = minute))
        }
    }
}

private val DAY_LETTERS = listOf("M", "T", "W", "T", "F", "S", "S")

@Composable
private fun DaySelector(
    daysMask: Int,
    onDaysMaskChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (index in 0..6) {
            val selected = (daysMask shr index) and 1 == 1
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                    )
                    .clickable {
                        val next = daysMask xor (1 shl index)
                        // A schedule needs at least one selected day.
                        if (next != 0) onDaysMaskChange(next)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = DAY_LETTERS[index],
                    style = MaterialTheme.typography.labelLarge,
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
        OutlinedButton(onClick = onClick, shape = RoundedCornerShape(12.dp)) {
            Text(
                text = DaycapFormat.formatMinuteOfDay(minute),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun TimePickerDialog(
    title: String,
    currentMinute: Int,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
    val options = remember { DaycapFormat.minuteOptions() }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (currentMinute / DaycapFormat.MINUTE_STEP)
            .coerceIn(0, options.lastIndex),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp),
            ) {
                items(options, key = { it }) { minute ->
                    val selected = minute == currentMinute
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                } else {
                                    Color.Transparent
                                },
                            )
                            .clickable { onPick(minute) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = DaycapFormat.formatMinuteOfDay(minute),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
