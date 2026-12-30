package com.gooner.alarm.speech

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.gooner.alarm.data.WeatherStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume

/** One geocoding hit offered by the city picker. */
data class CityMatch(
    val name: String,
    val detail: String,
    val latitude: Double,
    val longitude: Double
)

/**
 * Fetches current weather from Open-Meteo (free, no API key) for a short spoken
 * reminder. When the user has chosen a city, its coordinates are used and no
 * location permission is needed; otherwise the device location is tried
 * (permission optional, degrades to "no weather"). Results are cached briefly
 * so a burst of alarms does not hammer the network, and any failure degrades
 * to "no weather" without breaking the ring.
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
     * A spoken-ready weather sentence, or null when the chosen city / device
     * location and network are unavailable. Never throws.
     */
    suspend fun currentWeatherSentence(): String? = withTimeoutOrNull(requestTimeoutMs) {
        runCatching {
            // Chosen city wins; device location is only an optional fallback.
            val coords: Pair<Double, Double>? =
                if (WeatherStore.hasCity()) {
                    val lat = WeatherStore.lat.value
                    val lon = WeatherStore.lon.value
                    if (lat != null && lon != null) round(lat) to round(lon) else null
                } else {
                    latestLocation()?.let { round(it.latitude) to round(it.longitude) }
                }
            if (coords == null) return@runCatching null
            val cached = cache[coords]
            if (cached != null && System.currentTimeMillis() - cached.at < cacheMs) {
                return@runCatching cached.text
            }
            val json = fetchJson(coords.first, coords.second) ?: return@runCatching null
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
            cache[coords] = CacheEntry(text, System.currentTimeMillis())
            text
        }.getOrNull()
    }

    /**
     * Geocoding search for the city picker (Open-Meteo, no API key). Returns at
     * most a handful of matches; an empty list means the query failed or found
     * nothing. Never throws.
     */
    suspend fun searchCities(query: String): List<CityMatch> =
        withTimeoutOrNull(requestTimeoutMs) {
        withContext(Dispatchers.IO) {
        runCatching {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val url = URL(
                "https://geocoding-api.open-meteo.com/v1/search" +
                    "?name=$encoded&count=5&language=en&format=json"
            )
            val json = url.openStream().use { JSONObject(String(it.readBytes(), Charsets.UTF_8)) }
            val results = json.optJSONArray("results") ?: return@runCatching emptyList()
            val matches = mutableListOf<CityMatch>()
            for (i in 0 until results.length()) {
                val hit = results.optJSONObject(i) ?: continue
                val name = hit.optString("name")
                val lat = hit.optDouble("latitude", Double.NaN)
                val lon = hit.optDouble("longitude", Double.NaN)
                if (name.isEmpty() || lat.isNaN() || lon.isNaN()) continue
                val parts = listOfNotNull(
                    hit.optString("admin1").takeIf { it.isNotEmpty() },
                    hit.optString("country").takeIf { it.isNotEmpty() }
                )
                matches += CityMatch(name, parts.joinToString(", "), lat, lon)
            }
            matches
        }.also { result ->
            result.onFailure { e ->
                android.util.Log.w("WeatherService", "City search failed for '$query'", e)
            }
        }.getOrDefault(emptyList())
        }
    } ?: emptyList()

    private suspend fun fetchJson(lat: Double, lon: Double): JSONObject? =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = URL(
                    "https://api.open-meteo.com/v1/forecast" +
                        "?latitude=$lat&longitude=$lon" +
                        "&current=temperature_2m,weather_code"
                )
                url.openStream().use { stream ->
                    JSONObject(String(stream.readBytes(), Charsets.UTF_8))
                }
            }.getOrNull()
        }

    /**
     * The device's current or most recent position, or null when permission,
     * providers or network are unavailable. Never throws. Used by the settings
     * "Use my location" pin and the spoken-weather fallback.
     */
    suspend fun deviceLocation(): Location? = latestLocation()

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
