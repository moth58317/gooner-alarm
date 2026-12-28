package com.gooner.alarm.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Sleep tab preferences: which sound plays while tracking. Either one of the
 * built-in ambience enums or an imported audio file (the file wins). Observable
 * so the Sleep screen updates instantly.
 */
object SleepStore {
    /** Built-in ambience sounds synthesised at runtime by AmbiencePlayer. */
    enum class Ambience { SILENT, WHITE, PINK, RAIN, OCEAN, FAN }

    private const val PREFS_NAME = "alarm_sleep"
    private const val KEY_AMBIENCE = "ambience"
    private const val KEY_AMBIENCE_VOLUME = "ambience_volume"
    private const val KEY_CUSTOM_NAME = "custom_name"
    private const val KEY_CUSTOM_PATH = "custom_path"
    private const val KEY_FIRST_RUN_DONE = "first_run_done"
    private const val MAX_AUDIO_BYTES = 50L * 1024L * 1024L

    val ambience = mutableStateOf(Ambience.SILENT)
    /** Imported file played instead of the built-in sound when it still exists. */
    val customPath = mutableStateOf<String?>(null)
    val customName = mutableStateOf<String?>(null)
    val ambienceVolume = mutableStateOf(60)
    /** True once the "plug in your phone" first-run dialog has been shown. */
    val firstRunDone = mutableStateOf(false)

    private var prefs: SharedPreferences? = null
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val shared = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = shared
        ambience.value = shared.getString(KEY_AMBIENCE, null)
            ?.let { name -> runCatching { Ambience.valueOf(name) }.getOrNull() }
            ?: Ambience.SILENT
        val path = shared.getString(KEY_CUSTOM_PATH, null)
        customPath.value = path?.takeIf { it.isNotBlank() && File(it).exists() }
        customName.value = shared.getString(KEY_CUSTOM_NAME, null)
        ambienceVolume.value = shared.getInt(KEY_AMBIENCE_VOLUME, 60).coerceIn(0, 100)
        firstRunDone.value = shared.getBoolean(KEY_FIRST_RUN_DONE, false)
    }

    /** Selecting a built-in sound clears the imported file. */
    fun setAmbience(context: Context, value: Ambience) {
        ambience.value = value
        customPath.value = null
        customName.value = null
        prefs?.edit()
            ?.putString(KEY_AMBIENCE, value.name)
            ?.remove(KEY_CUSTOM_PATH)
            ?.remove(KEY_CUSTOM_NAME)
            ?.apply()
    }

    fun setCustom(context: Context, absolutePath: String, displayName: String) {
        customPath.value = absolutePath
        customName.value = displayName
        prefs?.edit()
            ?.putString(KEY_CUSTOM_PATH, absolutePath)
            ?.putString(KEY_CUSTOM_NAME, displayName)
            ?.apply()
    }

    fun setAmbienceVolume(context: Context, value: Int) {
        ambienceVolume.value = value.coerceIn(0, 100)
        prefs?.edit()?.putInt(KEY_AMBIENCE_VOLUME, ambienceVolume.value)?.apply()
    }

    /** Path of the imported file to play, or null to use the built-in enum. */
    fun activeCustomFile(): String? = customPath.value?.takeIf { File(it).exists() }

    fun markFirstRunDone(context: Context) {
        firstRunDone.value = true
        prefs?.edit()?.putBoolean(KEY_FIRST_RUN_DONE, true)?.apply()
    }

    /**
     * Copies a user-picked audio file into app-private storage. Returns the
     * absolute path paired with the display name to store alongside it, or null
     * when the pick failed.
     */
    suspend fun importAudio(context: Context, uri: Uri): Pair<String, String>? = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val dir = File(appContext.filesDir, "ambience").apply { mkdirs() }
        val resolver = appContext.contentResolver
        val mime = runCatching { resolver.getType(uri) }.getOrNull().orEmpty()
        val ext = if (mime.startsWith("audio/")) mime.substringAfter('/', "mp3").lowercase() else "mp3"
        val target = File(dir, "${UUID.randomUUID()}.$ext")
        try {
            val input = resolver.openInputStream(uri) ?: return@withContext null
            input.use { source ->
                target.outputStream().use { sink ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = source.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_AUDIO_BYTES) throw java.io.IOException("Audio file too large (limit 50 MB)")
                        sink.write(buffer, 0, read)
                    }
                }
            }
            if (target.length() == 0L) throw java.io.IOException("The selected file is empty")
            val displayName = resolveDisplayName(appContext, uri) ?: target.name
            target.absolutePath to displayName
        } catch (e: Exception) {
            target.delete()
            null
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
        }.getOrNull()
    }
}
