package com.gooner.alarm.ui.theme

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Wallpaper + background-effect preferences, stored in SharedPreferences and
 * observable via Compose state so the whole UI updates instantly (ThemeStore
 * pattern).
 *
 * The wallpaper is an absolute path to a copy inside app-private storage
 * ("", if none). Imports copy the picked file so it survives reboots and lost grants.
 */
object WallpaperStore {
    private const val PREFS_NAME = "alarm_wallpaper"
    private const val KEY_WALLPAPER = "wallpaper"
    private const val KEY_RING_WALLPAPER = "ring_wallpaper"
    private const val KEY_BLUR = "wallpaper_blur"
    private const val KEY_BRIGHTNESS = "wallpaper_brightness"
    private const val KEY_EFFECT = "background_effect"
    private const val KEY_EFFECT_SPEED = "background_effect_speed"
    private const val KEY_CROP_TOP = "wallpaper_crop_top"
    private const val KEY_CROP_BOTTOM = "wallpaper_crop_bottom"

    val wallpaper = mutableStateOf("")
    val ringWallpaperEnabled = mutableStateOf(true)
    val blur = mutableStateOf(0f)
    val brightness = mutableStateOf(1f)
    val effect = mutableStateOf(BackgroundEffect.NONE)
    /** Background-effect animation speed multiplier. 0.5f = half speed, 2f = double. */
    val effectSpeed = mutableStateOf(1f)
    /** Vertical crop of the wallpaper: 0..0.5 fraction cut from the top edge. */
    val cropTop = mutableStateOf(0f)
    /** Vertical crop of the wallpaper: 0..0.5 fraction cut from the bottom edge. */
    val cropBottom = mutableStateOf(0f)

    private var prefs: SharedPreferences? = null
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val shared = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = shared
        wallpaper.value = shared.getString(KEY_WALLPAPER, "") ?: ""
        ringWallpaperEnabled.value = shared.getBoolean(KEY_RING_WALLPAPER, true)
        blur.value = shared.getFloat(KEY_BLUR, 0f)
        brightness.value = shared.getFloat(KEY_BRIGHTNESS, 1f).coerceIn(0.05f, 1f)
        effect.value = BackgroundEffect.fromName(shared.getString(KEY_EFFECT, "") ?: "")
        effectSpeed.value = shared.getFloat(KEY_EFFECT_SPEED, 1f).coerceIn(0.5f, 2f)
        cropTop.value = shared.getFloat(KEY_CROP_TOP, 0f).coerceIn(0f, 0.5f)
        cropBottom.value = shared.getFloat(KEY_CROP_BOTTOM, 0f).coerceIn(0f, 0.5f)
    }

    fun setWallpaper(context: Context, value: String) {
        wallpaper.value = value
        prefs?.edit()?.putString(KEY_WALLPAPER, value)?.apply()
    }

    fun setRingWallpaperEnabled(context: Context, enabled: Boolean) {
        ringWallpaperEnabled.value = enabled
        prefs?.edit()?.putBoolean(KEY_RING_WALLPAPER, enabled)?.apply()
    }

    fun setBlur(context: Context, value: Float) {
        blur.value = value
        prefs?.edit()?.putFloat(KEY_BLUR, value)?.apply()
    }

    fun setBrightness(context: Context, value: Float) {
        val coerced = value.coerceIn(0.05f, 1f)
        brightness.value = coerced
        prefs?.edit()?.putFloat(KEY_BRIGHTNESS, coerced)?.apply()
    }

    fun setEffect(context: Context, effect: BackgroundEffect) {
        this.effect.value = effect
        prefs?.edit()?.putString(KEY_EFFECT, effect.name)?.apply()
    }

    fun setEffectSpeed(context: Context, value: Float) {
        val coerced = value.coerceIn(0.5f, 2f)
        effectSpeed.value = coerced
        prefs?.edit()?.putFloat(KEY_EFFECT_SPEED, coerced)?.apply()
    }

    fun setCrop(context: Context, top: Float, bottom: Float) {
        val t = top.coerceIn(0f, 0.5f)
        val b = bottom.coerceIn(0f, 0.5f)
        cropTop.value = t
        cropBottom.value = b
        prefs?.edit()?.putFloat(KEY_CROP_TOP, t)?.putFloat(KEY_CROP_BOTTOM, b)?.apply()
    }

    /** Copies a user-picked image into app-private storage; returns the absolute path. */
    suspend fun import(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val dir = File(appContext.filesDir, "wallpapers").apply { mkdirs() }
        val resolver = appContext.contentResolver
        val mime = runCatching { resolver.getType(uri) }.getOrNull().orEmpty()
        val ext = when {
            mime.startsWith("image/") -> mime.substringAfter('/', "jpg").lowercase()
            else -> "jpg"
        }
        val target = File(dir, "${UUID.randomUUID()}.$ext")
        try {
            val input = resolver.openInputStream(uri) ?: throw IOException("Could not open the selected image")
            input.use { source ->
                target.outputStream().use { sink ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = source.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_BYTES) throw IOException("That image is too large (limit 20 MB)")
                        sink.write(buffer, 0, read)
                    }
                }
            }
            if (target.length() == 0L) throw IOException("The selected image is empty")
            target.absolutePath
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }

    /** Imports an image already on local storage (from the built-in file browser). */
    suspend fun importFile(context: Context, path: String): String =
        import(context, Uri.fromFile(java.io.File(path)))

    const val MAX_BYTES = 20L * 1024L * 1024L
}

/** Animated overlay effects drawn under all widgets (default: none). */
enum class BackgroundEffect(val label: String) {
    NONE("Off"),
    SNOW("Snow"),
    PARTICLES("Particles"),
    RAIN("Rain"),
    SAKURA("Sakura"),
    STAR_FIELD("Star field"),
    GALAXY("Galaxy"),
    FIREWORKS("Fireworks");

    companion object {
        fun fromName(name: String): BackgroundEffect =
            entries.firstOrNull { it.name == name } ?: NONE
    }
}
