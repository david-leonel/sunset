package io.github.davidleonel.sunset.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import io.github.davidleonel.sunset.data.BackgroundPalette
import io.github.davidleonel.sunset.data.BackgroundStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val TWO_PI = (2 * PI).toFloat()

// ------------------------------------------------------------------ colours

/** The resolved colours of a palette: two base tones for the backdrop and accents for shapes and waves. */
class BackgroundColors(
    val base1: Color,
    val base2: Color,
    val accents: List<Color>,
    val accentAlpha: Float,
)

private class Preset(val base1: Long, val base2: Long, val accents: List<Long>)

private fun preset(base1: Long, base2: Long, vararg accents: Long) = Preset(base1, base2, accents.toList())

private val darkPresets = mapOf(
    BackgroundPalette.OCEAN to preset(0xFF06131F, 0xFF0B2A3D, 0xFF2196F3, 0xFF00BCD4, 0xFF4DD0E1),
    BackgroundPalette.SUNSET to preset(0xFF1F0B14, 0xFF3A1522, 0xFFFF7043, 0xFFFF4081, 0xFFFFB74D),
    BackgroundPalette.FOREST to preset(0xFF08150C, 0xFF123220, 0xFF43A047, 0xFF9CCC65, 0xFF26A69A),
    BackgroundPalette.LAVENDER to preset(0xFF120B1F, 0xFF271A45, 0xFF7E57C2, 0xFFBA68C8, 0xFF5C6BC0),
    BackgroundPalette.AMBER to preset(0xFF1A1205, 0xFF33240A, 0xFFFFB300, 0xFFFF8F00, 0xFFFFD54F),
    BackgroundPalette.GRAPHITE to preset(0xFF0E0E10, 0xFF1C1C20, 0xFF9E9E9E, 0xFF757575, 0xFFBDBDBD),
)

private val lightPresets = mapOf(
    BackgroundPalette.OCEAN to preset(0xFFEAF6FF, 0xFFD6EDFA, 0xFF64B5F6, 0xFF4DD0E1, 0xFF80DEEA),
    BackgroundPalette.SUNSET to preset(0xFFFFF3EC, 0xFFFFE0D0, 0xFFFF8A65, 0xFFF48FB1, 0xFFFFCC80),
    BackgroundPalette.FOREST to preset(0xFFF0F8EC, 0xFFDDEFD4, 0xFF81C784, 0xFFC5E1A5, 0xFF80CBC4),
    BackgroundPalette.LAVENDER to preset(0xFFF5F0FF, 0xFFE6DBFA, 0xFFB39DDB, 0xFFCE93D8, 0xFF9FA8DA),
    BackgroundPalette.AMBER to preset(0xFFFFF8E6, 0xFFFFEBB8, 0xFFFFCA28, 0xFFFFB74D, 0xFFFFE082),
    BackgroundPalette.GRAPHITE to preset(0xFFF5F5F5, 0xFFE6E6E6, 0xFFBDBDBD, 0xFFE0E0E0, 0xFF9E9E9E),
)

/**
 * DEVICE in the Retro theme, from a 70s print: butter yellow paper, mint, teal and deep teal waves,
 * marigold and tomato for the warm touches (windows, hearts).
 */
private val retroColors = BackgroundColors(
    base1 = Color(0xFFF9EEB6),
    base2 = Color(0xFFF3DF98),
    accents = listOf(RetroTheme.Teal, RetroTheme.Mint, RetroTheme.Deep, RetroTheme.Marigold, RetroTheme.Tomato),
    accentAlpha = 0.34f,
)

/**
 * Presets have a dark and a light version; DEVICE is built from the current Material You colours,
 * or is the Retro theme's own palette when [retro] is on.
 */
fun backgroundColors(palette: BackgroundPalette, scheme: ColorScheme, dark: Boolean, retro: Boolean = false): BackgroundColors {
    if (retro && palette == BackgroundPalette.DEVICE) return retroColors
    val preset = (if (dark) darkPresets else lightPresets)[palette]
        ?: return BackgroundColors(
            base1 = scheme.surface,
            base2 = scheme.surfaceContainer,
            accents = listOf(scheme.primary, scheme.tertiary, scheme.secondary),
            accentAlpha = if (dark) 0.30f else 0.32f,
        )
    return BackgroundColors(
        base1 = Color(preset.base1),
        base2 = Color(preset.base2),
        accents = preset.accents.map { Color(it) },
        accentAlpha = if (dark) 0.32f else 0.50f,
    )
}

/**
 * The colour a palette uses for highlights (the selection outline, the dock tint). DEVICE is the
 * Material You primary colour. The presets are pastel in light mode, so they are darkened a little
 * to stay visible against light surfaces.
 */
fun paletteAccent(palette: BackgroundPalette, scheme: ColorScheme, dark: Boolean, retro: Boolean = false): Color {
    if (retro && palette == BackgroundPalette.DEVICE) return RetroTheme.Tomato
    val first = backgroundColors(palette, scheme, dark).accents.first()
    return if (palette == BackgroundPalette.DEVICE || dark) first else lerp(first, Color.Black, 0.3f)
}

/** A background style's name as the current theme draws it. */
fun BackgroundStyle.title(retro: Boolean): String = if (!retro) label else when (this) {
    BackgroundStyle.NONE -> "None"
    BackgroundStyle.GRADIENT -> "Dithered sky"
    BackgroundStyle.SHAPES -> "Pixel desktop"
    BackgroundStyle.WAVES -> "Pixel sunset"
    BackgroundStyle.ARTWORK -> "Game artwork"
}

fun BackgroundStyle.description(retro: Boolean): String = when (this) {
    BackgroundStyle.NONE -> if (retro) "Plain butter yellow" else "Plain Material You surface"
    BackgroundStyle.GRADIENT -> if (retro) "A dusk sky in dithered color bands, static" else "Soft colour glow, static"
    BackgroundStyle.SHAPES -> if (retro) "Old-school windows drifting past twinkling sparkles" else "Slowly drifting Material shapes"
    BackgroundStyle.WAVES -> if (retro) "The sun setting over the sea: its rays turn and the water shimmers" else "Layered waves, like the PSP menu"
    BackgroundStyle.ARTWORK -> if (retro) "The selected game's artwork, pixelated and dimmed" else "The selected game's artwork, blurred and dimmed"
}

/** A palette's name; in the Retro theme DEVICE means the theme's own colours, not the wallpaper's. */
fun BackgroundPalette.title(retro: Boolean): String =
    if (retro && this == BackgroundPalette.DEVICE) "Theme colors" else label

// ------------------------------------------------------------------ composable

/**
 * Draws the chosen background. Everything is drawn with plain canvas calls (no blur), and the
 * animation only repeats a slow loop, so it is cheap enough for a handheld.
 */
@Composable
fun AppBackground(
    style: BackgroundStyle,
    palette: BackgroundPalette,
    animated: Boolean,
    modifier: Modifier = Modifier,
    /** For [BackgroundStyle.ARTWORK]: the image to show, and how much to blur and dim it. */
    artworkUri: String? = null,
    artBlur: Float = 0.6f,
    artDim: Float = 0.5f,
) {
    if (style == BackgroundStyle.NONE) return
    if (style == BackgroundStyle.ARTWORK) {
        ArtworkBackdrop(artworkUri, artBlur, artDim, modifier)
        return
    }
    val retro = LocalRetro.current
    val dark = darkLook()
    val scheme = MaterialTheme.colorScheme
    // Remembered, so the drawing's cache (the retro sky is computed once per size) survives recompositions.
    val colors = remember(palette, scheme, dark, retro) { backgroundColors(palette, scheme, dark, retro) }
    if (retro) {
        RetroBackdrop(style, colors, animated, modifier)
        return
    }
    val phase = rememberBackgroundPhase(animated && style != BackgroundStyle.GRADIENT)

    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(colors.base1, colors.base2)))
        when (style) {
            BackgroundStyle.GRADIENT -> drawGlows(colors)
            BackgroundStyle.SHAPES -> drawShapes(colors, phase.value)
            BackgroundStyle.WAVES -> drawWaves(colors, phase.value)
            BackgroundStyle.NONE, BackgroundStyle.ARTWORK -> Unit
        }
    }
}

/** 0..2π over 45 seconds, then it starts again seamlessly. A constant 0 when animation is off. */
@Composable
private fun rememberBackgroundPhase(animated: Boolean): State<Float> {
    if (!animated) return remember { mutableStateOf(0f) }
    val transition = rememberInfiniteTransition(label = "background")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = TWO_PI,
        animationSpec = infiniteRepeatable(tween(durationMillis = 45_000, easing = LinearEasing)),
        label = "phase",
    )
}

// ------------------------------------------------------------------ gradient

private fun DrawScope.drawGlows(colors: BackgroundColors) {
    val reach = max(size.width, size.height)
    val first = colors.accents[0].copy(alpha = colors.accentAlpha)
    val second = colors.accents[1 % colors.accents.size].copy(alpha = colors.accentAlpha)
    drawRect(Brush.radialGradient(listOf(first, Color.Transparent), center = Offset(size.width * 0.15f, size.height * 0.1f), radius = reach * 0.7f))
    drawRect(Brush.radialGradient(listOf(second, Color.Transparent), center = Offset(size.width * 0.9f, size.height * 0.95f), radius = reach * 0.65f))
}

// ------------------------------------------------------------------ waves

private class WaveLayer(
    val baseline: Float,
    val amplitude: Float,
    val cycles: Float,
    val speed: Int,
    val offset: Float,
    val color: Int,
    val strength: Float,
)

private val waveLayers = listOf(
    WaveLayer(baseline = 0.50f, amplitude = 0.05f, cycles = 0.9f, speed = 2, offset = 4.2f, color = 1, strength = 0.6f),
    WaveLayer(baseline = 0.62f, amplitude = 0.07f, cycles = 1.2f, speed = 1, offset = 0.0f, color = 0, strength = 1.0f),
    WaveLayer(baseline = 0.72f, amplitude = 0.06f, cycles = 1.6f, speed = -2, offset = 1.7f, color = 1, strength = 0.9f),
    WaveLayer(baseline = 0.82f, amplitude = 0.05f, cycles = 2.1f, speed = 3, offset = 3.1f, color = 2, strength = 0.8f),
)

/** Soft overlapping ribbons that drift sideways, in the spirit of the PSP's home menu. */
private fun DrawScope.drawWaves(colors: BackgroundColors, phase: Float) {
    val w = size.width
    val h = size.height
    val steps = 64
    for (layer in waveLayers) {
        val accent = colors.accents[layer.color % colors.accents.size]
        val line = Path()
        for (i in 0..steps) {
            val x = w * i / steps
            val y = h * (layer.baseline + layer.amplitude * sin(TWO_PI * layer.cycles * i / steps + phase * layer.speed + layer.offset))
            if (i == 0) line.moveTo(x, y) else line.lineTo(x, y)
        }
        val fill = Path().apply {
            addPath(line)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        val top = h * (layer.baseline - layer.amplitude)
        drawPath(
            fill,
            Brush.verticalGradient(
                colors = listOf(accent.copy(alpha = colors.accentAlpha * layer.strength), Color.Transparent),
                startY = top,
                endY = h,
            ),
        )
        drawPath(line, accent.copy(alpha = (colors.accentAlpha * 1.4f * layer.strength).coerceAtMost(0.8f)), style = Stroke(width = 2.dp.toPx()))
    }
}

// ------------------------------------------------------------------ floating shapes

private enum class ShapeKind { CIRCLE, SQUARE, PILL, COOKIE, FLOWER }

private class FloatingShape(
    val kind: ShapeKind,
    /** Number of bumps for COOKIE and FLOWER shapes. */
    val lobes: Int,
    /** How deep the bumps are (0 = circle). */
    val depth: Float,
    /** Centre as a fraction of the screen. */
    val x: Float,
    val y: Float,
    /** Diameter as a fraction of the screen's shorter side. */
    val size: Float,
    /** How far it drifts, as a fraction of the screen. */
    val driftX: Float,
    val driftY: Float,
    /** Whole numbers so every motion repeats exactly when the animation loops. */
    val kx: Int,
    val ky: Int,
    val spin: Int,
    val color: Int,
    val alpha: Float,
    val offset: Float,
)

private val floatingShapes = listOf(
    FloatingShape(ShapeKind.COOKIE, 9, 0.06f, 0.12f, 0.22f, 0.32f, 0.03f, 0.05f, 1, 2, 1, 0, 1.0f, 0.0f),
    FloatingShape(ShapeKind.FLOWER, 6, 0.18f, 0.88f, 0.30f, 0.26f, 0.04f, 0.04f, 2, 1, -1, 1, 0.9f, 1.4f),
    FloatingShape(ShapeKind.CIRCLE, 0, 0f, 0.70f, 0.88f, 0.36f, 0.05f, 0.03f, 1, 1, 0, 2, 0.8f, 2.6f),
    FloatingShape(ShapeKind.SQUARE, 0, 0f, 0.28f, 0.90f, 0.22f, 0.04f, 0.05f, 2, 2, 1, 1, 0.9f, 3.9f),
    FloatingShape(ShapeKind.PILL, 0, 0f, 0.52f, 0.10f, 0.24f, 0.05f, 0.03f, 1, 3, 1, 0, 0.7f, 5.1f),
    FloatingShape(ShapeKind.FLOWER, 5, 0.22f, 0.05f, 0.72f, 0.18f, 0.03f, 0.04f, 3, 1, 2, 2, 0.9f, 0.7f),
    FloatingShape(ShapeKind.COOKIE, 12, 0.05f, 0.94f, 0.68f, 0.16f, 0.03f, 0.05f, 1, 2, -1, 0, 0.8f, 2.1f),
)

/** One unit-radius outline per bumpy shape, built once and scaled when drawn. */
private val shapePaths: List<Path?> by lazy {
    floatingShapes.map { shape ->
        if (shape.kind == ShapeKind.COOKIE || shape.kind == ShapeKind.FLOWER) radialPath(shape.lobes, shape.depth) else null
    }
}

private fun radialPath(lobes: Int, depth: Float): Path {
    val path = Path()
    val steps = 120
    for (i in 0..steps) {
        val angle = TWO_PI * i / steps
        val radius = (1f + depth * cos(lobes * angle)) / (1f + depth)
        val x = radius * cos(angle)
        val y = radius * sin(angle)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

/** Rounded blobs in Material You style that float and slowly turn. */
private fun DrawScope.drawShapes(colors: BackgroundColors, phase: Float) {
    val w = size.width
    val h = size.height
    val unit = min(w, h)
    floatingShapes.forEachIndexed { index, shape ->
        val cx = (shape.x + shape.driftX * sin(phase * shape.kx + shape.offset)) * w
        val cy = (shape.y + shape.driftY * cos(phase * shape.ky + shape.offset * 1.3f)) * h
        val radius = shape.size * unit / 2f
        val degrees = phase * shape.spin * 180f / PI.toFloat()
        val color = colors.accents[shape.color % colors.accents.size].copy(alpha = colors.accentAlpha * shape.alpha)
        withTransform({
            translate(cx, cy)
            rotate(degrees, Offset.Zero)
        }) {
            when (shape.kind) {
                ShapeKind.CIRCLE -> drawCircle(color, radius, Offset.Zero)
                ShapeKind.SQUARE -> drawRoundRect(
                    color,
                    topLeft = Offset(-radius, -radius),
                    size = Size(radius * 2f, radius * 2f),
                    cornerRadius = CornerRadius(radius * 0.45f),
                )
                ShapeKind.PILL -> drawRoundRect(
                    color,
                    topLeft = Offset(-radius * 1.4f, -radius * 0.55f),
                    size = Size(radius * 2.8f, radius * 1.1f),
                    cornerRadius = CornerRadius(radius * 0.55f),
                )
                ShapeKind.COOKIE, ShapeKind.FLOWER -> withTransform({ scale(radius, radius, Offset.Zero) }) {
                    shapePaths[index]?.let { drawPath(it, color) }
                }
            }
        }
    }
}
