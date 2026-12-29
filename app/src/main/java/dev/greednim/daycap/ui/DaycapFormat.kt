package dev.greednim.daycap.ui

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Pure display formatting shared by Compose screens; unit-testable. */
object DaycapFormat {
    const val ALL_DAYS_MASK = 0b111_1111
    const val WEEKDAYS_MASK = 0b001_1111
    const val WEEKENDS_MASK = 0b110_0000
    const val MINUTES_PER_DAY = 24 * 60
    const val MINUTE_STEP = 15

    private val DAY_LABELS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    fun formatMinuteOfDay(minute: Int): String {
        val clamped = ((minute % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
        return String.format(Locale.US, "%02d:%02d", clamped / 60, clamped % 60)
    }

    fun formatDuration(ms: Long): String {
        val totalMinutes = ms.coerceAtLeast(0L) / 60_000L
        if (totalMinutes < 60L) return "${totalMinutes}m"
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return if (minutes == 0L) "${hours}h" else "${hours}h ${minutes}m"
    }

    fun formatClockTime(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val time = Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalTime()
        return String.format(Locale.US, "%02d:%02d", time.hour, time.minute)
    }

    fun formatDay(day: LocalDate): String =
        day.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))

    fun formatDaysMask(daysMask: Int): String = when (daysMask) {
        ALL_DAYS_MASK -> "Every day"
        WEEKDAYS_MASK -> "Weekdays"
        WEEKENDS_MASK -> "Weekends"
        else -> DAY_LABELS.filterIndexed { index, _ -> (daysMask shr index) and 1 == 1 }
            .joinToString(", ")
            .ifBlank { "No days" }
    }

    fun formatSchedule(startMinute: Int, endMinute: Int, daysMask: Int): String {
        val timePart = if (startMinute > endMinute) {
            "${formatMinuteOfDay(startMinute)}–${formatMinuteOfDay(endMinute)} next day"
        } else {
            "${formatMinuteOfDay(startMinute)}–${formatMinuteOfDay(endMinute)}"
        }
        return "${formatDaysMask(daysMask)} · $timePart"
    }

    fun formatLimit(minutes: Int): String = if (minutes <= 0) "No daily cap" else "$minutes min/day"

    fun formatDays(count: Int): String = "$count ${if (count == 1) "day" else "days"}"

    /** Compact y-axis label for usage charts: minutes under an hour, hours above. */
    fun formatAxisDuration(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val totalMinutes = clamped / 60_000L
        if (totalMinutes < 60L) return "${totalMinutes}m"
        val hours = clamped / 3_600_000.0
        if (hours < 10.0) {
            val rounded = kotlin.math.round(hours * 10.0) / 10.0
            return if (rounded % 1.0 == 0.0) {
                "${rounded.toInt()}h"
            } else {
                String.format(Locale.US, "%.1fh", rounded)
            }
        }
        return "${kotlin.math.round(hours).toInt()}h"
    }

    /** X-axis labels aligned to chart bars: weekday names for 7 days, sparse dates for 30. */
    fun chartDayLabels(days: List<LocalDate>): List<String> {
        if (days.isEmpty()) return emptyList()
        if (days.size <= 7) {
            return days.map { it.format(DateTimeFormatter.ofPattern("EEE", Locale.US)) }
        }
        val labels = MutableList(days.size) { "" }
        val formatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
        var index = 0
        while (index < days.size) {
            labels[index] = days[index].format(formatter)
            index += 7
        }
        return labels
    }

    /** 15-minute increments for the schedule time picker. */
    fun minuteOptions(): List<Int> = (0 until MINUTES_PER_DAY step MINUTE_STEP).toList()
}
