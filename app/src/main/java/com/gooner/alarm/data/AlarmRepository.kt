package com.gooner.alarm.data

import android.content.Context
import com.gooner.alarm.schedule.ScheduleCalculator
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.time.ZoneId
import java.util.UUID

/**
 * Owns all writes to alarm rows and the custom sound files that belong to them.
 */
class AlarmRepository(
    private val dao: AlarmDao,
    context: Context,
    private val zone: ZoneId = ZoneId.systemDefault()
) {
    private val appContext = context.applicationContext
    private val soundsDir: File
        get() = File(appContext.filesDir, "sounds")

    val alarms: Flow<List<Alarm>> = dao.observeAll()

    suspend fun get(id: Long): Alarm? = dao.getById(id)

    suspend fun count(): Int = dao.count()

    /**
     * Inserts or updates an alarm. [original] is the row as it was loaded into the editor,
     * or null for a new alarm. Timing fields, once-window anchor and sound cleanup are
     * normalised here so the UI can stay simple.
     */
    suspend fun save(draft: Alarm, original: Alarm?): Long {
        val now = System.currentTimeMillis()
        // When "use defaults" is on, pull the Preferences values into the row so
        // the ring path only ever reads row fields.
        val withDefaults = DefaultsStore.applyTo(draft)
        val clean = withDefaults.copy(
            label = draft.label.trim().take(60),
            startMinute = draft.startMinute.coerceIn(0, 1439),
            endMinute = draft.endMinute.coerceIn(0, 1439),
            intervalMinutes = draft.intervalMinutes.coerceIn(1, 720),
            volume = withDefaults.volume.coerceIn(0, 100),
            snoozeMinutes = withDefaults.snoozeMinutes.coerceIn(1, 60),
            gentleRampSeconds = withDefaults.gentleRampSeconds.coerceIn(5, 1800),
            qrToken = draft.qrToken.ifBlank { UUID.randomUUID().toString() }
        )

        if (original == null) {
            val fresh = normalizeOnce(
                clean.copy(id = 0, lastConsumedAt = 0L, snoozeUntil = null, createdAt = now),
                now,
                forceNewAnchor = true
            )
            return dao.insert(fresh)
        }

        val scheduleChanged = original.scheduleType != clean.scheduleType ||
            original.startMinute != clean.startMinute ||
            original.endMinute != clean.endMinute ||
            original.intervalMinutes != clean.intervalMinutes ||
            original.daysMask != clean.daysMask
        val freshOnceWindow = clean.scheduleType == ScheduleType.WINDOW &&
            clean.daysMask == 0 &&
            (original.scheduleType != ScheduleType.WINDOW || original.daysMask != 0)

        val merged = normalizeOnce(
            clean.copy(
                id = original.id,
                enabled = original.enabled,
                lastConsumedAt = if (scheduleChanged) 0L else original.lastConsumedAt,
                snoozeUntil = null,
                onceDateEpochDay = original.onceDateEpochDay,
                createdAt = original.createdAt
            ),
            now,
            forceNewAnchor = scheduleChanged || freshOnceWindow || original.onceDateEpochDay == null
        )

        if (!original.soundPath.isNullOrBlank() && original.soundPath != merged.soundPath) {
            deleteOwnedSound(original.soundPath)
        }
        dao.update(merged)
        return merged.id
    }

    /** Turning an alarm on starts it fresh; turning it off also cancels any pending snooze. */
    suspend fun setEnabled(id: Long, enabled: Boolean) {
        val alarm = dao.getById(id) ?: return
        if (!enabled) {
            dao.update(alarm.copy(enabled = false, snoozeUntil = null))
            return
        }
        val now = System.currentTimeMillis()
        val refreshed = alarm.copy(
            enabled = true,
            snoozeUntil = null,
            lastConsumedAt = 0L,
            onceDateEpochDay = if (alarm.scheduleType == ScheduleType.WINDOW && alarm.daysMask == 0) {
                ScheduleCalculator.nextAnchorEpochDay(alarm.startMinute, now, zone)
            } else {
                null
            }
        )
        dao.update(refreshed)
    }

    suspend fun delete(id: Long) {
        val alarm = dao.getById(id) ?: return
        dao.deleteById(id)
        deleteOwnedSound(alarm.soundPath)
    }

    /**
     * Marks a regular ring as consumed. A once alarm is disabled when it rings (fixed)
     * or when its last window slot has been consumed (window). Returns the fresh row.
     */
    suspend fun consumeRegularOccurrence(id: Long, occurrenceMs: Long, now: Long): Alarm? {
        val alarm = dao.getById(id) ?: return null
        var updated = alarm.copy(
            lastConsumedAt = maxOf(alarm.lastConsumedAt, occurrenceMs),
            snoozeUntil = null
        )
        if (updated.enabled && updated.daysMask == 0) {
            val finished = when (updated.scheduleType) {
                ScheduleType.FIXED -> true
                ScheduleType.WINDOW ->
                    ScheduleCalculator.nextOccurrenceAfter(updated, maxOf(now, occurrenceMs), zone) == null
            }
            if (finished) updated = updated.copy(enabled = false)
        }
        dao.update(updated)
        return updated
    }

    suspend fun clearSnooze(id: Long) {
        val alarm = dao.getById(id) ?: return
        if (alarm.snoozeUntil != null) {
            dao.update(alarm.copy(snoozeUntil = null))
        }
    }

    suspend fun setSnooze(id: Long, untilMs: Long) {
        val alarm = dao.getById(id) ?: return
        dao.update(alarm.copy(snoozeUntil = untilMs))
    }

    private fun normalizeOnce(alarm: Alarm, now: Long, forceNewAnchor: Boolean): Alarm {
        if (alarm.scheduleType != ScheduleType.WINDOW || alarm.daysMask != 0) {
            return alarm.copy(onceDateEpochDay = null)
        }
        return if (forceNewAnchor || alarm.onceDateEpochDay == null) {
            alarm.copy(
                onceDateEpochDay = ScheduleCalculator.nextAnchorEpochDay(alarm.startMinute, now, zone),
                lastConsumedAt = if (forceNewAnchor) 0L else alarm.lastConsumedAt
            )
        } else {
            alarm
        }
    }

    private fun deleteOwnedSound(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path)
            if (file.canonicalPath.startsWith(soundsDir.canonicalPath + File.separator)) {
                file.delete()
            }
        }
    }
}
