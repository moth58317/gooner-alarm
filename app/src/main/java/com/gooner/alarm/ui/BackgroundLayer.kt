package com.gooner.alarm.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import com.gooner.alarm.ui.theme.BackgroundEffect
import com.gooner.alarm.ui.theme.CropRect
import com.gooner.alarm.ui.theme.ThemeStore
import com.gooner.alarm.ui.theme.WallpaperStore
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/**
 * Shared background layer drawn under all widgets: the user's wallpaper
 * (with blur/brightness, a translucent scrim over it — white in light mode,
 * black in dark mode — fully inactive in pure-black mode) plus an optional
 * animated effect.
 */
@Composable
fun AppBackgroundLayer(dark: Boolean) {
    WallpaperLayer(dark = dark)
    EffectsLayer()
}

@Composable
fun WallpaperLayer(dark: Boolean) {
    val context = LocalContext.current
    val path = WallpaperStore.wallpaper.value
    val pureBlack = ThemeStore.pureBlack.value && dark
    if (path.isBlank() || pureBlack) return

    val crop = WallpaperStore.crop.value
    // Decode and crop inside remember: the cached value must be the final
    // display bitmap, never a recycled intermediate (recomposing after the
    // crop was recycled used to crash with "cannot use a recycled source").
    val bitmap = remember(path, crop) { decodeAndCrop(context, path, crop) } ?: return
    DisposableEffect(path, crop, bitmap) {
        onDispose { if (!bitmap.isRecycled) bitmap.recycle() }
    }
    // Blur is stored as a 0..1 fraction; convert to an actual pixel radius
    // (previously blur.dp.toPx() rounded to ~0 px, so the slider did nothing).
    val blurPx = WallpaperStore.blur.value * MAX_BLUR_PX
    val brightness = WallpaperStore.brightness.value
    // Light mode gets a translucent white scrim so widgets stay readable over
    // bright wallpapers; dark mode keeps its black dim.
    val scrim = if (dark) Color.Black.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.5f)

    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = brightness
                if (blurPx > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    renderEffect = BlurEffect(radiusX = blurPx, radiusY = blurPx)
                }
            }
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(color = scrim)
    }
}

private fun decodeScaled(context: android.content.Context, path: String): Bitmap? {
    return runCatching {
        val file = java.io.File(path)
        if (!file.exists()) return null
        val metrics = context.resources.displayMetrics
        val screenW = metrics.widthPixels.coerceAtLeast(1)
        val screenH = metrics.heightPixels.coerceAtLeast(1)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = false }
        var sample = 1
        while ((bounds.outWidth / (sample * 2)) >= screenW || (bounds.outHeight / (sample * 2)) >= screenH) {
            sample *= 2
        }
        options.inSampleSize = sample
        BitmapFactory.decodeFile(path, options)
    }.getOrNull()
}

/** Decodes the wallpaper at screen scale and applies the crop rectangle. */
private fun decodeAndCrop(context: android.content.Context, path: String, crop: CropRect): Bitmap? {
    val decoded = decodeScaled(context, path) ?: return null
    val cropW = (decoded.width * crop.widthFraction).toInt().coerceAtLeast(1)
    val cropH = (decoded.height * crop.heightFraction).toInt().coerceAtLeast(1)
    if (cropW < decoded.width || cropH < decoded.height) {
        val cropped = Bitmap.createBitmap(
            decoded,
            (decoded.width * crop.left).toInt(),
            (decoded.height * crop.top).toInt(),
            cropW,
            cropH
        )
        if (cropped != decoded) decoded.recycle()
        return cropped
    }
    return decoded
}

// ---------------------------------------------------------------------------
// Animated effects — drawn statelessly from a looping clock so they stay cheap
// and never allocate per frame beyond the draw calls themselves.
// ---------------------------------------------------------------------------

private const val LOOP_SECONDS = 30f
/** Blur fraction (0..1) maps to this many pixels of blur radius. */
private const val MAX_BLUR_PX = 48f

@Composable
fun EffectsLayer() {
    val effect = WallpaperStore.effect.value
    if (effect == BackgroundEffect.NONE) return
    val speed = WallpaperStore.effectSpeed.value

    val transition = rememberInfiniteTransition(label = "background-effect")
    val loop by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(((LOOP_SECONDS / speed) * 1000).toInt(), easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "loop"
    )
    val seconds = loop * LOOP_SECONDS

    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val onSurface = MaterialTheme.colorScheme.onSurface

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        when (effect) {
            BackgroundEffect.SNOW -> drawSnow(seconds, w, h, onSurface)
            BackgroundEffect.PARTICLES -> drawParticles(seconds, w, h, primary, tertiary)
            BackgroundEffect.RAIN -> drawRain(seconds, w, h, primary)
            BackgroundEffect.SAKURA -> drawSakura(seconds, w, h, tertiary)
            BackgroundEffect.STAR_FIELD -> drawStarField(seconds, w, h, onSurface)
            BackgroundEffect.GALAXY -> drawGalaxy(seconds, w, h, primary, tertiary)
            BackgroundEffect.FIREWORKS -> drawFireworks(seconds, w, h, primary, tertiary)
            BackgroundEffect.NONE -> Unit
        }
    }
}

private fun frac(x: Float): Float = x - floor(x)

private fun DrawScope.drawSnow(seconds: Float, w: Float, h: Float, color: Color) {
    val rng = Random(11)
    repeat(70) {
        val x0 = rng.nextFloat()
        val y0 = rng.nextFloat()
        val speed = 0.03f + rng.nextFloat() * 0.05f
        val swayAmp = 0.015f + rng.nextFloat() * 0.02f
        val swayFreq = 0.3f + rng.nextFloat() * 0.6f
        val phase = rng.nextFloat()
        val radius = 2f + rng.nextFloat() * 4f
        val x = (x0 + swayAmp * sin(2f * PI.toFloat() * (swayFreq * seconds + phase))) * w
        val y = frac(y0 + speed * seconds) * h
        drawCircle(color = color.copy(alpha = 0.35f + 0.35f * rng.nextFloat()), center = Offset(x, y), radius = radius)
    }
}

private fun DrawScope.drawParticles(seconds: Float, w: Float, h: Float, primary: Color, tertiary: Color) {
    val rng = Random(23)
    repeat(60) {
        val x0 = rng.nextFloat()
        val y0 = rng.nextFloat()
        val vx = (rng.nextFloat() - 0.5f) * 0.06f
        val vy = (rng.nextFloat() - 0.5f) * 0.06f
        val radius = 1.5f + rng.nextFloat() * 3.5f
        val phase = rng.nextFloat()
        val usePrimary = rng.nextBoolean()
        val x = frac(x0 + vx * seconds) * w
        val y = frac(y0 + vy * seconds) * h
        val alpha = 0.3f + 0.5f * (0.5f + 0.5f * sin(2f * PI.toFloat() * (seconds * 0.4f + phase)))
        val color = if (usePrimary) primary else tertiary
        drawCircle(color = color.copy(alpha = alpha), center = Offset(x, y), radius = radius)
    }
}

private fun DrawScope.drawRain(seconds: Float, w: Float, h: Float, color: Color) {
    val rng = Random(37)
    val streakLen = 0.05f * h
    val slant = 0.012f * w
    val strokeWidth = 1.5f
    repeat(60) {
        val x0 = rng.nextFloat()
        val y0 = rng.nextFloat()
        val speed = 0.5f + rng.nextFloat() * 0.45f
        val y = frac(y0 + speed * seconds) * h
        val x = x0 * w
        drawLine(
            color = color.copy(alpha = 0.35f),
            start = Offset(x, y - streakLen),
            end = Offset(x + slant, y),
            strokeWidth = strokeWidth
        )
    }
}

private fun DrawScope.drawSakura(seconds: Float, w: Float, h: Float, color: Color) {
    val rng = Random(53)
    repeat(45) {
        val x0 = rng.nextFloat()
        val y0 = rng.nextFloat()
        val speed = 0.025f + rng.nextFloat() * 0.035f
        val swayAmp = 0.03f + rng.nextFloat() * 0.03f
        val swayFreq = 0.25f + rng.nextFloat() * 0.4f
        val spinFreq = 0.4f + rng.nextFloat() * 0.6f
        val phase = rng.nextFloat()
        val petalW = 14f + rng.nextFloat() * 10f
        val petalH = petalW * 0.6f
        val x = (x0 + swayAmp * sin(2f * PI.toFloat() * (swayFreq * seconds + phase))) * w
        val y = frac(y0 + speed * seconds) * h
        val spin = 360f * (spinFreq * seconds + phase)
        rotate(spin, pivot = Offset(x, y)) {
            drawOval(
                color = color.copy(alpha = 0.55f),
                topLeft = Offset(x - petalW / 2f, y - petalH / 2f),
                size = androidx.compose.ui.geometry.Size(petalW, petalH)
            )
        }
    }
}

private fun DrawScope.drawStarField(seconds: Float, w: Float, h: Float, color: Color) {
    val rng = Random(71)
    repeat(90) {
        val x = rng.nextFloat() * w
        val y = rng.nextFloat() * h
        val radius = 1f + rng.nextFloat() * 2.5f
        val twinkleFreq = 0.3f + rng.nextFloat() * 0.9f
        val phase = rng.nextFloat()
        val alpha = 0.15f + 0.75f * (0.5f + 0.5f * sin(2f * PI.toFloat() * (twinkleFreq * seconds + phase)))
        drawCircle(color = color.copy(alpha = alpha), center = Offset(x, y), radius = radius)
    }
}

private fun DrawScope.drawGalaxy(seconds: Float, w: Float, h: Float, primary: Color, tertiary: Color) {
    val cx = w / 2f
    val cy = h * 0.45f
    val maxR = 0.46f * minOf(w, h)
    val rotation = seconds * 0.12f
    val rng = Random(97)
    // Three spiral arms of dots, denser and rotating slowly around the centre.
    repeat(280) {
        val arm = it % 3
        val t = (it / 3f) / 93f
        val baseAngle = t * 4.2f + arm * (2f * PI.toFloat() / 3f)
        val angle = baseAngle + rotation
        val jitterR = (rng.nextFloat() - 0.5f) * 0.08f * maxR
        val jitterA = (rng.nextFloat() - 0.5f) * 0.25f
        val r = maxR * (0.12f + 0.88f * t) + jitterR
        val x = cx + r * cos(angle + jitterA)
        val y = cy + r * sin(angle + jitterA) * 0.85f
        val radius = 1.6f + 3.4f * (1f - t) + rng.nextFloat() * 1.8f
        val color = if (t < 0.5f) primary else tertiary
        val alpha = 0.3f + 0.6f * (1f - t)
        drawCircle(color = color.copy(alpha = alpha), center = Offset(x, y), radius = radius)
    }
}

private fun DrawScope.drawFireworks(seconds: Float, w: Float, h: Float, primary: Color, tertiary: Color) {
    val rng = Random(131)
    val bursts = 5
    val period = LOOP_SECONDS / bursts
    repeat(bursts) {
        val cx = (0.15f + rng.nextFloat() * 0.7f) * w
        val cy = (0.12f + rng.nextFloat() * 0.5f) * h
        val burstR = (0.1f + rng.nextFloat() * 0.12f) * minOf(w, h)
        val usePrimary = rng.nextBoolean()
        val offset = rng.nextFloat() * period
        val p = frac((seconds + offset) / period)
        if (p > 0.7f) return@repeat
        val fade = 1f - p / 0.7f
        // Flash at the burst origin.
        if (p < 0.08f) {
            drawCircle(
                color = (if (usePrimary) primary else tertiary).copy(alpha = 0.6f * (1f - p / 0.08f)),
                center = Offset(cx, cy),
                radius = burstR * 0.25f
            )
        }
        val particles = 26
        repeat(particles) {
            val angle = 2f * PI.toFloat() * it / particles + rng.nextFloat() * 0.3f
            val reach = 0.6f + 0.4f * rng.nextFloat()
            // Ease-out: particles shoot outward fast, then drift slowly.
            val eased = 1f - (1f - p) * (1f - p)
            val dist = burstR * reach * eased
            val drop = 0.08f * h * p * p
            val x = cx + dist * cos(angle)
            val y = cy + dist * sin(angle) + drop
            val radius = (1.5f + 2f * rng.nextFloat()) * (0.4f + 0.6f * fade)
            drawCircle(
                color = (if (usePrimary) primary else tertiary).copy(alpha = 0.85f * fade),
                center = Offset(x, y),
                radius = radius
            )
        }
    }
}
