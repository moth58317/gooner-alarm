package com.gooner.alarm.ring

import com.gooner.alarm.data.Alarm
import com.gooner.alarm.data.QrMode
import com.gooner.alarm.data.ScheduleType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Snapshot of the alarm currently ringing. */
data class ActiveRing(
    val alarmId: Long,
    val label: String,
    val volume: Int,
    val vibrate: Boolean,
    val vibratePattern: Int,
    val shakeDismiss: Boolean,
    val snoozeMinutes: Int,
    val qrMode: QrMode,
    val qrToken: String,
    val soundPath: String?,
    val soundName: String?,
    val scheduleType: ScheduleType,
    val startMinute: Int,
    val endMinute: Int,
    val intervalMinutes: Int,
    val daysMask: Int,
    val gentleWake: Boolean,
    val gentleRampSeconds: Int,
    val speakTime: Boolean,
    val speakWeather: Boolean,
    val speakLabel: Boolean,
    val loudBurst: Boolean
)

fun Alarm.toActiveRing(): ActiveRing = ActiveRing(
    alarmId = id,
    label = label,
    volume = volume,
    vibrate = vibrate,
    vibratePattern = vibratePattern,
    shakeDismiss = shakeDismiss,
    snoozeMinutes = snoozeMinutes,
    qrMode = qrMode,
    qrToken = qrToken,
    soundPath = soundPath,
    soundName = soundName,
    scheduleType = scheduleType,
    startMinute = startMinute,
    endMinute = endMinute,
    intervalMinutes = intervalMinutes,
    daysMask = daysMask,
    gentleWake = gentleWake,
    gentleRampSeconds = gentleRampSeconds,
    speakTime = speakTime,
    speakWeather = speakWeather,
    speakLabel = speakLabel,
    loudBurst = loudBurst
)

/** Bridges the ringing service and the full-screen ringing activity (same process). */
object RingController {
    private val _active = MutableStateFlow<ActiveRing?>(null)
    val active: StateFlow<ActiveRing?> = _active.asStateFlow()

    private val _queuedCount = MutableStateFlow(0)
    val queuedCount: StateFlow<Int> = _queuedCount.asStateFlow()

    internal fun setActive(ring: ActiveRing?) {
        _active.value = ring
    }

    internal fun setQueuedCount(count: Int) {
        _queuedCount.value = count.coerceAtLeast(0)
    }

    internal fun clear() {
        _active.value = null
        _queuedCount.value = 0
    }
}
