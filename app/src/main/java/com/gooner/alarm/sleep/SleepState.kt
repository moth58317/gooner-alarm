package com.gooner.alarm.sleep

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Live sleep-tracking state published by SleepService and observed by the
 * Sleep screen. [micLevel] is a smoothed 0..1 loudness used for the wave
 * animation; [quality] and [noiseEvents] update roughly once per second.
 */
object SleepState {
    private val _tracking = MutableStateFlow(false)
    private val _micLevel = MutableStateFlow(0f)
    private val _quality = MutableStateFlow(100)
    private val _noiseEvents = MutableStateFlow(0)
    private val _startedAt = MutableStateFlow<Long?>(null)

    val tracking: StateFlow<Boolean> = _tracking.asStateFlow()
    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()
    val quality: StateFlow<Int> = _quality.asStateFlow()
    val noiseEvents: StateFlow<Int> = _noiseEvents.asStateFlow()
    val startedAt: StateFlow<Long?> = _startedAt.asStateFlow()

    internal fun setTracking(tracking: Boolean, startedAt: Long?) {
        _tracking.value = tracking
        _startedAt.value = startedAt
        _micLevel.value = 0f
        _quality.value = 100
        _noiseEvents.value = 0
    }

    internal fun setMicLevel(level: Float) {
        _micLevel.value = level
    }

    internal fun setStats(quality: Int, noiseEvents: Int) {
        _quality.value = quality.coerceIn(0, 100)
        _noiseEvents.value = noiseEvents
    }
}
