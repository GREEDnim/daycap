package dev.greednim.daycap.ui.components

import androidx.compose.runtime.SideEffect
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.togetherWith
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.BorderStroke
import dev.greednim.daycap.R
import androidx.compose.ui.res.stringResource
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
import dev.greednim.daycap.ui.theme.Space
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

@Composable
private fun ChartDay.description(): String {
    val usage = DaycapFormat.formatDuration(usageMs)
    val limit = limitThresholdMs
    return when {
        limit != null -> {
            val state = if (isOverLimit) stringResource(R.string.over_limit) else stringResource(R.string.within_limit)
            val baselineNote = if (baselineMs > 0L) {
                stringResource(R.string.chart_baseline_note, DaycapFormat.formatDuration(baselineMs))
            } else {
                ""
            }
            stringResource(
                R.string.chart_day_limit,
                DaycapFormat.formatDay(day), usage, limitMinutes ?: 0, baselineNote, state,
            )
        }
        status == DayStatus.KEPT -> stringResource(R.string.chart_day_kept, DaycapFormat.formatDay(day), usage)
        status == DayStatus.BROKEN -> stringResource(R.string.chart_day_broken, DaycapFormat.formatDay(day), usage)
        status == DayStatus.SKIPPED -> stringResource(R.string.chart_day_skipped, DaycapFormat.formatDay(day), usage)
        else -> stringResource(R.string.chart_day_plain, DaycapFormat.formatDay(day), usage)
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
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .height(chartHeight),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Read the animation state in the draw phase so bar growth only
                    // invalidates this Canvas instead of recomposing the chart.
                    val grown = growth.value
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
                        val descriptionText = item.description()
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = stringResource(R.string.show_day_details),
                                ) {
                                    selectedIndex = if (selectedIndex == index) null else index
                                }
                                .semantics {
                                    role = Role.Button
                                    this.selected = isSelected
                                    contentDescription = descriptionText
                                },
                        )
                    }
                }
                var lastCalloutDay by remember { mutableStateOf<ChartDay?>(null) }
                SideEffect { if (selectedDay != null) lastCalloutDay = selectedDay }
                androidx.compose.animation.AnimatedVisibility(
                    visible = selectedDay != null && selectedIndex != null,
                    enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.92f, animationSpec = tween(160)),
                    exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.92f, animationSpec = tween(120)),
                    modifier = Modifier.align(Alignment.TopStart),
                ) {
                    val day = selectedDay ?: lastCalloutDay ?: return@AnimatedVisibility
                    val slot = maxWidth / days.size
                    val center = slot * ((selectedIndex ?: 0) + 0.5f)
                    val chipWidth = 96.dp
                    val targetX = (center - chipWidth / 2)
                        .coerceIn(0.dp, (maxWidth - chipWidth).coerceAtLeast(0.dp))
                    val x by animateDpAsState(
                        targetValue = targetX,
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = 500f),
                        label = "calloutX",
                    )
                    Surface(
                        modifier = Modifier.offset(x = x),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, DaycapTheme.extended.hairline),
                        shadowElevation = 4.dp,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.chart_callout,
                                day.label.ifBlank { DaycapFormat.formatDay(day.day) },
                                DaycapFormat.formatDuration(day.usageMs),
                            ),
                            style = DaycapType.MonoCaption,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = Space.sm, vertical = Space.xs),
                        )
                    }
                }
                if (!hasUsage) {
                    Text(
                        text = stringResource(R.string.no_usage_recorded_yet),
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
        AnimatedContent(
            targetState = selectedDay,
            transitionSpec = {
                (fadeIn(tween(170)) togetherWith fadeOut(tween(110)))
                    .using(SizeTransform(clip = false) { _, _ -> tween(200) })
            },
            label = "selectedDayDetail",
        ) { day ->
            if (day != null) {
                Column(modifier = Modifier.padding(top = Space.sm)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = DaycapFormat.formatDay(day.day).uppercase(),
                            style = DaycapType.MonoCaption,
                            color = onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = DaycapFormat.formatDuration(day.usageMs),
                            style = DaycapType.MonoLabel,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(Modifier.height(Space.xs))
                    val detail = when {
                        day.limitMinutes != null -> buildString {
                            append(stringResource(R.string.n_min_limit, day.limitMinutes ?: 0))
                            if (day.baselineMs > 0L) {
                                append(stringResource(R.string.from_when_the_rule_started))
                                append(
                                    stringResource(
                                        R.string.duration_earlier_ignored,
                                        DaycapFormat.formatDuration(day.baselineMs),
                                    ),
                                )
                            }
                            append(if (day.isOverLimit) stringResource(R.string.over_limit_2) else stringResource(R.string.within_limit_2))
                        }
                        day.status == DayStatus.KEPT -> stringResource(R.string.all_limits_kept)
                        day.status == DayStatus.BROKEN -> stringResource(R.string.over_limit_3)
                        day.status == DayStatus.SKIPPED -> stringResource(R.string.no_active_daily_limit)
                        else -> stringResource(R.string.screen_time)
                    }
                    Text(
                        text = detail,
                        style = DaycapType.MonoCaption,
                        color = if (day.isOverLimit || day.status == DayStatus.BROKEN) {
                            error
                        } else {
                            onSurfaceVariant
                        },
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.tap_a_bar_for_day_details),
                    style = DaycapType.MonoCaption,
                    color = onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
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
    val dotShape = RoundedCornerShape(5.dp)
    val columns = if (days.size <= 7) days.size else 10
    val dotSize = if (columns <= 7) 26.dp else 20.dp
    val lastDay = days.last()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        days.chunked(columns).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                row.forEach { item ->
                    val statusLabel = when (item.status) {
                        DayStatus.KEPT -> stringResource(R.string.kept_lower)
                        DayStatus.BROKEN -> stringResource(R.string.over_limit)
                        DayStatus.SKIPPED -> stringResource(R.string.no_limit_yet)
                    }
                    val dotDescription = stringResource(R.string.day_colon_status, DaycapFormat.formatDay(item.day), statusLabel)
                    val targetDotColor = when (item.status) {
                        DayStatus.KEPT -> keptColor
                        DayStatus.BROKEN -> brokenColor
                        DayStatus.SKIPPED -> skippedColor
                    }
                    val dotColor by animateColorAsState(
                        targetValue = targetDotColor,
                        animationSpec = tween(220),
                        label = "streakDotColor",
                    )
                    var dotModifier = Modifier
                        .size(dotSize)
                        .clip(dotShape)
                        .background(dotColor)
                        .semantics {
                            contentDescription = dotDescription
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
        stringResource(R.string.kept_title) to DaycapTheme.extended.dotOn,
        stringResource(R.string.over_limit_3) to DaycapTheme.extended.signal,
        stringResource(R.string.no_limit_yet_2) to DaycapTheme.extended.dotOff,
    )
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { (label, color) ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(color)
                        .border(
                            width = if (label == stringResource(R.string.no_limit_yet_2)) 1.5.dp else 0.dp,
                            color = if (label == stringResource(R.string.no_limit_yet_2)) {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            },
                            shape = RoundedCornerShape(3.dp),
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
