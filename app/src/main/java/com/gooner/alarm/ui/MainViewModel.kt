package com.gooner.alarm.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gooner.alarm.AlarmApp
import com.gooner.alarm.data.Alarm
import com.gooner.alarm.data.ScheduleType
import com.gooner.alarm.data.WakeEvent
import com.gooner.alarm.schedule.ScheduleCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class NextAlarmInfo(val alarm: Alarm, val ringAt: Long)

/** Rollup of wake events for the home-screen stats card. */
data class WakeStats(
    val total: Int,
    val cleanThisWeek: Int,
    val snoozesThisWeek: Int,
    val streakDays: Int
)

/** Debug-only description of an alarm used to drive end-to-end checks from adb. */
data class DebugAlarmSpec(
    val label: String = "Test alarm",
    val scheduleType: ScheduleType = ScheduleType.FIXED,
    val startMinute: Int = 0,
    val endMinute: Int = 0,
    val intervalMinutes: Int = 5,
    val daysMask: Int = 0,
    val qrMode: com.gooner.alarm.data.QrMode = com.gooner.alarm.data.QrMode.OFF,
    val snoozeMinutes: Int = 5,
    val volume: Int = 85,
    val vibrate: Boolean = true,
    val vibratePattern: Int = 0,
    val shakeDismiss: Boolean = false
)

sealed interface SaveOutcome {
    data class Success(val id: Long) : SaveOutcome
    data class Error(val message: String) : SaveOutcome
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as AlarmApp).container

    val alarms: StateFlow<List<Alarm>> = container.repository.alarms.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val wakeStats: StateFlow<WakeStats> = container.database.wakeEventDao().observeAll()
        .map { events -> computeWakeStats(events, System.currentTimeMillis()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = WakeStats(0, 0, 0, 0)
        )

    private val ticker = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(10_000L)
        }
    }

    val nextAlarm: StateFlow<NextAlarmInfo?> = combine(alarms, ticker) { list, now ->
        var best: NextAlarmInfo? = null
        for (alarm in list) {
            if (alarm.enabled) {
                val ringAt = ScheduleCalculator.nextOccurrenceAfter(alarm, now)
                if (ringAt != null && (best == null || ringAt < best!!.ringAt)) {
                    best = NextAlarmInfo(alarm, ringAt)
                }
            }
            val snooze = alarm.snoozeUntil
            if (snooze != null) {
                val candidate = if (snooze > now) snooze else now + 500L
                if (best == null || candidate < best!!.ringAt) {
                    best = NextAlarmInfo(alarm, candidate)
                }
            }
        }
        best
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    suspend fun loadAlarm(id: Long): Alarm? = container.repository.get(id)

    fun resolveSoundName(uri: Uri, onDone: (String) -> Unit) {
        viewModelScope.launch {
            val name = withContext(Dispatchers.IO) { container.soundStore.displayName(uri) }
            onDone(name)
        }
    }

    fun saveAlarm(
        draft: Alarm,
        original: Alarm?,
        pendingSoundUri: Uri?,
        pendingSoundName: String?,
        onResult: (SaveOutcome) -> Unit
    ) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                var importedPath: String? = null
                try {
                    val finalDraft = if (pendingSoundUri != null) {
                        val imported = container.soundStore.import(pendingSoundUri, pendingSoundName)
                        importedPath = imported.absolutePath
                        draft.copy(soundPath = imported.absolutePath, soundName = imported.displayName)
                    } else {
                        draft
                    }
                    val id = container.repository.save(finalDraft, original)
                    container.scheduler.scheduleNext()
                    SaveOutcome.Success(id)
                } catch (e: Exception) {
                    importedPath?.let { path -> runCatching { File(path).delete() } }
                    SaveOutcome.Error(e.message ?: "Could not save the alarm")
                }
            }
            onResult(outcome)
        }
    }

    fun setEnabled(alarmId: Long, enabled: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                container.repository.setEnabled(alarmId, enabled)
                container.scheduler.scheduleNext()
            }
        }
    }

    fun deleteAlarm(alarmId: Long) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                container.repository.delete(alarmId)
                container.scheduler.scheduleNext()
            }
        }
    }

    /**
     * Debug-only data setup used for screenshots and end-to-end checks from adb.
     * Runs in one coroutine so a reset always completes before rows are inserted.
     */
    fun debugPopulate(
        reset: Boolean = false,
        demo: Boolean = false,
        many: Int = 0,
        spec: DebugAlarmSpec? = null
    ) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val dao = container.database.alarmDao()
                if (reset) dao.deleteAll()
                if (demo && container.repository.count() == 0) {
                    val everyDay = Alarm.ALL_DAYS
                    val weekdays = (1 shl 0) or (1 shl 1) or (1 shl 2) or (1 shl 3) or (1 shl 4)
                    val weekend = (1 shl 5) or (1 shl 6)
                    val demoAlarms = listOf(
                        Alarm(
                            label = "Sunrise window",
                            scheduleType = ScheduleType.WINDOW,
                            startMinute = 6 * 60,
                            endMinute = 7 * 60,
                            intervalMinutes = 5,
                            daysMask = everyDay,
                            volume = 76,
                            snoozeMinutes = 5,
                            qrMode = com.gooner.alarm.data.QrMode.GENERATED
                        ),
                        Alarm(
                            label = "Morning stretch",
                            scheduleType = ScheduleType.FIXED,
                            startMinute = 6 * 60 + 30,
                            daysMask = weekdays,
                            volume = 85,
                            snoozeMinutes = 10,
                            qrMode = com.gooner.alarm.data.QrMode.ANY
                        ),
                        Alarm(
                            label = "Weekend brunch",
                            scheduleType = ScheduleType.FIXED,
                            startMinute = 9 * 60,
                            daysMask = weekend,
                            enabled = false,
                            volume = 70,
                            snoozeMinutes = 10,
                            qrMode = com.gooner.alarm.data.QrMode.OFF
                        ),
                        Alarm(
                            label = "Take vitamins",
                            scheduleType = ScheduleType.FIXED,
                            startMinute = 21 * 60 + 30,
                            daysMask = everyDay,
                            volume = 60,
                            vibrate = false,
                            snoozeMinutes = 15,
                            qrMode = com.gooner.alarm.data.QrMode.OFF
                        )
                    )
                    for (alarm in demoAlarms) {
                        container.repository.save(alarm, null)
                    }
                }
                if (many > 0) {
                    for (index in 0 until many) {
                        val minute = (index * 7 + 5) % 1440
                        container.repository.save(
                            Alarm(
                                label = "Test alarm ${index + 1}",
                                scheduleType = ScheduleType.FIXED,
                                startMinute = minute,
                                daysMask = Alarm.ALL_DAYS,
                                volume = 70,
                                qrMode = if (index % 10 == 0) com.gooner.alarm.data.QrMode.ANY else com.gooner.alarm.data.QrMode.OFF
                            ),
                            null
                        )
                    }
                }
                if (spec != null) {
                    container.repository.save(
                        Alarm(
                            label = spec.label,
                            scheduleType = spec.scheduleType,
                            startMinute = spec.startMinute,
                            endMinute = spec.endMinute,
                            intervalMinutes = spec.intervalMinutes,
                            daysMask = spec.daysMask,
                            qrMode = spec.qrMode,
                            snoozeMinutes = spec.snoozeMinutes,
                            volume = spec.volume,
                            vibrate = spec.vibrate,
                            vibratePattern = spec.vibratePattern,
                            shakeDismiss = spec.shakeDismiss
                        ),
                        null
                    )
                }
                container.scheduler.scheduleNext()
            }
        }
    }

    fun scheduleNow() {
        viewModelScope.launch { withContext(Dispatchers.IO) { container.scheduler.scheduleNext() } }
    }

    fun defaultNewAlarm(): Alarm {
        val now = java.time.LocalTime.now()
        val start = (((now.hour * 60 + now.minute) / 5 + 1) * 5) % 1440
        return Alarm(
            scheduleType = ScheduleType.FIXED,
            startMinute = start,
            enabled = true
        )
    }

    private fun computeWakeStats(events: List<WakeEvent>, now: Long): WakeStats {
        val weekAgo = now - 7L * 24 * 60 * 60 * 1000
        val cleanThisWeek = events.count { !it.snoozed && it.answeredAt >= weekAgo }
        val snoozesThisWeek = events.count { it.snoozed && it.answeredAt >= weekAgo }
        val zone = java.time.ZoneId.systemDefault()
        val cleanDays = events.filter { !it.snoozed }
            .map { java.time.Instant.ofEpochMilli(it.answeredAt).atZone(zone).toLocalDate() }
            .toSet()
        // Streak of consecutive days with at least one clean dismissal, counted
        // from today (or yesterday when today hasn't happened yet).
        var day = java.time.LocalDate.now(zone)
        if (day !in cleanDays) day = day.minusDays(1)
        var streak = 0
        while (day in cleanDays) {
            streak++
            day = day.minusDays(1)
        }
        return WakeStats(events.size, cleanThisWeek, snoozesThisWeek, streak)
    }
}
