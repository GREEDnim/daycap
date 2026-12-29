package dev.greednim.daycap.domain

import dev.greednim.daycap.domain.model.Schedule
import dev.greednim.daycap.domain.model.ScheduleValidation
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

/** Pure quiet-hour window evaluation and boundary math. */
object ScheduleMath {
    fun dayIndex(dayOfWeek: DayOfWeek): Int = dayOfWeek.value - 1

    fun dayBit(dayOfWeek: DayOfWeek): Int = 1 shl dayIndex(dayOfWeek)

    fun maskHasDay(daysMask: Int, dayIndex: Int): Boolean = (daysMask shr dayIndex) and 1 == 1

    /**
     * A non-overnight window is active on [Schedule.startMinute, endMinute).
     * An overnight window starts on the selected day and ends on the next
     * local day; the next day's bit is not consulted for the morning half.
     */
    fun isActive(schedule: Schedule, nowEpochMs: Long, zoneId: ZoneId): Boolean {
        if (!schedule.enabled || schedule.deletedAtEpochMs != null) return false
        val zoned = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId)
        val minuteOfDay = zoned.hour * 60 + zoned.minute
        val todayIndex = dayIndex(zoned.dayOfWeek)
        return if (schedule.startMinute < schedule.endMinute) {
            maskHasDay(schedule.daysMask, todayIndex) &&
                minuteOfDay >= schedule.startMinute &&
                minuteOfDay < schedule.endMinute
        } else {
            when {
                minuteOfDay >= schedule.startMinute -> maskHasDay(schedule.daysMask, todayIndex)
                minuteOfDay < schedule.endMinute -> maskHasDay(schedule.daysMask, (todayIndex + 6) % 7)
                else -> false
            }
        }
    }

    /**
     * Next instant strictly after [afterEpochMs] where this schedule starts or
     * ends. Looks back one day for an overnight window that began yesterday
     * and ahead eight days to cover a once-a-week mask.
     */
    fun nextTransitionEpochMs(schedule: Schedule, afterEpochMs: Long, zoneId: ZoneId): Long? {
        if (!schedule.enabled || schedule.deletedAtEpochMs != null) return null
        val today = Instant.ofEpochMilli(afterEpochMs).atZone(zoneId).toLocalDate()
        var best: Long? = null

        for (offset in -1L..8L) {
            val date = today.plusDays(offset)
            if (!maskHasDay(schedule.daysMask, dayIndex(date.dayOfWeek))) continue

            val start = date
                .atTime(schedule.startMinute / 60, schedule.startMinute % 60)
                .atZone(zoneId)
                .toInstant()
                .toEpochMilli()
            if (start > afterEpochMs) best = best.minOrNull(start)

            val endDate = if (schedule.startMinute < schedule.endMinute) date else date.plusDays(1)
            val end = endDate
                .atTime(schedule.endMinute / 60, schedule.endMinute % 60)
                .atZone(zoneId)
                .toInstant()
                .toEpochMilli()
            if (end > afterEpochMs) best = best.minOrNull(end)
        }
        return best
    }

    /** Instant at which an active quiet-hours window ends, or null when not active. */
    fun activeEndEpochMs(schedule: Schedule, nowEpochMs: Long, zoneId: ZoneId): Long? {
        if (!isActive(schedule, nowEpochMs, zoneId)) return null
        val zoned = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId)
        val minuteOfDay = zoned.hour * 60 + zoned.minute
        val endDate = when {
            schedule.startMinute < schedule.endMinute -> zoned.toLocalDate()
            minuteOfDay >= schedule.startMinute -> zoned.toLocalDate().plusDays(1)
            else -> zoned.toLocalDate()
        }
        return endDate
            .atTime(schedule.endMinute / 60, schedule.endMinute % 60)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
    }

    /** Bitmask for a set of weekdays, ready for storage in `days_mask`. */
    fun daysMaskOf(vararg days: DayOfWeek): Int =
        days.fold(0) { mask, day -> mask or dayBit(day) }.also {
            ScheduleValidation.validate(0, 1, it)
        }

    private fun Long?.minOrNull(other: Long): Long = if (this == null) other else minOf(this, other)
}
