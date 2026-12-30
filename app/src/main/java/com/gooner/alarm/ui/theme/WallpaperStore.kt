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
    private const val KEY_CROP_LEFT = "wallpaper_crop_left"
    private const val KEY_CROP_TOP = "wallpaper_crop_top"
    private const val KEY_CROP_RIGHT = "wallpaper_crop_right"
    private const val KEY_CROP_BOTTOM = "wallpaper_crop_bottom"

    val wallpaper = mutableStateOf("")
    val ringWallpaperEnabled = mutableStateOf(true)
    val blur = mutableStateOf(0f)
    val brightness = mutableStateOf(1f)
    val effect = mutableStateOf(BackgroundEffect.NONE)
    /** Background-effect animation speed multiplier. 0.5f = half speed, 2f = double. */
    val effectSpeed = mutableStateOf(1f)
    /** Visible rectangle of the wallpaper, as fractions of the image (0..1). */
    val crop = mutableStateOf(CropRect.full())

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
        effectSpeed.value = shared.getFloat(KEY_EFFECT_SPEED, 1f).coerceIn(0.25f, 3f)
        // Crop migration: v1 builds stored two 0..0.5 fractions ("cut from
        // top"/"cut from bottom"); translate them into the new rectangle.
        if (shared.contains(KEY_CROP_LEFT)) {
            crop.value = CropRect(
                left = shared.getFloat(KEY_CROP_LEFT, 0f).coerceIn(0f, 1f),
                top = shared.getFloat(KEY_CROP_TOP, 0f).coerceIn(0f, 1f),
                right = shared.getFloat(KEY_CROP_RIGHT, 1f).coerceIn(0f, 1f),
                bottom = shared.getFloat(KEY_CROP_BOTTOM, 1f).coerceIn(0f, 1f)
            )
        } else {
            val oldTop = shared.getFloat(KEY_CROP_TOP, 0f).coerceIn(0f, 0.5f)
            val oldBottom = shared.getFloat(KEY_CROP_BOTTOM, 0f).coerceIn(0f, 0.5f)
            crop.value = CropRect(0f, oldTop, 1f, 1f - oldBottom)
        }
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
        val coerced = value.coerceIn(0.25f, 3f)
        effectSpeed.value = coerced
        prefs?.edit()?.putFloat(KEY_EFFECT_SPEED, coerced)?.apply()
    }

    fun setCrop(context: Context, rect: CropRect) {
        val r = rect.normalized()
        crop.value = r
        prefs?.edit()
            ?.putFloat(KEY_CROP_LEFT, r.left)
            ?.putFloat(KEY_CROP_TOP, r.top)
            ?.putFloat(KEY_CROP_RIGHT, r.right)
            ?.putFloat(KEY_CROP_BOTTOM, r.bottom)
            ?.apply()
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

    const val MAX_BYTES = 20L * 1024L * 1024L
}

/**
 * Visible rectangle of an image as fractions of its width/height. Used by the
 * wallpaper crop editor; the full rect means "no crop".
 */
data class CropRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    companion object {
        fun full() = CropRect(0f, 0f, 1f, 1f)
        private const val MIN_FRACTION = 0.1f
    }

    val widthFraction get() = (right - left).coerceAtLeast(MIN_FRACTION)
    val heightFraction get() = (bottom - top).coerceAtLeast(MIN_FRACTION)

    /** Keeps the rect inside 0..1 and at least a minimum visible size. */
    fun normalized(): CropRect {
        var l = left.coerceIn(0f, 1f)
        var r = right.coerceIn(0f, 1f)
        var t = top.coerceIn(0f, 1f)
        var b = bottom.coerceIn(0f, 1f)
        if (r - l < MIN_FRACTION) {
            val mid = (l + r) / 2f
            l = (mid - MIN_FRACTION / 2f).coerceIn(0f, 1f)
            r = (l + MIN_FRACTION).coerceIn(0f, 1f)
        }
        if (b - t < MIN_FRACTION) {
            val mid = (t + b) / 2f
            t = (mid - MIN_FRACTION / 2f).coerceIn(0f, 1f)
            b = (t + MIN_FRACTION).coerceIn(0f, 1f)
        }
        return CropRect(l, t, r, b)
    }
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
