package com.gooner.alarm.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf

/**
 * The city chosen for spoken weather. When a city is set, the weather sentence
 * is fetched for those coordinates and no location permission is needed; when
 * it is cleared, the app falls back to the device location (permission optional).
 * Observable so the Settings UI updates instantly.
 */
object WeatherStore {
    private const val PREFS_NAME = "alarm_weather"
    private const val KEY_CITY = "city_name"
    private const val KEY_LAT = "city_lat"
    private const val KEY_LON = "city_lon"

    /** Display name of the chosen city, or null when using device location. */
    val city = mutableStateOf<String?>(null)
    val lat = mutableStateOf<Double?>(null)
    val lon = mutableStateOf<Double?>(null)

    private var prefs: SharedPreferences? = null
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val shared = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = shared
        city.value = shared.getString(KEY_CITY, null)
        lat.value = if (shared.contains(KEY_LAT)) shared.getFloat(KEY_LAT, 0f).toDouble() else null
        lon.value = if (shared.contains(KEY_LON)) shared.getFloat(KEY_LON, 0f).toDouble() else null
    }

    fun setCity(context: Context, name: String, latitude: Double, longitude: Double) {
        city.value = name
        lat.value = latitude
        lon.value = longitude
        prefs?.edit()
            ?.putString(KEY_CITY, name)
            ?.putFloat(KEY_LAT, latitude.toFloat())
            ?.putFloat(KEY_LON, longitude.toFloat())
            ?.apply()
    }

    /** Falls back to device location; location permission stays optional. */
    fun clearCity(context: Context) {
        city.value = null
        lat.value = null
        lon.value = null
        prefs?.edit()
            ?.remove(KEY_CITY)
            ?.remove(KEY_LAT)
            ?.remove(KEY_LON)
            ?.apply()
    }

    fun hasCity(): Boolean = city.value != null && lat.value != null && lon.value != null
}
