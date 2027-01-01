package io.github.davidleonel.sunset.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.davidleonel.sunset.data.BackgroundStyle
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** One loop of every retro animation, in seconds. Each motion repeats exactly within it. */
private const val RETRO_LOOP = 90f

/** Like an old console, the retro backgrounds change (and redraw) only this many times a second. */
private const val RETRO_FPS = 15f

/**
 * The Retro theme's version of the drawn backgrounds. Everything sits on a grid of big square
 * pixels: a sky in dithered colour bands (computed once per size, then drawn stretched without
 * smoothing), the moving parts on top, and a faint linen weave over it all, like printed paper.
 * The Waves style becomes a sunset over water here (see [SunsetScene]).
 */
@Composable
internal fun RetroBackdrop(style: BackgroundStyle, colors: BackgroundColors, animated: Boolean, modifier: Modifier = Modifier) {
    val time = rememberRetroTime(animated && (style == BackgroundStyle.SHAPES || style == BackgroundStyle.WAVES))
    Spacer(
        modifier.fillMaxSize().drawWithCache {
            val cell = 3.dp.toPx().roundToInt().coerceAtLeast(2)
            val cols = ceil(size.width / cell).toInt().coerceAtLeast(1)
            val rows = ceil(size.height / cell).toInt().coerceAtLeast(1)
            val dstSize = IntSize(cols * cell, rows * cell)
            val scene = if (style == BackgroundStyle.WAVES) SunsetScene(cols, rows, colors) else null
            val sky = if (scene == null) ditheredSky(cols, rows, colors) else null
            onDrawBehind {
                if (scene != null) {
                    drawImage(scene.render(time.value), dstSize = dstSize, filterQuality = FilterQuality.None)
                } else if (sky != null) {
                    drawImage(sky, dstSize = dstSize, filterQuality = FilterQuality.None)
                }
                if (style == BackgroundStyle.SHAPES) drawPixelDesktop(colors, time.value, PixelGrid(cell.toFloat(), cols, rows))
                // A linen weave over everything, like the printed paper of a 70s poster.
                drawRect(PaperTexture.brush)
            }
        },
    )
}

/** Seconds into the loop, stepping [RETRO_FPS] times a second. A constant 0 when animation is off. */
@Composable
private fun rememberRetroTime(animated: Boolean): State<Float> {
    if (!animated) return remember { mutableFloatStateOf(0f) }
    val transition = rememberInfiniteTransition(label = "retro")
    val raw = transition.animateFloat(
        initialValue = 0f,
        targetValue = RETRO_LOOP,
        animationSpec = infiniteRepeatable(tween(durationMillis = (RETRO_LOOP * 1000).toInt(), easing = LinearEasing)),
        label = "retroTime",
    )
    // Only a new step invalidates the drawing, so the background redraws 15 times a second, not 60.
    return remember(raw) { derivedStateOf { floor(raw.value * RETRO_FPS) / RETRO_FPS } }
}

private class PixelGrid(val cell: Float, val cols: Int, val rows: Int)

// ------------------------------------------------------------------ sky

/** The 4x4 Bayer matrix: the classic ordered dithering pattern. */
private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

/**
 * A dusk sky one pixel per cell: dark at the top, the second base colour in the middle and a glow of
 * the first accent near the bottom, in five flat colours with Bayer dithering between them.
 */
private fun ditheredSky(cols: Int, rows: Int, colors: BackgroundColors): ImageBitmap {
    val glow = colors.accents.first()
    val strength = (colors.accentAlpha * 1.3f).coerceAtMost(0.6f)
    val ramp = intArrayOf(
        colors.base1.toArgb(),
        lerp(colors.base1, colors.base2, 0.5f).toArgb(),
        colors.base2.toArgb(),
        lerp(colors.base2, glow, strength * 0.5f).toArgb(),
        lerp(colors.base2, glow, strength).toArgb(),
    )
    val last = ramp.lastIndex
    val pixels = IntArray(cols * rows)
    for (y in 0 until rows) {
        val t = y.toFloat() / (rows - 1).coerceAtLeast(1)
        val position = last * t.pow(1.4f)
        val band = floor(position).toInt().coerceIn(0, last)
        val fraction = position - band
        for (x in 0 until cols) {
            val threshold = (BAYER[(y and 3) * 4 + (x and 3)] + 0.5f) / 16f
            pixels[y * cols + x] = ramp[if (fraction > threshold && band < last) band + 1 else band]
        }
    }
    return Bitmap.createBitmap(pixels, cols, rows, Bitmap.Config.ARGB_8888).asImageBitmap()
}

// ------------------------------------------------------------------ waves

/** Picks one of [ramp]'s colours for a pixel at [position] (0 to ramp size - 1), dithering between neighbours. */
private fun dither(ramp: IntArray, position: Float, x: Int, y: Int): Int {
    val last = ramp.lastIndex
    val band = floor(position).toInt().coerceIn(0, last)
    val threshold = (BAYER[(y and 3) * 4 + (x and 3)] + 0.5f) / 16f
    return ramp[if (position - band > threshold && band < last) band + 1 else band]
}

private const val TAU = (2 * Math.PI).toFloat()

/** A glint of light on the water: it sways a little and comes and goes. */
private class Glint(val x: Int, val row: Int, val length: Int, val period: Float, val phase: Float, val color: Int)

/**
 * A pixel sunset over water, one pixel per cell in a small bitmap that is stretched to the screen
 * without smoothing. The sky, the sea and the sun's disc are drawn once; every step only adds what
 * moves: the sun's rays turning around it, its reflection swaying on the water and glints of light
 * coming and going. Drawn without anti-aliasing so every edge, even of the turning rays, is made of
 * whole pixels.
 *
 * Colours come from the palette: the sun from the warm accents (marigold and tomato in the Retro
 * palette), the sea from the cool ones (mint, teal, deep teal).
 */
private class SunsetScene(private val cols: Int, private val rows: Int, colors: BackgroundColors) {
    private val accents = colors.accents
    private val sunTop = accents[3 % accents.size]
    private val sunBottom = accents[4 % accents.size]
    private val horizon = (rows * 0.6f).roundToInt().coerceIn(2, (rows - 2).coerceAtLeast(2))
    private val sunR = (rows * 0.24f).coerceAtLeast(3f)
    private val sunX = cols / 2f
    // Two thirds of the sun are still above the sea.
    private val sunY = horizon - sunR * 0.35f

    /** The sea from the horizon down: mint, teal, then deep teal. */
    private val seaRamp = intArrayOf(
        lerp(colors.base2, accents[1 % accents.size], 0.75f).toArgb(),
        lerp(colors.base2, accents[0], 0.55f).toArgb(),
        lerp(colors.base2, accents[0], 0.75f).toArgb(),
        lerp(colors.base2, accents[2 % accents.size], 0.6f).toArgb(),
        lerp(colors.base2, accents[2 % accents.size], 0.75f).toArgb(),
    )

    private val paint = android.graphics.Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
    }
    private val still: Bitmap = paintStill(colors)
    private val disc: Bitmap = paintDisc(colors)
    // Two frames, used in turn, so the one on screen is never the one being drawn.
    private val frames = Array(2) { Bitmap.createBitmap(cols, rows, Bitmap.Config.ARGB_8888) }
    private val images = frames.map { it.asImageBitmap() }
    private var next = 0

    /** Fourteen rays around the sun's centre, each half as wide as the gap after it. */
    private val rays = android.graphics.Path().apply {
        val count = 14
        val reach = (cols + rows) * 1f
        for (i in 0 until count) {
            val a0 = TAU * i / count
            val a1 = a0 + TAU / count / 2f
            moveTo(sunX, sunY)
            lineTo(sunX + reach * kotlin.math.cos(a0), sunY + reach * sin(a0))
            lineTo(sunX + reach * kotlin.math.cos(a1), sunY + reach * sin(a1))
            close()
        }
    }
    private val rayColor = lerp(colors.base2, sunTop, 0.45f).copy(alpha = 0.32f).toArgb()

    private val glints: List<Glint> = run {
        var seed = 97531
        fun next(): Float {
            seed = seed * 1103515245 + 12345
            return ((seed ushr 8) and 0xFFFF) / 65535f
        }
        // Periods that divide the loop, so the water repeats seamlessly.
        val periods = floatArrayOf(3f, 4.5f, 5f, 6f)
        val sea = rows - horizon
        List((cols * sea / 220).coerceIn(6, 60)) { i ->
            val row = horizon + 2 + (next() * (sea - 3).coerceAtLeast(1)).toInt()
            val depth = (row - horizon).toFloat() / sea.coerceAtLeast(1)
            // Lighter than the water under it, fading with depth.
            val water = Color(seaRamp[(depth * seaRamp.lastIndex).roundToInt().coerceIn(0, seaRamp.lastIndex)])
            Glint(
                x = (next() * cols).toInt(),
                row = row,
                length = 2 + (next() * 6).toInt(),
                period = periods[i % periods.size],
                phase = next(),
                color = lerp(water, colors.base1, 0.55f - 0.25f * depth).toArgb(),
            )
        }
    }

    /** The sky (light at the top, warm near the horizon), the sea (mint to deep teal) and the horizon line. */
    private fun paintStill(colors: BackgroundColors): Bitmap {
        val sky = intArrayOf(
            colors.base1.toArgb(),
            lerp(colors.base1, colors.base2, 0.5f).toArgb(),
            colors.base2.toArgb(),
            lerp(colors.base2, sunTop, 0.22f).toArgb(),
            lerp(colors.base2, sunBottom, 0.3f).toArgb(),
        )
        val sea = seaRamp
        val pixels = IntArray(cols * rows)
        for (y in 0 until rows) {
            val inSky = y < horizon
            val t = if (inSky) y.toFloat() / horizon else (y - horizon).toFloat() / (rows - horizon).coerceAtLeast(1)
            val position = if (inSky) sky.lastIndex * t.pow(1.6f) else sea.lastIndex * t.pow(0.9f)
            for (x in 0 until cols) pixels[y * cols + x] = dither(if (inSky) sky else sea, position, x, y)
        }
        // A light line where the sea meets the sky.
        val line = lerp(colors.base1, sunTop, 0.25f).toArgb()
        for (x in 0 until cols) pixels[horizon * cols + x] = line
        return Bitmap.createBitmap(pixels, cols, rows, Bitmap.Config.ARGB_8888)
    }

    /**
     * The sun above the horizon: marigold at the top to tomato at the bottom, dithered, with the
     * classic gaps across its lower half that widen towards the sea, and a dithered glow around it.
     * Transparent everywhere else, so it can be laid over the turning rays.
     */
    private fun paintDisc(colors: BackgroundColors): Bitmap {
        val body = intArrayOf(
            lerp(colors.base1, sunTop, 0.9f).toArgb(),
            lerp(lerp(colors.base1, sunTop, 0.9f), lerp(colors.base1, sunBottom, 0.85f), 0.5f).toArgb(),
            lerp(colors.base1, sunBottom, 0.85f).toArgb(),
        )
        val glow = lerp(colors.base2, sunTop, 0.4f).toArgb()
        val top = sunY - sunR
        val visible = (horizon - top).coerceAtLeast(1f)
        val stripesFrom = top + visible * 0.5f
        val period = (visible * 0.13f).roundToInt().coerceAtLeast(3)
        val halo = (sunR * 0.12f).coerceAtLeast(2f)
        val pixels = IntArray(cols * rows)
        for (y in 0 until horizon) {
            for (x in 0 until cols) {
                val dx = x + 0.5f - sunX
                val dy = y + 0.5f - sunY
                val d = kotlin.math.sqrt(dx * dx + dy * dy)
                if (d <= sunR) {
                    if (y >= stripesFrom) {
                        val k = (y - stripesFrom).toInt()
                        val gap = (1 + k / period).coerceAtMost(period - 1)
                        if (k % period < gap) continue
                    }
                    pixels[y * cols + x] = dither(body, body.lastIndex * ((y - top) / visible), x, y)
                } else if (d <= sunR + halo) {
                    // Thinner towards the outside of the glow.
                    val threshold = (BAYER[(y and 3) * 4 + (x and 3)] + 0.5f) / 16f
                    if ((d - sunR) / halo < threshold) pixels[y * cols + x] = glow
                }
            }
        }
        return Bitmap.createBitmap(pixels, cols, rows, Bitmap.Config.ARGB_8888)
    }

    /** The picture at [time] seconds into the loop. */
    fun render(time: Float): ImageBitmap {
        val index = next
        next = 1 - next
        val canvas = android.graphics.Canvas(frames[index])
        canvas.drawBitmap(still, 0f, 0f, null)

        // The rays turn once every 45 seconds (twice per loop, so it repeats seamlessly).
        canvas.save()
        canvas.clipRect(0, 0, cols, horizon)
        canvas.rotate(720f * time / RETRO_LOOP, sunX, sunY)
        paint.color = rayColor
        canvas.drawPath(rays, paint)
        canvas.restore()
        // No paint: the rays' translucent colour must not carry over to the sun.
        canvas.drawBitmap(disc, 0f, 0f, null)

        // The sun's reflection: short streaks on every other row, narrower with depth, swaying.
        val reach = ((rows - horizon) * 0.8f).coerceAtLeast(1f)
        var row = horizon + 2
        while (row < rows && row - horizon < reach) {
            val depth = (row - horizon) / reach
            val sway = (1.6f * sin(TAU * time / 2.5f + row * 0.8f)).roundToInt()
            val breathe = 0.82f + 0.18f * sin(TAU * time / 3f + row * 1.7f)
            val half = (sunR * 0.85f * (1f - depth).pow(0.6f) * breathe).roundToInt()
            if (half > 0) {
                paint.color = lerp(sunTop, sunBottom, depth).copy(alpha = 0.8f - 0.5f * depth).toArgb()
                val left = (sunX - half).roundToInt() + sway
                canvas.drawRect(left.toFloat(), row.toFloat(), (left + 2 * half).toFloat(), row + 1f, paint)
            }
            row += 2
        }

        // Glints: each sways two pixels either way and shows three quarters of the time.
        for (glint in glints) {
            val cycle = (time / glint.period + glint.phase) % 1f
            if (cycle > 0.75f) continue
            val x = glint.x + (2f * sin(TAU * cycle)).roundToInt()
            paint.color = glint.color
            canvas.drawRect(x.toFloat(), glint.row.toFloat(), (x + glint.length).toFloat(), glint.row + 1f, paint)
        }
        return images[index]
    }
}

// ------------------------------------------------------------------ pixel desktop

private class Star(val x: Float, val y: Float, val period: Float, val offset: Float)

/** Fixed, evenly scattered positions (a small LCG with a fixed seed, so they never change). */
private val stars: List<Star> = run {
    var seed = 1234567
    fun next(): Float {
        seed = seed * 1103515245 + 12345
        return ((seed ushr 8) and 0xFFFF) / 65535f
    }
    // Periods that divide the loop, so the twinkling repeats seamlessly.
    val periods = floatArrayOf(2f, 3f, 4.5f, 5f, 6f)
    List(36) { Star(next(), next() * 0.92f, periods[it % periods.size], next()) }
}

private enum class WindowContent { LINES, LOADING, HEARTS, FOLDERS }

private class PixelWindow(
    /** Size in cells. */
    val w: Int,
    val h: Int,
    /** Top edge as a fraction of the screen height. */
    val y: Float,
    /** How many times it crosses the screen per loop: 2 is twice as fast (and drawn in front). */
    val laps: Int,
    /** Where in its crossing it starts, 0 to 1. */
    val start: Float,
    val accent: Int,
    val content: WindowContent,
)

private val desktopWindows = listOf(
    PixelWindow(30, 20, 0.04f, 1, 0.62f, 1, WindowContent.LINES),
    PixelWindow(52, 34, 0.12f, 1, 0.08f, 3, WindowContent.LINES),
    PixelWindow(40, 26, 0.60f, 1, 0.36f, 0, WindowContent.FOLDERS),
    PixelWindow(44, 30, 0.40f, 1, 0.86f, 4, WindowContent.LINES),
    PixelWindow(48, 22, 0.30f, 2, 0.55f, 0, WindowContent.LOADING),
    PixelWindow(34, 24, 0.74f, 2, 0.15f, 2, WindowContent.HEARTS),
)

/**
 * A desktop from an old OS: stars twinkling in a dithered sky and windows (title bar, buttons and a
 * little content each) drifting slowly from right to left, wrapping around.
 */
private fun DrawScope.drawPixelDesktop(colors: BackgroundColors, time: Float, grid: PixelGrid) {
    val c = grid.cell
    stars.forEachIndexed { index, star ->
        val x = (star.x * grid.cols).toInt() * c
        val y = (star.y * grid.rows).toInt() * c
        val stage = ((time / star.period + star.offset) % 1f)
        // Sparkles in the palette's own colours, faded into the paper so they stay calm.
        val color = lerp(colors.base2, colors.accents[index % colors.accents.size], 0.7f)
        when {
            stage < 0.10f -> plus(x, y, c, 2, color.copy(alpha = 0.85f))
            stage < 0.22f -> plus(x, y, c, 1, color.copy(alpha = 0.7f))
            else -> drawRect(color.copy(alpha = 0.4f), Offset(x, y), Size(c, c))
        }
    }
    for (window in desktopWindows) {
        val travel = ((window.start + window.laps * time / RETRO_LOOP) % 1f)
        val x = (grid.cols - travel * (grid.cols + window.w + 2)).roundToInt()
        val y = (window.y * grid.rows).roundToInt()
        drawWindow(window, x, y, c, colors, time)
    }
}

/** A sparkle: a pixel with arms of [arm] pixels. */
private fun DrawScope.plus(x: Float, y: Float, c: Float, arm: Int, color: Color) {
    drawRect(color, Offset(x - arm * c, y), Size((2 * arm + 1) * c, c))
    drawRect(color, Offset(x, y - arm * c), Size(c, (2 * arm + 1) * c))
}

private fun DrawScope.drawWindow(window: PixelWindow, cx: Int, cy: Int, c: Float, colors: BackgroundColors, time: Float) {
    val accent = colors.accents[window.accent % colors.accents.size]
    // Soft edges: a darker shade of the window's own colour instead of black, and a paper body.
    val ink = lerp(lerp(colors.base2, accent, 0.75f), Color.Black, 0.12f)
    val title = lerp(colors.base2, accent, 0.7f)
    val body = lerp(colors.base1, Color.White, 0.4f)
    val detail = lerp(body, accent, 0.4f)
    val bright = lerp(colors.base2, accent, 0.85f)
    val w = window.w
    val h = window.h
    fun cells(x: Int, y: Int, width: Int, height: Int, color: Color) =
        drawRect(color, Offset((cx + x) * c, (cy + y) * c), Size(width * c, height * c))
    fun notched(x: Int, y: Int, color: Color) {
        cells(x + 1, y, w - 2, h, color)
        cells(x, y + 1, w, h - 2, color)
    }

    notched(1, 1, RetroTheme.Shadow)
    notched(0, 0, ink)
    cells(1, 1, w - 2, h - 2, body)
    // The title bar: a line of "text" on the left, three buttons on the right.
    cells(1, 1, w - 2, 5, title)
    cells(1, 6, w - 2, 1, ink)
    cells(3, 3, w / 3, 1, lerp(title, ink, 0.45f))
    for (i in 0 until 3) {
        val bx = w - 5 - i * 4
        cells(bx, 2, 3, 3, ink)
        cells(bx + 1, 3, 1, 1, title)
    }

    when (window.content) {
        WindowContent.LINES -> {
            val lengths = floatArrayOf(0.8f, 0.55f, 0.9f, 0.4f, 0.7f, 0.6f, 0.85f, 0.3f)
            var row = 9
            var i = 0
            while (row < h - 2) {
                cells(3, row, ((w - 6) * lengths[i % lengths.size]).toInt(), 1, detail)
                row += 2
                i++
            }
        }
        WindowContent.LOADING -> {
            cells(3, 9, w / 3, 1, detail)
            val blocks = (w - 8) / 3
            // Fills up block by block every 6 seconds (a whole number of times per loop).
            val lit = (((time / 6f + window.start) % 1f) * (blocks + 4)).toInt().coerceAtMost(blocks)
            val top = 12
            cells(3, top, w - 6, 7, ink)
            cells(4, top + 1, w - 8, 5, body)
            for (b in 0 until lit) cells(5 + b * 3, top + 2, 2, 3, bright)
        }
        WindowContent.HEARTS -> {
            val heart = colors.accents.last()
            for (i in 0 until 3) {
                val color = if (i < 2) lerp(colors.base2, heart, 0.9f) else detail
                drawPixelArt(PixelIcons.Heart, (cx + 3 + i * 9) * c, (cy + 9) * c, c, color)
            }
            // An HP bar under the hearts.
            cells(3, 17, w - 6, 4, ink)
            cells(4, 18, ((w - 8) * 0.65f).toInt(), 2, bright)
        }
        WindowContent.FOLDERS -> {
            for (row in 0 until 2) for (col in 0 until 3) {
                drawPixelArt(PixelIcons.Folder, (cx + 4 + col * 11) * c, (cy + 9 + row * 8) * c, c, detail)
            }
        }
    }
}
