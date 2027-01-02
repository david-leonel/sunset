package io.github.davidleonel.sunset.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.davidleonel.sunset.R
import io.github.davidleonel.sunset.data.AppTheme

/** True inside the Retro theme. Components that draw their own chrome check it to switch to pixel art. */
val LocalRetro = staticCompositionLocalOf { false }

/**
 * The "Animations" setting: false stops the motion that runs while nothing happens (the drifting
 * background, the swaying case in focus), to save battery. Motion in answer to the user stays.
 */
val LocalAnimations = staticCompositionLocalOf { true }

/**
 * True while the cold-start curtain still covers the screen (see BootCurtain in SunsetRoot), so
 * what should be seen (the Home view's entrance, its banners) waits for it.
 */
val LocalCurtainUp = compositionLocalOf { false }

/** Whether the app looks dark: the Retro theme never does (it is butter yellow), the Modern one follows the system. */
@Composable
fun darkLook(): Boolean = !LocalRetro.current && isSystemInDarkTheme()

/**
 * Modern is plain Material 3: on Android 12+ the colours come from the wallpaper (Material You), on
 * older versions the standard Material baseline palette is used, with no custom shapes or fonts.
 * Retro swaps in a fixed palette, pixel fonts and pixel-step corners (see [RetroTheme]).
 */
@Composable
fun SunsetTheme(theme: AppTheme = AppTheme.MODERN, content: @Composable () -> Unit) {
    if (theme == AppTheme.RETRO) {
        // One beat for every focus animation, so all of them move together, and one clock for the
        // idle motion (background, swaying case).
        val beat = rememberFocusBeat()
        val tick = rememberRetroTick(running = LocalAnimations.current)
        MaterialTheme(colorScheme = RetroTheme.colors, typography = RetroTheme.typography, shapes = RetroTheme.shapes) {
            CompositionLocalProvider(
                LocalRetro provides true,
                LocalFocusBeat provides beat,
                LocalRetroTick provides tick,
                content = content,
            )
        }
        return
    }
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    // Fonts, shapes and LocalRetro are set explicitly, so a Modern preview inside the Retro theme
    // (the theme page of the setup) doesn't inherit the pixel look.
    MaterialTheme(colorScheme = colorScheme, typography = Typography(), shapes = Shapes()) {
        CompositionLocalProvider(LocalRetro provides false, content = content)
    }
}

/**
 * The Retro theme: a warm 70s palette (butter yellow paper, tomato and marigold, mint, teal and a
 * deep teal), two pixel fonts and corners cut in square pixel steps. Contrast is kept soft: no black
 * outlines, translucent warm shadows, deep teal instead of black for text.
 */
object RetroTheme {
    // The palette. Every retro surface, shadow and text uses one of these.
    /** The page itself. */
    val Butter = Color(0xFFF7EAAA)
    /** Raised panels and buttons, like the pale cream strip of a 70s print. */
    val Paper = Color(0xFFFCF5D6)
    /** Placeholder covers, containers. */
    val Sand = Color(0xFFEEDC9A)
    /** Edges and the dark side of a bevel. */
    val Khaki = Color(0xFFD9C47C)
    /** Focus: the frame of the item the D-pad is on. */
    val Tomato = Color(0xFFEF6239)
    /** Selection: chosen buttons, title bars. */
    val Marigold = Color(0xFFF2A324)
    val Mint = Color(0xFF92D2AC)
    val Teal = Color(0xFF26A98F)
    /** Text and Material's own controls. */
    val Deep = Color(0xFF125B79)
    /** Secondary text. */
    val DeepSoft = Color(0xFF4B7884)
    /** Text on marigold, mint and teal, where deep teal would be too faint. */
    val Ink = Color(0xFF0B3A4E)
    /** Hard shadows: a translucent warm brown, so they darken whatever they fall on only a little. */
    val Shadow = Color(0x3D7A5A1E)

    val colors = lightColorScheme(
        primary = Deep,
        onPrimary = Paper,
        primaryContainer = Marigold,
        onPrimaryContainer = Ink,
        inversePrimary = Mint,
        secondary = Teal,
        onSecondary = Paper,
        secondaryContainer = Mint,
        onSecondaryContainer = Ink,
        tertiary = Tomato,
        onTertiary = Paper,
        tertiaryContainer = Marigold,
        onTertiaryContainer = Ink,
        background = Butter,
        onBackground = Deep,
        surface = Butter,
        onSurface = Deep,
        surfaceVariant = Sand,
        onSurfaceVariant = DeepSoft,
        // No tint: Material would wash every raised surface with teal.
        surfaceTint = Color.Transparent,
        inverseSurface = Deep,
        inverseOnSurface = Butter,
        error = Tomato,
        onError = Paper,
        errorContainer = Color(0xFFF9C3A8),
        onErrorContainer = Ink,
        outline = DeepSoft,
        outlineVariant = Khaki,
        scrim = Ink,
        surfaceBright = Paper,
        surfaceDim = Sand,
        surfaceContainerLowest = Color(0xFFFDF8E2),
        surfaceContainerLow = Paper,
        surfaceContainer = Color(0xFFF9EFC2),
        surfaceContainerHigh = Color(0xFFF2E3A6),
        surfaceContainerHighest = Sand,
    )

    /** Pixelify Sans: a readable pixel font with real weights, for everything people read. */
    val Pixelify = FontFamily(
        pixelify(FontWeight.Normal),
        pixelify(FontWeight.Medium),
        pixelify(FontWeight.SemiBold),
        pixelify(FontWeight.Bold),
    )

    /** Press Start 2P: the classic arcade font. Wide, so only for headings and short labels. */
    val PressStart = FontFamily(Font(R.font.press_start_2p))

    private fun pixelify(weight: FontWeight) =
        Font(R.font.pixelify_sans, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

    /** Press Start 2P at [size] sp, for short labels such as console names and button keys. */
    fun label(size: Int): TextStyle = arcade(size, size + 6)

    // Press Start 2P is drawn on an 8 pixel grid, so its sizes stay on multiples of 4sp to keep it sharp.
    private fun arcade(size: Int, line: Int) = TextStyle(fontFamily = PressStart, fontSize = size.sp, lineHeight = line.sp)
    private fun pixel(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
        TextStyle(fontFamily = Pixelify, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

    val typography = Typography(
        displayLarge = arcade(40, 52),
        displayMedium = arcade(32, 44),
        displaySmall = arcade(24, 36),
        headlineLarge = arcade(24, 36),
        headlineMedium = arcade(20, 32),
        headlineSmall = arcade(16, 28),
        titleLarge = arcade(16, 28),
        titleMedium = pixel(19, 26, FontWeight.SemiBold),
        titleSmall = pixel(16, 22, FontWeight.SemiBold),
        bodyLarge = pixel(17, 24),
        bodyMedium = pixel(15, 21),
        bodySmall = pixel(13, 18),
        labelLarge = pixel(15, 20, FontWeight.Medium),
        labelMedium = pixel(13, 18, FontWeight.Medium),
        labelSmall = pixel(12, 16, FontWeight.Medium),
    )

    val shapes = Shapes(
        extraSmall = PixelShape(2.dp, 1),
        small = PixelShape(2.dp, 1),
        medium = PixelShape(3.dp, 1),
        large = PixelShape(3.dp, 2),
        extraLarge = PixelShape(3.dp, 2),
    )
}
