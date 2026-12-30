package com.gooner.alarm.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

enum class ScheduleType { FIXED, WINDOW }

enum class QrMode { OFF, ANY, GENERATED }

/**
 * One alarm row. A WINDOW alarm is still a single row: its repeated rings are
 * derived from startMinute, endMinute and intervalMinutes by ScheduleCalculator.
 */
@Entity(tableName = "alarms")
data class Alarm(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String = "",
    val enabled: Boolean = true,
    val scheduleType: ScheduleType = ScheduleType.FIXED,
    /** Minutes from midnight, 0..1439. */
    val startMinute: Int = 7 * 60,
    /** Only used for WINDOW alarms. May be before startMinute (overnight). Equal start/end means 24h. */
    val endMinute: Int = 8 * 60,
    val intervalMinutes: Int = 5,
    /** 0 = once; bits 0..6 = Monday..Sunday. */
    val daysMask: Int = 0,
    /** Absolute path of a copied custom audio file, or null for the bundled sound. */
    val soundPath: String? = null,
    val soundName: String? = null,
    val volume: Int = 80,
    val vibrate: Boolean = true,
    /** Vibration pattern while ringing (0 = classic, 1..4 = named patterns). */
    val vibratePattern: Int = 0,
    /** Dismiss by shaking the phone on the ringing screen. */
    val shakeDismiss: Boolean = false,
    val snoozeMinutes: Int = 5,
    val qrMode: QrMode = QrMode.OFF,
    val qrToken: String = UUID.randomUUID().toString(),
    /** Latest regular occurrence consumed by the ringing engine (epoch millis). */
    val lastConsumedAt: Long = 0L,
    /** Pending snooze ring time (epoch millis), even when a once alarm is already disabled. */
    val snoozeUntil: Long? = null,
    /** For a once WINDOW alarm: epoch day of the start date of its single window. */
    val onceDateEpochDay: Long? = null,
    /** When true, volume/vibrate/snooze/gentle/TTS/loud are pulled from DefaultsStore at save time. */
    val useDefaults: Boolean = false,
    /** Gentle wake-up: ramp volume up from a low floor over this many seconds. */
    val gentleWake: Boolean = false,
    /** Ramp duration in seconds (15/30/60/300 presets or custom). */
    val gentleRampSeconds: Int = 30,
    /** Speak the time before the sound. */
    val speakTime: Boolean = false,
    /** Speak the weather before the sound. */
    val speakWeather: Boolean = false,
    /** Speak the alarm label before the sound. */
    val speakLabel: Boolean = false,
    /** Extra-loud effect: jump to max volume 30s after ringing starts and stay loud. */
    val loudBurst: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val ONCE = 0
        const val ALL_DAYS = 0b111_1111
    }
}

object DayMask {
    private val shortNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    private val initials = listOf("M", "T", "W", "T", "F", "S", "S")

    fun shortName(index: Int): String = shortNames[index]
    fun initial(index: Int): String = initials[index]
    fun bit(index: Int): Int = 1 shl index

    fun isSelected(mask: Int, index: Int): Boolean = mask and bit(index) != 0

    fun toggle(mask: Int, index: Int): Int = mask xor bit(index)

    fun summary(mask: Int, mondayFirst: Boolean = true): String {
        if (mask == 0) return "Once"
        if (mask and Alarm.ALL_DAYS == Alarm.ALL_DAYS) return "Every day"
        val weekdays = bit(0) or bit(1) or bit(2) or bit(3) or bit(4)
        val weekend = bit(5) or bit(6)
        if (mask == weekdays) return "Weekdays"
        if (mask == weekend) return "Weekends"
        val names = (0..6).filter { isSelected(mask, it) }.map { shortNames[it] }
        return names.joinToString(", ")
    }
}
