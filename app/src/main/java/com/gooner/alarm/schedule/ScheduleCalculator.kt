package com.gooner.alarm.schedule

import com.gooner.alarm.data.Alarm
import com.gooner.alarm.data.DayMask
import com.gooner.alarm.data.ScheduleType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Pure date/time logic for FIXED and WINDOW alarms. No Android dependencies, so it is
 * covered directly by JVM unit tests.
 */
object ScheduleCalculator {

    /** Length of a window in minutes. Equal start/end means a full 24-hour window. */
    fun windowDurationMinutes(alarm: Alarm): Int {
        val raw = ((alarm.endMinute - alarm.startMinute) % 1440 + 1440) % 1440
        return if (raw == 0) 1440 else raw
    }

    /** Number of rings in one run of a WINDOW alarm. Fixed alarms always have one. */
    fun ringCount(alarm: Alarm): Int {
        if (alarm.scheduleType != ScheduleType.WINDOW) return 1
        return windowDurationMinutes(alarm) / alarm.intervalMinutes.coerceAtLeast(1) + 1
    }

    /** Wall-clock minute-of-day of the slot at [index], wrapping past midnight. */
    fun slotMinuteOfDay(alarm: Alarm, index: Int): Int {
        return ((alarm.startMinute + index * alarm.intervalMinutes) % 1440 + 1440) % 1440
    }

    /** Epoch day of the next start time strictly after [afterMs]; used to anchor once windows. */
    fun nextAnchorEpochDay(startMinute: Int, afterMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val zdt = Instant.ofEpochMilli(afterMs).atZone(zone)
        val todayStart = zdt.toLocalDate().atTime(startMinute / 60, startMinute % 60).atZone(zone)
        return (if (todayStart.toInstant().toEpochMilli() > afterMs) todayStart.toLocalDate() else todayStart.toLocalDate().plusDays(1)).toEpochDay()
    }

    /** First regular ring strictly after [afterMs], or null if this alarm has no future rings. */
    fun nextOccurrenceAfter(alarm: Alarm, afterMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        return when (alarm.scheduleType) {
            ScheduleType.FIXED -> nextFixed(alarm, afterMs, zone)
            ScheduleType.WINDOW -> nextWindow(alarm, afterMs, zone)
        }
    }

    /** All regular rings in [fromInclusiveMs, toInclusiveMs], ascending. */
    fun occurrencesBetween(
        alarm: Alarm,
        fromInclusiveMs: Long,
        toInclusiveMs: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<Long> {
        if (toInclusiveMs < fromInclusiveMs) return emptyList()
        val result = ArrayList<Long>()
        var cursor = fromInclusiveMs - 1
        var guard = 0
        while (guard++ < 5000) {
            val next = nextOccurrenceAfter(alarm, cursor, zone) ?: break
            if (next > toInclusiveMs) break
            result.add(next)
            cursor = next
        }
        return result
    }

    private fun nextFixed(alarm: Alarm, afterMs: Long, zone: ZoneId): Long? {
        val today = Instant.ofEpochMilli(afterMs).atZone(zone).toLocalDate()
        val candidates = if (alarm.daysMask == 0) {
            // A once alarm's next ring is simply the next time that clock time comes around.
            // It is disabled by the repository once it actually rings.
            listOf(today, today.plusDays(1))
        } else {
            (0..7).map { today.plusDays(it.toLong()) }.filter { daySelected(alarm.daysMask, it) }
        }
        for (date in candidates) {
            val candidate = startOfMinute(date, alarm.startMinute, zone)
            if (candidate > afterMs) return candidate
        }
        return null
    }

    private fun nextWindow(alarm: Alarm, afterMs: Long, zone: ZoneId): Long? {
        val afterDate = Instant.ofEpochMilli(afterMs).atZone(zone).toLocalDate()
        // Start one day early so an overnight window that began yesterday is still considered.
        val firstDate = afterDate.minusDays(1)
        val count = ringCount(alarm)
        val stepMs = alarm.intervalMinutes.coerceAtLeast(1) * 60_000L
        for (offset in 0..9) {
            val date = firstDate.plusDays(offset.toLong())
            val valid = if (alarm.daysMask == 0) {
                alarm.onceDateEpochDay != null && alarm.onceDateEpochDay == date.toEpochDay()
            } else {
                daySelected(alarm.daysMask, date)
            }
            if (!valid) continue
            val start = startOfMinute(date, alarm.startMinute, zone)
            for (index in 0 until count) {
                val candidate = start + index * stepMs
                if (candidate > afterMs) return candidate
            }
        }
        return null
    }

    private fun startOfMinute(date: LocalDate, minuteOfDay: Int, zone: ZoneId): Long {
        return date.atTime(minuteOfDay / 60, minuteOfDay % 60).atZone(zone).toInstant().toEpochMilli()
    }

    private fun daySelected(mask: Int, date: LocalDate): Boolean {
        // java.time: Monday = 1 .. Sunday = 7; mask index 0 = Monday.
        return mask and (1 shl (date.dayOfWeek.value - 1)) != 0
    }
}
