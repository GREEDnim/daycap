package dev.greednim.daycap.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.greednim.daycap.domain.DayStatus
import dev.greednim.daycap.domain.DayStreak
import dev.greednim.daycap.ui.DaycapFormat
import dev.greednim.daycap.ui.theme.DaycapTheme
import dev.greednim.daycap.ui.theme.DaycapType
import java.time.LocalDate

/** One bar on a usage chart, optionally carrying a daily limit for that day. */
data class ChartDay(
    val day: LocalDate,
    val usageMs: Long,
    val limitMinutes: Int? = null,
    val label: String = "",
    /** Raw usage ignored before a fresh-start rule started on this day. */
    val baselineMs: Long = 0L,
    val status: DayStatus? = null,
) {
    /** Raw usage at which this day crosses its limit (baseline + limit). */
    val limitThresholdMs: Long?
        get() = limitMinutes?.let { it.toLong() * 60_000L + baselineMs.coerceAtLeast(0L) }

    val isOverLimit: Boolean
        get() = limitThresholdMs?.let { usageMs > it } == true
}

private val AXIS_WIDTH = 36.dp

private fun ChartDay.description(): String {
    val usage = DaycapFormat.formatDuration(usageMs)
    val limit = limitThresholdMs
    return when {
        limit != null -> {
            val state = if (isOverLimit) "over limit" else "within limit"
            val baselineNote = if (baselineMs > 0L) {
                ", counting from when the rule started (${DaycapFormat.formatDuration(baselineMs)} ignored)"
            } else {
                ""
            }
            "${DaycapFormat.formatDay(day)}: $usage screen time, $limitMinutes minute limit$baselineNote, $state"
        }
        status == DayStatus.KEPT -> "${DaycapFormat.formatDay(day)}: $usage screen time, all limits kept"
        status == DayStatus.BROKEN -> "${DaycapFormat.formatDay(day)}: $usage screen time, over limit"
        status == DayStatus.SKIPPED -> "${DaycapFormat.formatDay(day)}: $usage screen time, no active daily limit"
        else -> "${DaycapFormat.formatDay(day)}: $usage screen time"
    }
}

/**
 * Custom Compose Canvas bar chart shared by Insights and per-app detail.
 * Bars over their daily limit are drawn in the error/coral color; a dashed
 * line traces each day's cap (including limit changes across the range).
 */
@Composable
fun UsageBarChart(
    days: List<ChartDay>,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 176.dp,
) {
    if (days.isEmpty()) return
    val primary = MaterialTheme.colorScheme.primary
    val error = MaterialTheme.colorScheme.error
    val outline = MaterialTheme.colorScheme.outline
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    var selectedIndex by remember(days) { mutableStateOf<Int?>(null) }
    val selectedDay = selectedIndex?.let(days::getOrNull)
    val maxValueMs = remember(days) {
        days.maxOfOrNull { item ->
            maxOf(item.usageMs.coerceAtLeast(0L), item.limitThresholdMs ?: 0L)
        } ?: 0L
    }
    val scaleMaxMs = maxValueMs.coerceAtLeast(1L)
    val hasUsage = days.any { it.usageMs > 0L }
    val hasLimit = days.any { it.limitMinutes != null }
    // One authored moment: bars grow from the baseline when the range changes.
    val growth = remember { Animatable(1f) }
    var firstComposition by remember { mutableStateOf(true) }
    LaunchedEffect(days) {
        if (firstComposition) {
            firstComposition = false
            return@LaunchedEffect
        }
        growth.snapTo(0f)
        growth.animateTo(1f, tween(durationMillis = 420, easing = FastOutSlowInEasing))
    }
    val grown = growth.value

    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top) {
            Column(
                modifier = Modifier
                    .width(AXIS_WIDTH)
                    .height(chartHeight),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = DaycapFormat.formatAxisDuration(maxValueMs),
                    style = DaycapType.MonoCaption,
                    color = onSurfaceVariant,
                )
                Text(
                    text = DaycapFormat.formatAxisDuration(maxValueMs / 2L),
                    style = DaycapType.MonoCaption,
                    color = onSurfaceVariant,
                )
                Text(
                    text = "0",
                    style = DaycapType.MonoCaption,
                    color = onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(chartHeight),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val width = size.width
                    val height = size.height
                    val topInset = 4.dp.toPx()
                    val plotHeight = (height - topInset).coerceAtLeast(1f)
                    val slot = width / days.size

                    fun yFor(valueMs: Long): Float {
                        val ratio = (valueMs.toFloat() / scaleMaxMs.toFloat()).coerceIn(0f, 1f)
                        return topInset + (1f - ratio * grown) * plotHeight
                    }

                    // Subtle horizontal grid: baseline, quarters, and top.
                    for (index in 0..4) {
                        val y = topInset + plotHeight * index / 4f
                        drawLine(
                            color = outline.copy(alpha = if (index == 4) 0.9f else 0.35f),
                            start = Offset(0f, y),
                            end = Offset(width, y),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }

                    // Selected-day highlight behind bars/grid emphasis.
                    if (selectedIndex != null && selectedIndex in days.indices) {
                        drawRect(
                            color = outline.copy(alpha = 0.28f),
                            topLeft = Offset(selectedIndex!! * slot, 0f),
                            size = Size(slot, height),
                        )
                    }

                    val barWidth = (slot * 0.56f).coerceAtMost(26.dp.toPx())
                    val corner = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    val minBarHeight = 2.dp.toPx()
                    days.forEachIndexed { index, item ->
                        if (item.usageMs <= 0L) return@forEachIndexed
                        val overLimit = item.isOverLimit
                        val barColor = if (overLimit) error else primary
                        val rawHeight = (item.usageMs.toFloat() / scaleMaxMs.toFloat())
                            .coerceIn(0f, 1f) * plotHeight * grown
                        val barHeight = rawHeight.coerceAtLeast(minBarHeight)
                        val left = index * slot + (slot - barWidth) / 2f
                        val top = height - barHeight
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(left, top),
                            size = Size(barWidth, barHeight),
                            cornerRadius = corner,
                        )
                        // Square off the bottom edge so bars sit flush on the baseline.
                        val cornerRadiusPx = corner.y
                        if (barHeight > cornerRadiusPx) {
                            drawRect(
                                color = barColor,
                                topLeft = Offset(left, height - cornerRadiusPx),
                                size = Size(barWidth, cornerRadiusPx),
                            )
                        }
                    }

                    if (hasLimit) {
                        val path = Path()
                        var index = 0
                        while (index < days.size) {
                            val thresholdMs = days[index].limitThresholdMs
                            if (thresholdMs == null) {
                                index++
                                continue
                            }
                            var endIndex = index
                            while (
                                endIndex + 1 < days.size &&
                                days[endIndex + 1].limitThresholdMs == thresholdMs
                            ) {
                                endIndex++
                            }
                            val segmentStartX = index * slot
                            val segmentEndX = (endIndex + 1) * slot
                            val y = yFor(thresholdMs)
                            path.moveTo(segmentStartX, y)
                            path.lineTo(segmentEndX, y)
                            val nextThresholdMs = days.getOrNull(endIndex + 1)?.limitThresholdMs
                            if (nextThresholdMs != null) {
                                path.lineTo(segmentEndX, yFor(nextThresholdMs))
                            }
                            index = endIndex + 1
                        }
                        drawPath(
                            path = path,
                            color = onSurfaceVariant.copy(alpha = 0.9f),
                            style = Stroke(
                                width = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(
                                    floatArrayOf(6.dp.toPx(), 4.dp.toPx()),
                                    0f,
                                ),
                            ),
                        )
                    }
                }
                Row(
                    modifier = Modifier.matchParentSize(),
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    days.forEachIndexed { index, item ->
                        val isSelected = selectedIndex == index
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "Show day details",
                                ) {
                                    selectedIndex = if (selectedIndex == index) null else index
                                }
                                .semantics {
                                    role = Role.Button
                                    this.selected = isSelected
                                    contentDescription = item.description()
                                },
                        )
                    }
                }
                if (!hasUsage) {
                    Text(
                        text = "No usage recorded yet",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }
        }
        ChartDayLabels(
            days = days,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = AXIS_WIDTH + 8.dp, top = 8.dp),
        )
        if (selectedDay != null) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = DaycapFormat.formatDay(selectedDay.day).uppercase(),
                    style = DaycapType.MonoCaption,
                    color = onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = DaycapFormat.formatDuration(selectedDay.usageMs),
                    style = DaycapType.MonoLabel,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(2.dp))
            val detail = when {
                selectedDay.limitMinutes != null -> buildString {
                    append("${selectedDay.limitMinutes} min limit")
                    if (selectedDay.baselineMs > 0L) {
                        append(" from when the rule started")
                        append(" · ${DaycapFormat.formatDuration(selectedDay.baselineMs)} earlier ignored")
                    }
                    append(if (selectedDay.isOverLimit) " · over limit" else " · within limit")
                }
                selectedDay.status == DayStatus.KEPT -> "All limits kept"
                selectedDay.status == DayStatus.BROKEN -> "Over limit"
                selectedDay.status == DayStatus.SKIPPED -> "No active daily limit"
                else -> "Screen time"
            }
            Text(
                text = detail,
                style = DaycapType.MonoCaption,
                color = if (selectedDay.isOverLimit || selectedDay.status == DayStatus.BROKEN) {
                    error
                } else {
                    onSurfaceVariant
                },
            )
        } else {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Tap a bar for day details",
                style = DaycapType.MonoCaption,
                color = onSurfaceVariant,
            )
        }
    }
}

/**
 * Places sparse x-axis labels centered over their day slot, clamped inside the
 * chart width so 30-day dates ("Nov 30") are not clipped by a single narrow
 * slot.
 */
@Composable
private fun ChartDayLabels(
    days: List<ChartDay>,
    modifier: Modifier = Modifier,
) {
    val labelStyle = DaycapType.MonoCaption
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    Layout(
        modifier = modifier,
        content = {
            days.forEach { item ->
                if (item.label.isNotEmpty()) {
                    Text(
                        text = item.label,
                        style = labelStyle,
                        color = labelColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints()) }
        val width = constraints.maxWidth
        val height = placeables.maxOfOrNull { it.height } ?: 0
        layout(width, height) {
            var labelIndex = 0
            days.forEachIndexed { index, item ->
                if (item.label.isNotEmpty()) {
                    val placeable = placeables[labelIndex++]
                    val slotCenter = ((index + 0.5f) / days.size * width).toInt()
                    val maxX = (width - placeable.width).coerceAtLeast(0)
                    val x = (slotCenter - placeable.width / 2).coerceIn(0, maxX)
                    placeable.placeRelative(x, 0)
                }
            }
        }
    }
}

/** Kept / broken / skipped dot history for a fixed trailing window. */
@Composable
fun StreakDots(
    days: List<DayStreak>,
    modifier: Modifier = Modifier,
) {
    if (days.isEmpty()) return
    val keptColor = DaycapTheme.extended.dotOn
    val brokenColor = DaycapTheme.extended.signal
    val skippedColor = DaycapTheme.extended.dotOff
    // Stronger outline keeps "no limit yet" cells legible against the background.
    val skippedBorder = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    val todayRing = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
    val dotShape = RoundedCornerShape(2.dp)
    val columns = if (days.size <= 7) days.size else 10
    val dotSize = if (columns <= 7) 26.dp else 20.dp
    val lastDay = days.last()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        days.chunked(columns).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                row.forEach { item ->
                    val statusLabel = when (item.status) {
                        DayStatus.KEPT -> "kept"
                        DayStatus.BROKEN -> "over limit"
                        DayStatus.SKIPPED -> "no limit yet"
                    }
                    val dotColor = when (item.status) {
                        DayStatus.KEPT -> keptColor
                        DayStatus.BROKEN -> brokenColor
                        DayStatus.SKIPPED -> skippedColor
                    }
                    var dotModifier = Modifier
                        .size(dotSize)
                        .clip(dotShape)
                        .background(dotColor)
                        .semantics {
                            contentDescription = "${DaycapFormat.formatDay(item.day)}: $statusLabel"
                        }
                    if (item.status == DayStatus.SKIPPED) {
                        dotModifier = dotModifier.border(1.5.dp, skippedBorder, dotShape)
                    }
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (item == lastDay) {
                            Box(
                                modifier = Modifier
                                    .size(dotSize + 6.dp)
                                    .border(1.5.dp, todayRing, dotShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(modifier = dotModifier)
                            }
                        } else {
                            Box(modifier = dotModifier)
                        }
                    }
                }
                repeat(columns - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun StreakLegend(modifier: Modifier = Modifier) {
    val items = listOf(
        "Kept" to DaycapTheme.extended.dotOn,
        "Over limit" to DaycapTheme.extended.signal,
        "No limit yet" to DaycapTheme.extended.dotOff,
    )
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { (label, color) ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(color)
                        .border(
                            width = if (label == "No limit yet") 1.5.dp else 0.dp,
                            color = if (label == "No limit yet") {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            },
                            shape = RoundedCornerShape(2.dp),
                        ),
                )
                Text(
                    text = label,
                    style = DaycapType.MonoCaption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
