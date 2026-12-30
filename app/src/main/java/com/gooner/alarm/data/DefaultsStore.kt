package com.gooner.alarm.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf

/**
 * Alarm default values configured in Preferences. When an alarm row has
 * useDefaults = true, these values are copied into the row at save time so the
 * ring path only reads row fields. Observable so Compose UI updates instantly.
 */
object DefaultsStore {
    private const val PREFS_NAME = "alarm_defaults"
    private const val KEY_VOLUME = "volume"
    private const val KEY_VIBRATE = "vibrate"
    private const val KEY_VIBRATE_PATTERN = "vibrate_pattern"
    private const val KEY_SNOOZE = "snooze_minutes"
    private const val KEY_GENTLE = "gentle_wake"
    private const val KEY_GENTLE_SECONDS = "gentle_seconds"
    private const val KEY_SPEAK_TIME = "speak_time"
    private const val KEY_SPEAK_WEATHER = "speak_weather"
    private const val KEY_SPEAK_LABEL = "speak_label"
    private const val KEY_LOUD = "loud_burst"

    val volume = mutableStateOf(80)
    val vibrate = mutableStateOf(true)
    val vibratePattern = mutableStateOf(0)
    val snoozeMinutes = mutableStateOf(5)
    val gentleWake = mutableStateOf(false)
    val gentleRampSeconds = mutableStateOf(30)
    val speakTime = mutableStateOf(false)
    val speakWeather = mutableStateOf(false)
    val speakLabel = mutableStateOf(false)
    val loudBurst = mutableStateOf(false)

    private var prefs: SharedPreferences? = null
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val shared = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = shared
        volume.value = shared.getInt(KEY_VOLUME, 80).coerceIn(0, 100)
        vibrate.value = shared.getBoolean(KEY_VIBRATE, true)
        vibratePattern.value = shared.getInt(KEY_VIBRATE_PATTERN, 0).coerceIn(0, 4)
        snoozeMinutes.value = shared.getInt(KEY_SNOOZE, 5).coerceIn(1, 60)
        gentleWake.value = shared.getBoolean(KEY_GENTLE, false)
        gentleRampSeconds.value = shared.getInt(KEY_GENTLE_SECONDS, 30).coerceIn(5, 1800)
        speakTime.value = shared.getBoolean(KEY_SPEAK_TIME, false)
        speakWeather.value = shared.getBoolean(KEY_SPEAK_WEATHER, false)
        speakLabel.value = shared.getBoolean(KEY_SPEAK_LABEL, false)
        loudBurst.value = shared.getBoolean(KEY_LOUD, false)
    }

    fun setVolume(context: Context, value: Int) {
        volume.value = value.coerceIn(0, 100)
        prefs?.edit()?.putInt(KEY_VOLUME, volume.value)?.apply()
    }

    fun setVibrate(context: Context, value: Boolean) {
        vibrate.value = value
        prefs?.edit()?.putBoolean(KEY_VIBRATE, value)?.apply()
    }

    fun setVibratePattern(context: Context, value: Int) {
        vibratePattern.value = value.coerceIn(0, 4)
        prefs?.edit()?.putInt(KEY_VIBRATE_PATTERN, vibratePattern.value)?.apply()
    }

    fun setSnoozeMinutes(context: Context, value: Int) {
        snoozeMinutes.value = value.coerceIn(1, 60)
        prefs?.edit()?.putInt(KEY_SNOOZE, snoozeMinutes.value)?.apply()
    }

    fun setGentleWake(context: Context, value: Boolean) {
        gentleWake.value = value
        prefs?.edit()?.putBoolean(KEY_GENTLE, value)?.apply()
    }

    fun setGentleRampSeconds(context: Context, value: Int) {
        gentleRampSeconds.value = value.coerceIn(5, 1800)
        prefs?.edit()?.putInt(KEY_GENTLE_SECONDS, gentleRampSeconds.value)?.apply()
    }

    fun setSpeakTime(context: Context, value: Boolean) {
        speakTime.value = value
        prefs?.edit()?.putBoolean(KEY_SPEAK_TIME, value)?.apply()
    }

    fun setSpeakWeather(context: Context, value: Boolean) {
        speakWeather.value = value
        prefs?.edit()?.putBoolean(KEY_SPEAK_WEATHER, value)?.apply()
    }

    fun setSpeakLabel(context: Context, value: Boolean) {
        speakLabel.value = value
        prefs?.edit()?.putBoolean(KEY_SPEAK_LABEL, value)?.apply()
    }

    fun setLoudBurst(context: Context, value: Boolean) {
        loudBurst.value = value
        prefs?.edit()?.putBoolean(KEY_LOUD, value)?.apply()
    }

    /** Copies the defaults onto a row when useDefaults is true. */
    fun applyTo(alarm: Alarm): Alarm {
        if (!alarm.useDefaults) return alarm
        return alarm.copy(
            volume = volume.value,
            vibrate = vibrate.value,
            vibratePattern = vibratePattern.value,
            snoozeMinutes = snoozeMinutes.value,
            gentleWake = gentleWake.value,
            gentleRampSeconds = gentleRampSeconds.value,
            speakTime = speakTime.value,
            speakWeather = speakWeather.value,
            speakLabel = speakLabel.value,
            loudBurst = loudBurst.value
        )
    }
}
