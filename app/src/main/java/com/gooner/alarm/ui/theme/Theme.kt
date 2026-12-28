package com.gooner.alarm.ui.theme

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsControllerCompat
import com.gooner.alarm.R

val AlarmLightColors = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    error = LightError
)

val AlarmDarkColors = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    error = DarkError
)

/** Light/dark theme preference. SYSTEM follows the device night mode. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** App font preference. MAPLE_MONO is bundled (SIL OFL 1.1); others are system fonts. */
enum class AppFont(val title: String) {
    SYSTEM("System"),
    MAPLE_MONO("Maple Mono"),
    SERIF("Serif"),
    MONO("Mono")
}

/** Default seed color for the Custom palette (a friendly indigo). */
val DefaultCustomSeed = Color(0xFF6C5CE7)

/**
 * Color palettes. Lavender is the hand-tuned default; the others derive their
 * light/dark schemes and brand gradients from three seed colors (see Color.kt).
 * CUSTOM derives its seeds at runtime from the user-picked seed color stored
 * in ThemeStore, so its members are computed getters rather than cached values.
 */
enum class AlarmPalette(
    val title: String,
    private val seedA: Color,
    private val seedB: Color,
    private val seedC: Color
) {
    LAVENDER("Lavender", LightPrimary, LightSecondary, LightTertiary),
    MIDNIGHT_DUSK("Midnight Dusk", MidnightPrimary, MidnightSecondary, MidnightTertiary),
    NORD("Nord", NordPrimary, NordSecondary, NordTertiary),
    STRAWBERRY("Strawberry", StrawberryPrimary, StrawberrySecondary, StrawberryTertiary),
    FOREST("Forest", ForestPrimary, ForestSecondary, ForestTertiary),
    AMBER("Amber", AmberPrimary, AmberSecondary, AmberTertiary),
    OCEAN("Ocean", OceanPrimary, OceanSecondary, OceanTertiary),
    MONO("Mono", MonoPrimary, MonoSecondary, MonoTertiary),
    CUSTOM("Custom", DefaultCustomSeed, DefaultCustomSeed, DefaultCustomSeed);

    /** The three seed colors for this palette; CUSTOM reads the stored custom seed. */
    private fun seeds(): List<Color> =
        if (this == CUSTOM) customSeedSet(ThemeStore.customSeed.value)
        else listOf(seedA, seedB, seedC)

    /** Primary seed color (live custom seed for CUSTOM). */
    val primarySeed: Color get() = seeds()[0]

    /** Secondary seed color (muted variant of the custom seed for CUSTOM). */
    val secondarySeed: Color get() = seeds()[1]

    /** Tertiary seed color (hue +210° of the custom seed for CUSTOM). */
    val tertiarySeed: Color get() = seeds()[2]

    /** Light ColorScheme for this palette. */
    val lightScheme: ColorScheme get() {
        if (this == LAVENDER) return AlarmLightColors
        val (primary, secondary, tertiary) = seeds()
        return deriveLight(primary, secondary, tertiary)
    }

    /** Dark ColorScheme for this palette. */
    val darkScheme: ColorScheme get() {
        if (this == LAVENDER) return AlarmDarkColors
        val (primary, secondary, tertiary) = seeds()
        return deriveDark(primary, secondary, tertiary)
    }

    /** Dark scheme with true-black surfaces (pure-black dark mode). */
    val pureBlackScheme: ColorScheme get() {
        val base = if (this == LAVENDER) AlarmDarkColors else darkScheme
        return base.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceVariant = Color(0xFF1C1C1E),
            surfaceContainerLow = Color(0xFF0A0A0C),
            surfaceContainer = Color(0xFF121214),
            surfaceContainerHigh = Color(0xFF1A1A1D),
            surfaceContainerHighest = Color(0xFF222226)
        )
    }

    /** Bright accent used on dark backgrounds (ring screen, QR scanner). */
    val accent: Color get() =
        if (this == LAVENDER) VioletAccent else blend(primarySeed, Color.White, 0.55f)

    /** Glow gradient stops for the ring-screen backdrop (4 stops). */
    val ringGradient: List<Color> get() =
        if (this == LAVENDER) {
            listOf(Color(0xFF0E0B1D), Color(0xFF171129), Color(0xFF2A1A45), Color(0xFF3D2270))
        } else {
            listOf(
                blend(primarySeed, Color.Black, 0.92f),
                blend(primarySeed, Color.Black, 0.80f),
                blend(primarySeed, Color.Black, 0.65f),
                blend(primarySeed, Color.Black, 0.50f)
            )
        }

    /** Gradient for the home hero card (3 stops). */
    val heroGradient: List<Color> get() =
        if (this == LAVENDER) {
            listOf(Color(0xFF1A1430), Color(0xFF231A3C), Color(0xFF3B2470))
        } else {
            listOf(
                blend(primarySeed, Color.Black, 0.88f),
                blend(primarySeed, Color.Black, 0.72f),
                blend(primarySeed, Color.Black, 0.45f)
            )
        }

    /** Gradient for saturated accent cards (editor fixed-time card). */
    val cardGradient: List<Color> get() =
        if (this == LAVENDER) {
            listOf(Color(0xFF7C53E8), Color(0xFF5B2FD0))
        } else {
            listOf(blend(primarySeed, Color.White, 0.25f), blend(primarySeed, Color.Black, 0.25f))
        }

    /** Gradient for saturated buttons on dark backgrounds (ring screen). */
    val buttonGradient: List<Color> get() =
        if (this == LAVENDER) {
            listOf(Color(0xFF8B5CF6), Color(0xFF6D28D9))
        } else {
            listOf(blend(primarySeed, Color.White, 0.05f), blend(primarySeed, Color.Black, 0.25f))
        }
}

/** Linear blend between two colors; amount 0 returns [a], 1 returns [b]. */
private fun blend(a: Color, b: Color, amount: Float): Color = Color(
    a.red + (b.red - a.red) * amount,
    a.green + (b.green - a.green) * amount,
    a.blue + (b.blue - a.blue) * amount
)

/** Convert a color to HSL; returns [hue degrees 0-360, saturation 0-1, lightness 0-1]. */
fun colorToHsl(color: Color): FloatArray {
    val r = color.red
    val g = color.green
    val b = color.blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val l = (max + min) / 2f
    if (max == min) return floatArrayOf(0f, 0f, l)
    val d = max - min
    val s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
    val h = when (max) {
        r -> ((g - b) / d + if (g < b) 6f else 0f)
        g -> ((b - r) / d + 2f)
        else -> ((r - g) / d + 4f)
    } * 60f
    return floatArrayOf(h, s, l)
}

/** Build a color from HSL components (hue in degrees, saturation/lightness 0-1). */
fun hslColor(hue: Float, saturation: Float, lightness: Float): Color {
    val h = ((hue % 360f) + 360f) % 360f / 360f
    fun channel(p: Float, q: Float, tIn: Float): Float {
        var t = tIn
        if (t < 0f) t += 1f
        if (t > 1f) t -= 1f
        return when {
            t < 1f / 6f -> p + (q - p) * 6f * t
            t < 1f / 2f -> q
            t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
            else -> p
        }
    }
    val q = if (lightness < 0.5f) lightness * (1f + saturation) else lightness + saturation - lightness * saturation
    val p = 2f * lightness - q
    return Color(
        channel(p, q, h + 1f / 3f),
        channel(p, q, h),
        channel(p, q, h - 1f / 3f)
    )
}

/**
 * Three seed colors derived from one user-picked seed. The secondary keeps the
 * seed's hue with reduced saturation, so every derived role (secondaryContainer,
 * slider tracks, selected buttons) stays in the same color family as the custom
 * color instead of drifting to a rotated hue. Tertiary uses a +210° hue shift.
 */
fun customSeedSet(seed: Color): List<Color> {
    val hsl = colorToHsl(seed)
    return listOf(
        seed,
        hslColor(hsl[0], hsl[1] * 0.6f, hsl[2]),
        hslColor(hsl[0] + 210f, hsl[1], hsl[2])
    )
}

private fun deriveLight(primary: Color, secondary: Color, tertiary: Color): ColorScheme {
    val white = Color.White
    val black = Color.Black
    val background = blend(primary, white, 0.96f)
    return lightColorScheme(
        primary = primary,
        onPrimary = white,
        primaryContainer = blend(primary, white, 0.80f),
        onPrimaryContainer = blend(primary, black, 0.55f),
        secondary = secondary,
        onSecondary = white,
        secondaryContainer = blend(secondary, white, 0.80f),
        onSecondaryContainer = blend(secondary, black, 0.55f),
        tertiary = tertiary,
        onTertiary = white,
        tertiaryContainer = blend(tertiary, white, 0.80f),
        onTertiaryContainer = blend(tertiary, black, 0.55f),
        background = background,
        onBackground = blend(primary, black, 0.85f),
        surface = background,
        onSurface = blend(primary, black, 0.85f),
        surfaceVariant = blend(primary, white, 0.87f),
        onSurfaceVariant = blend(primary, black, 0.40f),
        outline = blend(primary, black, 0.30f),
        outlineVariant = blend(primary, white, 0.75f),
        surfaceContainerLow = blend(background, black, 0.03f),
        surfaceContainer = blend(background, black, 0.06f),
        surfaceContainerHigh = blend(background, black, 0.09f),
        surfaceContainerHighest = blend(background, black, 0.12f),
        error = LightError
    )
}

private fun deriveDark(primary: Color, secondary: Color, tertiary: Color): ColorScheme {
    val white = Color.White
    val black = Color.Black
    val background = blend(primary, black, 0.90f)
    return darkColorScheme(
        primary = blend(primary, white, 0.60f),
        onPrimary = blend(primary, black, 0.60f),
        primaryContainer = blend(primary, black, 0.55f),
        onPrimaryContainer = blend(primary, white, 0.85f),
        secondary = blend(secondary, white, 0.60f),
        onSecondary = blend(secondary, black, 0.60f),
        secondaryContainer = blend(secondary, black, 0.45f),
        onSecondaryContainer = blend(secondary, white, 0.85f),
        tertiary = blend(tertiary, white, 0.60f),
        onTertiary = blend(tertiary, black, 0.60f),
        tertiaryContainer = blend(tertiary, black, 0.45f),
        onTertiaryContainer = blend(tertiary, white, 0.85f),
        background = background,
        onBackground = blend(primary, white, 0.90f),
        surface = background,
        onSurface = blend(primary, white, 0.90f),
        surfaceVariant = blend(primary, black, 0.72f),
        onSurfaceVariant = blend(primary, white, 0.65f),
        outline = blend(primary, white, 0.45f),
        outlineVariant = blend(primary, black, 0.60f),
        surfaceContainerLow = blend(primary, black, 0.82f),
        surfaceContainer = blend(primary, black, 0.78f),
        surfaceContainerHigh = blend(primary, black, 0.74f),
        surfaceContainerHighest = blend(primary, black, 0.70f),
        error = DarkError
    )
}

/** Typography for the selected font family, applied to every style. */
private fun alarmTypography(fontFamily: FontFamily): Typography {
    val base = Typography()
    return base.copy(
        displayLarge = base.displayLarge.copy(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Light,
            fontSize = 60.sp,
            lineHeight = 64.sp,
            letterSpacing = (-1.5).sp
        ),
        displayMedium = base.displayMedium.copy(fontFamily = fontFamily),
        displaySmall = base.displaySmall.copy(fontFamily = fontFamily),
        headlineLarge = base.headlineLarge.copy(
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 32.sp,
            lineHeight = 38.sp
        ),
        headlineMedium = base.headlineMedium.copy(
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 26.sp,
            lineHeight = 32.sp
        ),
        headlineSmall = base.headlineSmall.copy(fontFamily = fontFamily),
        titleLarge = base.titleLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
        titleSmall = base.titleSmall.copy(fontFamily = fontFamily),
        bodyLarge = base.bodyLarge.copy(fontFamily = fontFamily),
        bodyMedium = base.bodyMedium.copy(fontFamily = fontFamily),
        bodySmall = base.bodySmall.copy(fontFamily = fontFamily),
        labelLarge = base.labelLarge.copy(fontFamily = fontFamily),
        labelMedium = base.labelMedium.copy(fontFamily = fontFamily),
        labelSmall = base.labelSmall.copy(fontFamily = fontFamily)
    )
}

/**
 * User theme preferences, persisted in SharedPreferences and observable via
 * Compose state so the whole UI updates instantly when changed.
 */
object ThemeStore {
    private const val PREFS_NAME = "alarm_theme"
    private const val KEY_PALETTE = "palette"
    private const val KEY_MODE = "mode"
    private const val KEY_PURE_BLACK = "pure_black"
    private const val KEY_CUSTOM_SEED = "custom_seed"
    private const val KEY_FONT = "font"
    private const val KEY_FORCE_12HOUR = "force_12_hour"

    val palette = mutableStateOf(AlarmPalette.LAVENDER)
    val mode = mutableStateOf(ThemeMode.SYSTEM)
    val pureBlack = mutableStateOf(false)
    val customSeed = mutableStateOf(DefaultCustomSeed)
    val font = mutableStateOf(AppFont.SYSTEM)
    val force12Hour = mutableStateOf(false)

    private var prefs: android.content.SharedPreferences? = null
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val shared = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = shared
        palette.value = shared.getString(KEY_PALETTE, null)
            ?.let { name -> runCatching { AlarmPalette.valueOf(name) }.getOrNull() }
            ?: AlarmPalette.LAVENDER
        mode.value = shared.getString(KEY_MODE, null)
            ?.let { name -> runCatching { ThemeMode.valueOf(name) }.getOrNull() }
            ?: ThemeMode.SYSTEM
        pureBlack.value = shared.getBoolean(KEY_PURE_BLACK, false)
        customSeed.value = Color(shared.getInt(KEY_CUSTOM_SEED, DefaultCustomSeed.toArgb()))
        font.value = shared.getString(KEY_FONT, null)
            ?.let { name -> runCatching { AppFont.valueOf(name) }.getOrNull() }
            ?: AppFont.SYSTEM
        force12Hour.value = shared.getBoolean(KEY_FORCE_12HOUR, false)
    }

    fun setPalette(context: Context, value: AlarmPalette) {
        palette.value = value
        prefs?.edit()?.putString(KEY_PALETTE, value.name)?.apply()
    }

    fun setMode(context: Context, value: ThemeMode) {
        mode.value = value
        prefs?.edit()?.putString(KEY_MODE, value.name)?.apply()
    }

    fun setPureBlack(context: Context, value: Boolean) {
        pureBlack.value = value
        prefs?.edit()?.putBoolean(KEY_PURE_BLACK, value)?.apply()
    }

    fun setCustomSeed(context: Context, value: Color) {
        customSeed.value = value
        prefs?.edit()?.putInt(KEY_CUSTOM_SEED, value.toArgb())?.apply()
    }

    fun setFont(context: Context, value: AppFont) {
        font.value = value
        prefs?.edit()?.putString(KEY_FONT, value.name)?.apply()
    }

    fun setForce12Hour(context: Context, value: Boolean) {
        force12Hour.value = value
        prefs?.edit()?.putBoolean(KEY_FORCE_12HOUR, value)?.apply()
    }
}

@Composable
fun AlarmTheme(
    systemDark: Boolean = isSystemInDarkTheme(),
    forceDark: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = ThemeStore.palette.value
    val mode = ThemeStore.mode.value
    val dark = when {
        forceDark -> true
        mode == ThemeMode.LIGHT -> false
        mode == ThemeMode.DARK -> true
        else -> systemDark
    }
    val scheme = when {
        dark && ThemeStore.pureBlack.value -> palette.pureBlackScheme
        dark -> palette.darkScheme
        else -> palette.lightScheme
    }
    val fontFamily = when (ThemeStore.font.value) {
        AppFont.MAPLE_MONO -> FontFamily(Font(R.font.maple_mono))
        AppFont.SERIF -> FontFamily.Serif
        AppFont.MONO -> FontFamily.Monospace
        AppFont.SYSTEM -> FontFamily.SansSerif
    }
    // The window background follows the OS night mode, which can contradict the
    // in-app theme (a light app over a dark system backdrop). Force it to the
    // resolved scheme background and keep it live, and match the status-bar
    // icon color to the same decision.
    val activity = LocalContext.current as? Activity
    DisposableEffect(activity, scheme.background, dark) {
        val window = activity?.window
        if (window != null) {
            window.decorView.setBackgroundColor(scheme.background.toArgb())
            WindowInsetsControllerCompat(window, window.decorView)
                .isAppearanceLightStatusBars = !dark
        }
        onDispose { }
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = alarmTypography(fontFamily),
        content = {
            // Screens use transparent scaffolds over the wallpaper layer, so the
            // default content color must be provided explicitly (otherwise
            // unstyled Text renders black over dark backgrounds).
            CompositionLocalProvider(
                LocalContentColor provides scheme.onBackground
            ) {
                content()
            }
        }
    )
}
