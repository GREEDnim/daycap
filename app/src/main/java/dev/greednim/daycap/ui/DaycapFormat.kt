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

    fun formatLimit(minutes: Int): String =
        if (minutes <= 0) "No daily limit" else "$minutes min/day"

    /** Whole minutes remaining today (rounded up), floored at 0. */
    fun minutesLeft(limitMinutes: Int, usageMs: Long): Long {
        if (limitMinutes <= 0) return 0L
        val remainingMs = limitMinutes * 60_000L - usageMs.coerceAtLeast(0L)
        if (remainingMs <= 0L) return 0L
        return (remainingMs + 59_999L) / 60_000L
    }

    /** Whole minutes over the daily cap (rounded up), 0 while under it. */
    fun minutesOver(limitMinutes: Int, usageMs: Long): Long {
        if (limitMinutes <= 0) return 0L
        val overMs = usageMs.coerceAtLeast(0L) - limitMinutes * 60_000L
        if (overMs <= 0L) return 0L
        return (overMs + 59_999L) / 60_000L
    }

    /** "23 min left · 7 of 30 min used" or "0 min left · 11m over limit". */
    fun formatRemaining(limitMinutes: Int, usageMs: Long): String {
        if (limitMinutes <= 0) return "No daily limit"
        val left = minutesLeft(limitMinutes, usageMs)
        val used = usageMs.coerceAtLeast(0L) / 60_000L
        if (left > 0L) return "$left min left · $used of $limitMinutes min used"
        val over = minutesOver(limitMinutes, usageMs)
        return if (over > 0L) "0 min left · ${over}m over limit" else "0 min left · limit reached"
    }

    /** Countdown as m:ss for an active emergency pass. */
    fun formatCountdown(remainingMs: Long): String {
        val totalSeconds = (remainingMs.coerceAtLeast(0L) + 999L) / 1000L
        return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
    }

    fun formatDays(count: Int): String = "$count ${if (count == 1) "day" else "days"}"

    /** Formats a streak bounded by the calculation window as "60+ days" at the cap. */
    fun formatStreakDays(count: Int, cap: Int): String =
        if (cap > 0 && count >= cap) "$cap+ days" else formatDays(count)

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

    /** X-axis labels aligned to chart bars: weekday names for a week, sparse dates anchored to today for longer ranges. */
    fun chartDayLabels(days: List<LocalDate>): List<String> {
        if (days.isEmpty()) return emptyList()
        if (days.size <= 7) {
            return days.map { it.format(DateTimeFormatter.ofPattern("EEE", Locale.US)) }
        }
        val labels = MutableList(days.size) { "" }
        val formatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
        // Anchor the sparse labels to the latest day so the right edge is always labelled.
        var index = days.lastIndex
        while (index >= 0) {
            labels[index] = days[index].format(formatter)
            index -= 7
        }
        return labels
    }

    /** 15-minute increments for the schedule time picker. */
    fun minuteOptions(): List<Int> = (0 until MINUTES_PER_DAY step MINUTE_STEP).toList()
}
