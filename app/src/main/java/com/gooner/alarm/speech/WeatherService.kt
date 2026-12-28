package com.gooner.alarm.speech

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.URL
import kotlin.coroutines.resume

/**
 * Fetches current weather from Open-Meteo (free, no API key) for a short spoken
 * reminder. Results are cached briefly so a burst of alarms does not hammer the
 * network, and any failure degrades to "no weather" without breaking the ring.
 */
class WeatherService(context: Context) {
    private val appContext = context.applicationContext
    private val cache = mutableMapOf<Pair<Double, Double>, CacheEntry>()
    private val cacheMs = 30 * 60 * 1000L
    private val requestTimeoutMs = 8_000L

    private data class CacheEntry(val text: String, val at: Long)

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * A spoken-ready weather sentence, or null when location/permission/network
     * are unavailable. Never throws.
     */
    suspend fun currentWeatherSentence(): String? = withTimeoutOrNull(requestTimeoutMs) {
        runCatching {
            val location = latestLocation() ?: return@runCatching null
            val key = round(location.latitude) to round(location.longitude)
            val cached = cache[key]
            if (cached != null && System.currentTimeMillis() - cached.at < cacheMs) {
                return@runCatching cached.text
            }
            val json = fetchJson(location.latitude, location.longitude) ?: return@runCatching null
            val current = json.optJSONObject("current") ?: return@runCatching null
            val temp = current.optDouble("temperature_2m", Double.NaN)
            val code = current.optInt("weather_code", -1)
            if (temp.isNaN()) return@runCatching null
            val description = describeWeatherCode(code)
            val text = if (description != null) {
                "It's ${Math.round(temp)} degrees and $description outside."
            } else {
                "It's ${Math.round(temp)} degrees outside."
            }
            cache[key] = CacheEntry(text, System.currentTimeMillis())
            text
        }.getOrNull()
    }

    private fun fetchJson(lat: Double, lon: Double): JSONObject? = runCatching {
        val url = URL(
            "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,weather_code"
        )
        url.openStream().use { stream ->
            JSONObject(String(stream.readBytes(), Charsets.UTF_8))
        }
    }.getOrNull()

    /** Last known location first, then a short one-shot request as fallback. */
    private suspend fun latestLocation(): Location? {
        val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = manager.getProviders(true).filter { it != LocationManager.PASSIVE_PROVIDER }
        var best: Location? = null
        for (provider in providers) {
            runCatching {
                val last = manager.getLastKnownLocation(provider)
                if (last != null && (best == null || last.time > best.time)) best = last
            }
        }
        if (best != null) return best
        if (!hasLocationPermission()) return null
        return withTimeoutOrNull(requestTimeoutMs) {
            suspendCancellableCoroutine { continuation ->
                val receiver = object : android.location.LocationListener {
                    override fun onLocationChanged(location: Location) {
                        if (continuation.isActive) continuation.resume(location)
                    }
                    override fun onProviderEnabled(provider: String) = Unit
                    override fun onProviderDisabled(provider: String) = Unit
                }
                runCatching {
                    for (provider in providers) manager.requestSingleUpdate(provider, receiver, appContext.mainLooper)
                }
                continuation.invokeOnCancellation {
                    runCatching { manager.removeUpdates(receiver) }
                }
            }
        }
    }

    private fun describeWeatherCode(code: Int): String? = when (code) {
        0 -> "clear"
        1, 2 -> "mostly clear"
        3 -> "cloudy"
        45, 48 -> "foggy"
        51, 53, 55, 56, 57 -> "drizzly"
        61, 63, 65, 66, 67 -> "rainy"
        71, 73, 75, 76, 77 -> "snowy"
        80, 81, 82 -> "showery"
        85, 86 -> "snow showers"
        95, 96, 99 -> "thunderstorms"
        else -> null
    }

    private fun round(value: Double): Double = Math.round(value * 10) / 10.0
}
