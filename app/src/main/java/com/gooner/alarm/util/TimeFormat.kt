package com.gooner.alarm.util

import android.content.Context
import android.text.format.DateFormat
import com.gooner.alarm.data.Alarm
import com.gooner.alarm.data.DayMask
import com.gooner.alarm.data.ScheduleType
import com.gooner.alarm.schedule.ScheduleCalculator
import com.gooner.alarm.ui.theme.ThemeStore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object TimeFormat {
    private val locale = Locale.US

    /** System setting, overridden by the user's 12-hour toggle in Preferences. */
    fun is24Hour(context: Context): Boolean =
        DateFormat.is24HourFormat(context) && !ThemeStore.force12Hour.value

    fun formatMinute(minuteOfDay: Int, is24Hour: Boolean): String {
        val normalized = ((minuteOfDay % 1440) + 1440) % 1440
        val hour = normalized / 60
        val minute = normalized % 60
        return if (is24Hour) {
            String.format(locale, "%02d:%02d", hour, minute)
        } else {
            val suffix = if (hour < 12) "AM" else "PM"
            val h12 = when (val h = hour % 12) { 0 -> 12; else -> h }
            String.format(locale, "%d:%02d %s", h12, minute, suffix)
        }
    }

    fun formatTime(epochMs: Long, is24Hour: Boolean, zone: ZoneId = ZoneId.systemDefault()): String {
        val t = Instant.ofEpochMilli(epochMs).atZone(zone)
        return formatMinute(t.hour * 60 + t.minute, is24Hour)
    }

    /** "6:00 – 7:00 AM" when both ends share a period, otherwise "11:00 PM – 12:30 AM". */
    fun formatWindowRange(startMinute: Int, endMinute: Int, is24Hour: Boolean): String {
        val start = formatMinute(startMinute, is24Hour)
        val end = formatMinute(endMinute, is24Hour)
        if (is24Hour) return "$start – $end"
        val endSuffix = end.takeLast(3)
        val startSuffix = start.takeLast(3)
        return if (startSuffix == endSuffix) {
            "${start.dropLast(3).trimEnd()} – $end"
        } else {
            "$start – $end"
        }
    }

    fun formatCountdown(targetMs: Long, nowMs: Long): String {
        val diff = (targetMs - nowMs).coerceAtLeast(0L)
        val totalMinutes = diff / 60_000L
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        val minutes = totalMinutes % 60
        return when {
            days > 0 -> "in ${days}d ${hours}h"
            hours > 0 && minutes > 0 -> "in ${hours}h ${minutes}m"
            hours > 0 -> "in ${hours}h"
            minutes > 0 -> "in ${minutes}m"
            diff >= 60_000L -> "in 1m"
            else -> "in less than a minute"
        }
    }

    /** Just the day word: Today / Tomorrow / Yesterday / "EEE, MMM d". */
    fun formatRelativeDayWord(epochMs: Long, nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val targetDate = Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        return when (targetDate) {
            today -> "Today"
            today.plusDays(1) -> "Tomorrow"
            today.minusDays(1) -> "Yesterday"
            else -> targetDate.format(DateTimeFormatter.ofPattern("EEE, MMM d", locale))
        }
    }

    fun formatRelativeDay(epochMs: Long, nowMs: Long, is24Hour: Boolean, zone: ZoneId = ZoneId.systemDefault()): String {
        val day = formatRelativeDayWord(epochMs, nowMs, zone)
        return "$day, ${formatTime(epochMs, is24Hour, zone)}"
    }

    fun formatFullDate(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        return Instant.ofEpochMilli(epochMs).atZone(zone)
            .format(DateTimeFormatter.ofPattern("EEEE, MMMM d", locale))
    }

    fun formatShortDate(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        return Instant.ofEpochMilli(epochMs).atZone(zone)
            .format(DateTimeFormatter.ofPattern("EEE, MMM d", locale))
    }

    fun formatClock(epochMs: Long, is24Hour: Boolean, zone: ZoneId = ZoneId.systemDefault()): String {
        val t = Instant.ofEpochMilli(epochMs).atZone(zone)
        val pattern = if (is24Hour) "HH:mm" else "h:mm"
        return t.format(DateTimeFormatter.ofPattern(pattern, locale))
    }

    fun formatClockSuffix(epochMs: Long, is24Hour: Boolean, zone: ZoneId = ZoneId.systemDefault()): String {
        if (is24Hour) return ""
        val t = Instant.ofEpochMilli(epochMs).atZone(zone)
        return t.format(DateTimeFormatter.ofPattern("a", locale))
    }

    /** Main title shown on a home card. */
    fun alarmTitle(alarm: Alarm, is24Hour: Boolean): String {
        return when (alarm.scheduleType) {
            ScheduleType.FIXED -> formatMinute(alarm.startMinute, is24Hour)
            ScheduleType.WINDOW -> formatWindowRange(alarm.startMinute, alarm.endMinute, is24Hour)
        }
    }

    /** Secondary line under the title. */
    fun alarmDetail(alarm: Alarm): String {
        val repeat = DayMask.summary(alarm.daysMask)
        return when (alarm.scheduleType) {
            ScheduleType.FIXED -> repeat
            ScheduleType.WINDOW -> {
                val count = ScheduleCalculator.ringCount(alarm)
                val unit = if (count == 1) "ring" else "rings"
                "Every ${alarm.intervalMinutes} min · $count $unit · $repeat"
            }
        }
    }

    /** Compact window preview, e.g. "6:00, 6:05, 6:10 … 7:00 AM". */
    fun formatSlotPreview(alarm: Alarm, is24Hour: Boolean): String {
        if (alarm.scheduleType != ScheduleType.WINDOW) {
            return formatMinute(alarm.startMinute, is24Hour)
        }
        val count = ScheduleCalculator.ringCount(alarm)
        val slots = (0 until count).map { ScheduleCalculator.slotMinuteOfDay(alarm, it) }
        val labels = slots.map { formatMinute(it, is24Hour) }
        return when {
            labels.size == 1 -> labels[0]
            labels.size <= 5 -> labels.joinToString(", ")
            else -> "${labels.take(3).joinToString(", ")} … ${labels.last()}"
        }
    }

    /** Short label for a window's length, e.g. "1 hr" or "24 hr". */
    fun windowLengthLabel(alarm: Alarm): String {
        if (alarm.scheduleType != ScheduleType.WINDOW) return ""
        val duration = ScheduleCalculator.windowDurationMinutes(alarm)
        val hours = duration / 60
        val minutes = duration % 60
        return when {
            hours == 0 -> "$minutes min"
            minutes == 0 -> "$hours hr"
            else -> "${hours}h ${minutes}m"
        }
    }
}
