package com.gooner.alarm.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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

/** Blur fraction (0..1) maps to this many pixels of blur radius. */
private const val MAX_BLUR_PX = 48f

@Composable
fun EffectsLayer() {
    val effect = WallpaperStore.effect.value
    if (effect == BackgroundEffect.NONE) return

    // Continuous clock scaled by the speed setting. The speed is read every
    // frame, so dragging the slider changes the rate immediately and the
    // effects never reset back to their starting positions. The old looping
    // transition restarted on every speed change, which looked like nothing
    // happened at all.
    var seconds by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        var lastNanos = 0L
        // withFrameNanos is a one-shot suspend, so loop it to keep ticking.
        while (true) {
            withFrameNanos { frameTime ->
                if (lastNanos == 0L) lastNanos = frameTime
                val dtSeconds = (frameTime - lastNanos) / 1_000_000_000f
                lastNanos = frameTime
                seconds += dtSeconds * WallpaperStore.effectSpeed.value
            }
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val galaxyStars = remember { galaxyStarTable() }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        when (effect) {
            BackgroundEffect.SNOW -> drawSnow(seconds, w, h, onSurface)
            BackgroundEffect.PARTICLES -> drawParticles(seconds, w, h, primary, tertiary)
            BackgroundEffect.RAIN -> drawRain(seconds, w, h, primary)
            BackgroundEffect.SAKURA -> drawSakura(seconds, w, h)
            BackgroundEffect.STAR_FIELD -> drawStarField(seconds, w, h, onSurface)
            BackgroundEffect.GALAXY -> drawGalaxy(seconds, w, h, primary, tertiary, galaxyStars)
            BackgroundEffect.FIREWORKS -> drawFireworks(seconds, w, h, primary, tertiary)
            BackgroundEffect.NONE -> Unit
        }
    }
}

private fun frac(x: Float): Float = x - floor(x)

private fun DrawScope.drawSnow(seconds: Float, w: Float, h: Float, color: Color) {
    val rng = Random(11)
    // Fine dots give depth behind the crystals.
    repeat(60) {
        val x0 = rng.nextFloat()
        val y0 = rng.nextFloat()
        val speed = 0.03f + rng.nextFloat() * 0.05f
        val swayAmp = 0.015f + rng.nextFloat() * 0.02f
        val swayFreq = 0.3f + rng.nextFloat() * 0.6f
        val phase = rng.nextFloat()
        val radius = 1f + rng.nextFloat() * 2.5f
        val x = (x0 + swayAmp * sin(2f * PI.toFloat() * (swayFreq * seconds + phase))) * w
        val y = frac(y0 + speed * seconds) * h
        drawCircle(color = color.copy(alpha = 0.25f + 0.3f * rng.nextFloat()), center = Offset(x, y), radius = radius)
    }
    // Six-arm snowflake crystals, each with two small side branches.
    repeat(38) {
        val x0 = rng.nextFloat()
        val y0 = rng.nextFloat()
        val speed = 0.02f + rng.nextFloat() * 0.04f
        val swayAmp = 0.02f + rng.nextFloat() * 0.03f
        val swayFreq = 0.25f + rng.nextFloat() * 0.5f
        val spinFreq = 0.2f + rng.nextFloat() * 0.4f
        val phase = rng.nextFloat()
        val arm = 7f + rng.nextFloat() * 9f
        val alpha = 0.4f + 0.4f * rng.nextFloat()
        val x = (x0 + swayAmp * sin(2f * PI.toFloat() * (swayFreq * seconds + phase))) * w
        val y = frac(y0 + speed * seconds) * h
        val spin = 360f * (spinFreq * seconds + phase)
        rotate(spin, pivot = Offset(x, y)) {
            repeat(6) { armIndex ->
                val angle = 60f * armIndex * (PI.toFloat() / 180f)
                val dx = cos(angle)
                val dy = sin(angle)
                drawLine(
                    color = color.copy(alpha = alpha),
                    start = Offset(x, y),
                    end = Offset(x + arm * dx, y + arm * dy),
                    strokeWidth = 1.6f
                )
                // Two short branches at 60% along the arm.
                val bx = x + arm * 0.6f * dx
                val by = y + arm * 0.6f * dy
                val branch = arm * 0.28f
                val leftAngle = angle + 35f * (PI.toFloat() / 180f)
                val rightAngle = angle - 35f * (PI.toFloat() / 180f)
                drawLine(
                    color = color.copy(alpha = alpha * 0.8f),
                    start = Offset(bx, by),
                    end = Offset(bx + branch * cos(leftAngle), by + branch * sin(leftAngle)),
                    strokeWidth = 1.2f
                )
                drawLine(
                    color = color.copy(alpha = alpha * 0.8f),
                    start = Offset(bx, by),
                    end = Offset(bx + branch * cos(rightAngle), by + branch * sin(rightAngle)),
                    strokeWidth = 1.2f
                )
            }
        }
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

// Sakura petals are always pink, independent of the theme palette (the old
// version drew theme-coloured ovals, which looked green in some palettes).
private val SakuraPink = Color(0xFFF48FB1)
private val SakuraDeep = Color(0xFFEC407A)
private val SakuraLight = Color(0xFFF8BBD0)

/** A cherry-blossom petal: broad base, two lobes and a notch at the tip. */
private fun sakuraPetalPath(cx: Float, cy: Float, pw: Float, ph: Float): Path = Path().apply {
    moveTo(cx, cy - ph * 0.32f)
    cubicTo(cx - pw * 0.10f, cy - ph * 0.50f, cx - pw * 0.50f, cy - ph * 0.42f, cx - pw * 0.46f, cy - ph * 0.10f)
    cubicTo(cx - pw * 0.42f, cy + ph * 0.25f, cx - pw * 0.18f, cy + ph * 0.48f, cx, cy + ph * 0.50f)
    cubicTo(cx + pw * 0.18f, cy + ph * 0.48f, cx + pw * 0.42f, cy + ph * 0.25f, cx + pw * 0.46f, cy - ph * 0.10f)
    cubicTo(cx + pw * 0.50f, cy - ph * 0.42f, cx + pw * 0.10f, cy - ph * 0.50f, cx, cy - ph * 0.32f)
    close()
}

private fun DrawScope.drawSakura(seconds: Float, w: Float, h: Float) {
    val rng = Random(53)
    repeat(55) {
        val x0 = rng.nextFloat()
        val y0 = rng.nextFloat()
        val speed = 0.025f + rng.nextFloat() * 0.035f
        val swayAmp = 0.03f + rng.nextFloat() * 0.03f
        val swayFreq = 0.25f + rng.nextFloat() * 0.4f
        val spinFreq = 0.4f + rng.nextFloat() * 0.6f
        val phase = rng.nextFloat()
        val petalW = 16f + rng.nextFloat() * 12f
        val petalH = petalW * 0.75f
        val alpha = 0.5f + 0.3f * rng.nextFloat()
        val x = (x0 + swayAmp * sin(2f * PI.toFloat() * (swayFreq * seconds + phase))) * w
        val y = frac(y0 + speed * seconds) * h
        val spin = 360f * (spinFreq * seconds + phase)
        rotate(spin, pivot = Offset(x, y)) {
            val path = sakuraPetalPath(x, y, petalW, petalH)
            // Filled petal with a defined edge.
            drawPath(path = path, color = SakuraPink.copy(alpha = alpha))
            drawPath(path = path, color = SakuraDeep.copy(alpha = 0.3f * alpha), style = Stroke(width = 1.2f))
            // Central vein for texture.
            drawLine(
                color = SakuraDeep.copy(alpha = 0.25f * alpha),
                start = Offset(x, y + petalH * 0.4f),
                end = Offset(x, y - petalH * 0.2f),
                strokeWidth = 1f
            )
            // Soft highlight toward the base.
            drawOval(
                color = SakuraLight.copy(alpha = 0.35f * alpha),
                topLeft = Offset(x - petalW * 0.16f, y + petalH * 0.02f),
                size = Size(petalW * 0.32f, petalH * 0.4f)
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

/** One precomputed galaxy star, in polar coordinates around the centre. */
private data class GalaxyStar(
    val rFraction: Float,
    val angle0: Float,
    val radius: Float,
    val tintMix: Float,
    val alpha: Float,
    val twinkleFreq: Float,
    val phase: Float
)

/**
 * A dense star table built once: four spiral arms with density falling off
 * toward the rim, a bright core cluster, and scattered field stars. Precomputed
 * so no per-frame allocation happens while animating.
 */
private fun galaxyStarTable(): List<GalaxyStar> {
    val rng = Random(97)
    val stars = ArrayList<GalaxyStar>(1700)
    val arms = 4
    val armCount = 1100
    repeat(armCount) {
        val arm = it % arms
        val t = (it / arms.toFloat()) / (armCount / arms.toFloat())
        val angle0 = t * 5.0f + arm * (2f * PI.toFloat() / arms) + (rng.nextFloat() - 0.5f) * 0.3f
        val r = (0.10f + 0.90f * t + (rng.nextFloat() - 0.5f) * 0.06f).coerceIn(0.05f, 1.05f)
        val radius = 1.2f + 2.6f * rng.nextFloat()
        val tintMix = t
        val alpha = (0.35f + 0.55f * (1f - t) + 0.1f * rng.nextFloat()).coerceIn(0.1f, 0.95f)
        val twinkle = if (rng.nextFloat() < 0.25f) 0.3f + 0.7f * rng.nextFloat() else 0f
        stars += GalaxyStar(r, angle0, radius, tintMix, alpha, twinkle, rng.nextFloat())
    }
    // Bright core cluster.
    repeat(260) {
        val r = rng.nextFloat() * 0.14f
        val angle0 = rng.nextFloat() * 2f * PI.toFloat()
        val twinkle = if (rng.nextFloat() < 0.3f) 0.5f + rng.nextFloat() else 0f
        stars += GalaxyStar(r, angle0, 1.4f + 2.2f * rng.nextFloat(), 0.05f, 0.5f + 0.45f * rng.nextFloat(), twinkle, rng.nextFloat())
    }
    // Scattered field stars beyond the galaxy.
    repeat(300) {
        val r = 0.2f + rng.nextFloat() * 0.9f
        val angle0 = rng.nextFloat() * 2f * PI.toFloat()
        stars += GalaxyStar(r, angle0, 0.8f + 1.6f * rng.nextFloat(), 0.5f + 0.5f * rng.nextFloat(), 0.12f + 0.25f * rng.nextFloat(), 0f, rng.nextFloat())
    }
    return stars
}

/** Linear blend between two theme colours. */
private fun mixColor(a: Color, b: Color, t: Float): Color = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = 1f
)

private fun DrawScope.drawGalaxy(seconds: Float, w: Float, h: Float, primary: Color, tertiary: Color, stars: List<GalaxyStar>) {
    val cx = w / 2f
    val cy = h * 0.45f
    val maxR = 0.46f * minOf(w, h)
    val rotation = seconds * 0.10f

    // Nebula haze: soft radial blobs along the arms.
    repeat(6) { i ->
        val t = 0.2f + 0.15f * i
        val angle = t * 5.0f + (i % 4) * (2f * PI.toFloat() / 4f) + rotation
        val r = maxR * t
        val x = cx + r * cos(angle)
        val y = cy + r * sin(angle) * 0.85f
        val blobR = 0.16f * maxR
        val col = if (i % 2 == 0) primary else tertiary
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(col.copy(alpha = 0.10f), Color.Transparent),
                center = Offset(x, y),
                radius = blobR
            ),
            center = Offset(x, y),
            radius = blobR
        )
    }

    // Core glow: a wide halo plus a bright centre.
    val haloR = 0.20f * maxR
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(primary.copy(alpha = 0.55f), primary.copy(alpha = 0.18f), Color.Transparent),
            center = Offset(cx, cy),
            radius = haloR
        ),
        center = Offset(cx, cy),
        radius = haloR
    )
    val centreR = 0.07f * maxR
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.7f), Color.Transparent),
            center = Offset(cx, cy),
            radius = centreR
        ),
        center = Offset(cx, cy),
        radius = centreR
    )

    // Stars, rotating slowly around the centre.
    for (s in stars) {
        val angle = s.angle0 + rotation
        val r = s.rFraction * maxR
        val x = cx + r * cos(angle)
        val y = cy + r * sin(angle) * 0.85f
        val alpha = if (s.twinkleFreq > 0f) {
            s.alpha * (0.55f + 0.45f * sin(2f * PI.toFloat() * (s.twinkleFreq * seconds + s.phase)))
        } else {
            s.alpha
        }
        drawCircle(
            color = mixColor(primary, tertiary, s.tintMix).copy(alpha = alpha.coerceIn(0.05f, 1f)),
            center = Offset(x, y),
            radius = s.radius
        )
    }
}

/** Full burst cycle length for the fireworks effect, in seconds. */
private const val FIREWORKS_LOOP_SECONDS = 30f

private fun DrawScope.drawFireworks(seconds: Float, w: Float, h: Float, primary: Color, tertiary: Color) {
    val rng = Random(131)
    val bursts = 5
    val period = FIREWORKS_LOOP_SECONDS / bursts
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
