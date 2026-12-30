package com.gooner.alarm.util

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/** One GitHub release, trimmed to what the app shows. */
data class LatestRelease(
    val tag: String,
    val version: String,
    val notes: String,
    val htmlUrl: String,
    val apkUrl: String?
)

/**
 * GitHub "latest release" fetcher plus the throttling state for the opening
 * update popup: checked at most once per day, and a skipped version is
 * remembered so its popup never appears again. Network failures stay silent.
 */
object UpdateChecker {
    const val REPO_URL = "https://github.com/moth58317/gooner-alarm"
    private const val RELEASES_API = "https://api.github.com/repos/moth58317/gooner-alarm/releases/latest"

    private const val PREFS_NAME = "alarm_updates"
    private const val KEY_LAST_CHECK_DAY = "last_check_epoch_day"
    private const val KEY_SKIPPED = "skipped_version"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Fetches the latest release; null when the request or parsing fails. Never throws. */
    suspend fun fetchLatest(): LatestRelease? = withContext(Dispatchers.IO) {
        runCatching {
            val connection = URL(RELEASES_API).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 15_000
                connection.requestMethod = "GET"
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                connection.inputStream.use { stream ->
                    val json = JSONObject(stream.bufferedReader().readText())
                    val tag = json.optString("tag_name")
                    if (tag.isBlank()) return@runCatching null
                    val version = tag.removePrefix("v").trim()
                    val notes = json.optString("body").trim()
                    val htmlUrl = json.optString("html_url").takeIf { it.isNotBlank() } ?: REPO_URL
                    var apkUrl: String? = null
                    val assets = json.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.optJSONObject(i) ?: continue
                            if (asset.optString("name").endsWith(".apk")) {
                                apkUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                                break
                            }
                        }
                    }
                    LatestRelease(tag, version, notes, htmlUrl, apkUrl)
                }
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    /** Compares dotted version strings; true when [latest] is strictly newer. */
    fun isNewer(latest: String, current: String): Boolean {
        val l = latest.split('.').mapNotNull { it.trim().toIntOrNull() }
        val c = current.split('.').mapNotNull { it.trim().toIntOrNull() }
        val n = maxOf(l.size, c.size)
        for (i in 0 until n) {
            val lv = l.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (lv != cv) return lv > cv
        }
        return false
    }

    /** True when the automatic check may run today (never run today yet). */
    fun shouldCheckToday(context: Context): Boolean {
        val today = LocalDate.now().toEpochDay()
        return prefs(context).getLong(KEY_LAST_CHECK_DAY, -1L) != today
    }

    fun markCheckedToday(context: Context) {
        prefs(context).edit().putLong(KEY_LAST_CHECK_DAY, LocalDate.now().toEpochDay()).apply()
    }

    fun isSkipped(context: Context, version: String): Boolean =
        prefs(context).getString(KEY_SKIPPED, null) == version

    fun skipVersion(context: Context, version: String) {
        prefs(context).edit().putString(KEY_SKIPPED, version).apply()
    }

    /** Debug helper: clears throttle + skip so the popup can be re-triggered. */
    fun resetForDebug(context: Context) {
        prefs(context).edit().clear().apply()
    }
}