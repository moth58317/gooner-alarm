package com.gooner.alarm.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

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

/**
 * Color palettes. Lavender is the hand-tuned default; the others derive their
 * light/dark schemes and brand gradients from three seed hues (see Color.kt).
 */
enum class AlarmPalette(
    val title: String,
    val primarySeed: Color,
    val secondarySeed: Color,
    val tertiarySeed: Color
) {
    LAVENDER("Lavender", LightPrimary, LightSecondary, LightTertiary),
    MIDNIGHT_DUSK("Midnight Dusk", MidnightPrimary, MidnightSecondary, MidnightTertiary),
    NORD("Nord", NordPrimary, NordSecondary, NordTertiary),
    STRAWBERRY("Strawberry", StrawberryPrimary, StrawberrySecondary, StrawberryTertiary),
    FOREST("Forest", ForestPrimary, ForestSecondary, ForestTertiary),
    AMBER("Amber", AmberPrimary, AmberSecondary, AmberTertiary),
    OCEAN("Ocean", OceanPrimary, OceanSecondary, OceanTertiary),
    MONO("Mono", MonoPrimary, MonoSecondary, MonoTertiary);

    /** Light ColorScheme for this palette. */
    val lightScheme: ColorScheme by lazy {
        if (this == LAVENDER) AlarmLightColors else deriveLight(primarySeed, secondarySeed, tertiarySeed)
    }

    /** Dark ColorScheme for this palette. */
    val darkScheme: ColorScheme by lazy {
        if (this == LAVENDER) AlarmDarkColors else deriveDark(primarySeed, secondarySeed, tertiarySeed)
    }

    /** Dark scheme with true-black surfaces (pure-black dark mode). */
    val pureBlackScheme: ColorScheme by lazy {
        if (this == LAVENDER) {
            AlarmDarkColors.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceVariant = Color(0xFF1C1C1E),
                surfaceContainerLow = Color(0xFF0A0A0C),
                surfaceContainer = Color(0xFF121214),
                surfaceContainerHigh = Color(0xFF1A1A1D),
                surfaceContainerHighest = Color(0xFF222226)
            )
        } else {
            darkScheme.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceVariant = Color(0xFF1C1C1E),
                surfaceContainerLow = Color(0xFF0A0A0C),
                surfaceContainer = Color(0xFF121214),
                surfaceContainerHigh = Color(0xFF1A1A1D),
                surfaceContainerHighest = Color(0xFF222226)
            )
        }
    }

    /** Bright accent used on dark backgrounds (ring screen, QR scanner). */
    val accent: Color by lazy {
        if (this == LAVENDER) VioletAccent else blend(primarySeed, Color.White, 0.55f)
    }

    /** Glow gradient stops for the ring-screen backdrop (4 stops). */
    val ringGradient: List<Color> by lazy {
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
    }

    /** Gradient for the home hero card (3 stops). */
    val heroGradient: List<Color> by lazy {
        if (this == LAVENDER) {
            listOf(Color(0xFF1A1430), Color(0xFF231A3C), Color(0xFF3B2470))
        } else {
            listOf(
                blend(primarySeed, Color.Black, 0.88f),
                blend(primarySeed, Color.Black, 0.72f),
                blend(primarySeed, Color.Black, 0.45f)
            )
        }
    }

    /** Gradient for saturated accent cards (editor fixed-time card). */
    val cardGradient: List<Color> by lazy {
        if (this == LAVENDER) {
            listOf(Color(0xFF7C53E8), Color(0xFF5B2FD0))
        } else {
            listOf(blend(primarySeed, Color.White, 0.25f), blend(primarySeed, Color.Black, 0.25f))
        }
    }

    /** Gradient for saturated buttons on dark backgrounds (ring screen). */
    val buttonGradient: List<Color> by lazy {
        if (this == LAVENDER) {
            listOf(Color(0xFF8B5CF6), Color(0xFF6D28D9))
        } else {
            listOf(blend(primarySeed, Color.White, 0.05f), blend(primarySeed, Color.Black, 0.25f))
        }
    }
}

/** Linear blend between two colors; amount 0 returns [a], 1 returns [b]. */
private fun blend(a: Color, b: Color, amount: Float): Color = Color(
    a.red + (b.red - a.red) * amount,
    a.green + (b.green - a.green) * amount,
    a.blue + (b.blue - a.blue) * amount
)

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

private val AlarmTypography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.copy(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Light,
            fontSize = 60.sp,
            lineHeight = 64.sp,
            letterSpacing = (-1.5).sp
        ),
        headlineLarge = base.headlineLarge.copy(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 32.sp,
            lineHeight = 38.sp
        ),
        headlineMedium = base.headlineMedium.copy(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 26.sp,
            lineHeight = 32.sp
        ),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold)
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

    val palette = mutableStateOf(AlarmPalette.LAVENDER)
    val mode = mutableStateOf(ThemeMode.SYSTEM)
    val pureBlack = mutableStateOf(false)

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
    MaterialTheme(
        colorScheme = scheme,
        typography = AlarmTypography,
        content = content
    )
}
