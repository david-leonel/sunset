package io.github.davidleonel.sunset.ui

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

// ------------------------------------------------------------------ shapes

/**
 * A rectangle whose corners are cut in [steps] square steps of [step] each: a rounded corner as it
 * would be drawn in pixels. One step is the classic single missing corner pixel.
 */
class PixelShape private constructor(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
    private val steps: Int,
) : CornerBasedShape(topStart, topEnd, bottomEnd, bottomStart) {

    /** Every corner cut in [steps] steps of [step]. */
    constructor(step: Dp, steps: Int = 1) : this(
        CornerSize(step * steps), CornerSize(step * steps), CornerSize(step * steps), CornerSize(step * steps), steps,
    )

    // Material asks for copies with some corners square (a text field's bottom, for example).
    override fun copy(topStart: CornerSize, topEnd: CornerSize, bottomEnd: CornerSize, bottomStart: CornerSize) =
        PixelShape(topStart, topEnd, bottomEnd, bottomStart, steps)

    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline {
        val largest = maxOf(topStart, topEnd, bottomEnd, bottomStart)
        if (largest <= 0f || steps <= 0) return Outline.Rectangle(size.toRect())
        // Whole pixels per step, so the steps stay sharp.
        val s = (largest / steps).roundToInt().coerceAtLeast(1).toFloat()
        fun n(corner: Float) = (corner / s).roundToInt()
        val ltr = layoutDirection == LayoutDirection.Ltr
        val (tl, tr) = if (ltr) n(topStart) to n(topEnd) else n(topEnd) to n(topStart)
        val (br, bl) = if (ltr) n(bottomEnd) to n(bottomStart) else n(bottomStart) to n(bottomEnd)
        return Outline.Generic(steppedPath(size.width, size.height, s, tl, tr, br, bl))
    }

    override fun equals(other: Any?): Boolean {
        if (other !is PixelShape) return false
        return topStart == other.topStart && topEnd == other.topEnd && bottomEnd == other.bottomEnd &&
            bottomStart == other.bottomStart && steps == other.steps
    }

    override fun hashCode(): Int =
        (((topStart.hashCode() * 31 + topEnd.hashCode()) * 31 + bottomEnd.hashCode()) * 31 + bottomStart.hashCode()) * 31 + steps
}

/** The outline of a [w] x [h] rectangle with [n] square steps of [s] cut from each corner. */
private fun steppedPath(w: Float, h: Float, s: Float, n: Int, x: Float = 0f, y: Float = 0f): Path =
    steppedPath(w, h, s, n, n, n, n, x, y)

/** The same, with its own number of steps per corner (top left, top right, bottom right, bottom left). */
private fun steppedPath(
    w: Float, h: Float, s: Float,
    tl: Int, tr: Int, br: Int, bl: Int,
    x: Float = 0f, y: Float = 0f,
): Path = Path().apply {
    // Never more steps than fit in half the shorter side.
    val most = (min(w, h) / 2f / s).toInt()
    val a = tl.coerceAtMost(most)
    val b = tr.coerceAtMost(most)
    val c = br.coerceAtMost(most)
    val d = bl.coerceAtMost(most)
    moveTo(x + a * s, y)
    lineTo(x + w - b * s, y)
    for (k in 0 until b) {
        lineTo(x + w - (b - k) * s, y + (k + 1) * s)
        lineTo(x + w - (b - k - 1) * s, y + (k + 1) * s)
    }
    lineTo(x + w, y + h - c * s)
    for (k in 0 until c) {
        lineTo(x + w - (k + 1) * s, y + h - (c - k) * s)
        lineTo(x + w - (k + 1) * s, y + h - (c - k - 1) * s)
    }
    lineTo(x + d * s, y + h)
    for (k in 0 until d) {
        lineTo(x + (d - k) * s, y + h - (k + 1) * s)
        lineTo(x + (d - k - 1) * s, y + h - (k + 1) * s)
    }
    lineTo(x, y + a * s)
    for (k in 0 until a) {
        lineTo(x + (k + 1) * s, y + (a - k) * s)
        lineTo(x + (k + 1) * s, y + (a - k - 1) * s)
    }
    close()
}

// ------------------------------------------------------------------ panels

/**
 * Draws a pixel-art box behind the content: a [fill] with stepped corners, an optional [outline] one
 * [unit] thick, an optional bevel (a [light] edge top left and a [dark] one bottom right, like an old
 * OS button) and a hard [shadow] two units down and to the right. The shadow is translucent by
 * default, like paper lifted off the page. The content is padded so it never covers the edges.
 */
fun Modifier.pixelPanel(
    fill: Color,
    outline: Color? = null,
    shadow: Color? = RetroTheme.Shadow,
    unit: Dp = 3.dp,
    steps: Int = 1,
    light: Color? = null,
    dark: Color? = null,
): Modifier = drawWithCache {
    val u = unit.toPx().roundToInt().coerceAtLeast(1).toFloat()
    val w = size.width
    val h = size.height
    val outer = steppedPath(w, h, u, steps)
    // With an outline the fill sits one unit inside it, and the bevel starts there too.
    val edge = if (outline != null) u else 0f
    val inner = if (outline != null) steppedPath(w - 2 * u, h - 2 * u, u, (steps - 1).coerceAtLeast(0), u, u) else outer
    onDrawBehind {
        if (shadow != null) translate(2 * u, 2 * u) { drawPath(outer, shadow) }
        if (outline != null) drawPath(outer, outline)
        drawPath(inner, fill)
        if (light != null || dark != null) {
            clipPath(inner) {
                if (light != null) {
                    drawRect(light, Offset(edge, edge), Size(w - 2 * edge, u))
                    drawRect(light, Offset(edge, edge), Size(u, h - 2 * edge))
                }
                if (dark != null) {
                    drawRect(dark, Offset(edge, h - edge - u), Size(w - 2 * edge, u))
                    drawRect(dark, Offset(w - edge - u, edge), Size(u, h - 2 * edge))
                }
            }
        }
    }
}.padding(unit * ((if (outline != null) 1 else 0) + (if (light != null || dark != null) 1 else 0)))

/**
 * A pixel frame drawn over the content (a cover, for example) in [color], [width] thick, following
 * [shape]. Read in the draw phase, so [color] can change every frame without recomposing.
 */
fun Modifier.pixelFrame(shape: Shape, width: Dp, color: () -> Color): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val path = outline.toPath()
    val stroke = width.toPx().roundToInt().coerceAtLeast(1).toFloat()
    // The same frame shrunk by its width: what is between the two is the frame.
    val ring = Path().apply {
        addPath(path)
        val inset = PixelShape(width, 1).createOutline(Size(size.width - 2 * stroke, size.height - 2 * stroke), layoutDirection, this@drawWithCache)
        addPath(inset.toPath(), Offset(stroke, stroke))
        fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
    }
    onDrawWithContent {
        drawContent()
        drawPath(ring, color())
    }
}

/** A solid copy of [shape], [offset] down and to the right, behind the content: a shadow without blur. */
fun Modifier.hardShadow(shape: Shape, offset: Dp = 4.dp, color: Color = RetroTheme.Shadow): Modifier = drawWithCache {
    val path = shape.createOutline(size, layoutDirection, this).toPath()
    val o = offset.toPx().roundToInt().toFloat()
    onDrawBehind { translate(o, o) { drawPath(path, color) } }
}

private fun Outline.toPath(): Path = when (this) {
    is Outline.Generic -> path
    is Outline.Rectangle -> Path().apply { addRect(rect) }
    is Outline.Rounded -> Path().apply { addRoundRect(roundRect) }
}

// ------------------------------------------------------------------ pixel art

/**
 * A small picture drawn from text: each '#' is one pixel. Built once into a path of unit squares, so
 * drawing it at any size is a single call.
 */
class PixelArt(vararg rows: String) {
    val columns = rows.maxOf { it.length }
    val rowCount = rows.size
    val path = Path().apply {
        rows.forEachIndexed { y, row ->
            row.forEachIndexed { x, c -> if (c == '#') addRect(Rect(x.toFloat(), y.toFloat(), x + 1f, y + 1f)) }
        }
    }
}

/** Draws [art] with pixels of [cell] (whole device pixels) at [x], [y]. */
fun DrawScope.drawPixelArt(art: PixelArt, x: Float, y: Float, cell: Float, color: Color) {
    withTransform({
        translate(x, y)
        scale(cell, cell, Offset.Zero)
    }) {
        drawPath(art.path, color)
    }
}

object PixelIcons {
    val Heart = PixelArt(
        ".##.##.",
        "#######",
        "#######",
        ".#####.",
        "..###..",
        "...#...",
    )
    val Star = PixelArt(
        "...#...",
        "..###..",
        "#######",
        ".#####.",
        "..###..",
        ".##.##.",
        "##...##",
    )
    val Check = PixelArt(
        "......#",
        ".....##",
        "#...##.",
        "##.##..",
        ".###...",
        "..#....",
    )
    val Cross = PixelArt(
        "#...#",
        ".#.#.",
        "..#..",
        ".#.#.",
        "#...#",
    )
    val Minus = PixelArt(
        ".....",
        ".....",
        "#####",
        ".....",
        ".....",
    )
    val Plus = PixelArt(
        "..#..",
        "..#..",
        "#####",
        "..#..",
        "..#..",
    )
    val ArrowDown = PixelArt(
        "#######",
        ".#####.",
        "..###..",
        "...#...",
    )
    val ArrowRight = PixelArt(
        "#...",
        "##..",
        "###.",
        "####",
        "###.",
        "##..",
        "#...",
    )
    val Menu = PixelArt(
        "#######",
        ".......",
        "#######",
        ".......",
        "#######",
    )
    val List = PixelArt(
        "#.#####",
        ".......",
        "#.#####",
        ".......",
        "#.#####",
    )
    val Folder = PixelArt(
        "###.....",
        "########",
        "#......#",
        "#......#",
        "#......#",
        "########",
    )
    val Magnifier = PixelArt(
        "..####...",
        ".#....#..",
        "#......#.",
        "#......#.",
        "#......#.",
        ".#....#..",
        "..####...",
        "......##.",
        ".......##",
    )
    val Gear = PixelArt(
        "....###....",
        ".##.###.##.",
        ".#########.",
        "..#######..",
        "####...####",
        "####...####",
        "####...####",
        "..#######..",
        ".#########.",
        ".##.###.##.",
        "....###....",
    )
}

/** [art] as an icon, as large as fits in [modifier]'s size while every pixel stays square and sharp. */
@Composable
fun PixelIcon(art: PixelArt, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val cell = floor(min(size.width / art.columns, size.height / art.rowCount)).coerceAtLeast(1f)
        val x = ((size.width - cell * art.columns) / 2f).roundToInt().toFloat()
        val y = ((size.height - cell * art.rowCount) / 2f).roundToInt().toFloat()
        drawPixelArt(art, x, y, cell, color)
    }
}

// ------------------------------------------------------------------ controls

/**
 * A raised pixel button: a paper face with a soft bevel, marigold when [selected], with a tomato
 * edge and the moving focus brackets when the D-pad is on it ([focused]). Pressing it pushes it
 * into its shadow.
 */
@Composable
fun RetroButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    focused: Boolean = false,
    height: Dp = 40.dp,
    content: @Composable RowScope.(contentColor: Color) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val face = if (selected) RetroTheme.Marigold else RetroTheme.Paper
    val contentColor = if (selected) RetroTheme.Ink else RetroTheme.Deep
    val unit = 2.dp
    Row(
        modifier
            .focusBrackets({ focused })
            .graphicsLayer {
                if (pressed) {
                    translationX = 2 * unit.toPx()
                    translationY = 2 * unit.toPx()
                }
            }
            .height(height)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .pixelPanel(
                fill = face,
                outline = when {
                    focused -> RetroTheme.Tomato
                    selected -> Color(0xFFD98B14)
                    else -> RetroTheme.Khaki
                },
                shadow = if (pressed) null else RetroTheme.Shadow,
                unit = unit,
                light = if (selected) Color(0xFFF8C463) else Color(0xFFFFFCEB),
                dark = if (selected) Color(0xFFE0931C) else Color(0xFFEFE2AE),
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content(contentColor) }
}

// ------------------------------------------------------------------ focus animation

/**
 * The beat of the focus animation: 0, 1, 2, 3, 2, 1, ... one step every 150 ms. One clock for the
 * whole theme (see [LocalFocusBeat]); only the item in focus reads it, so nothing else redraws.
 */
@Composable
fun rememberFocusBeat(): State<Int> {
    // A plain timer, not a frame animation: between steps nothing runs and nothing redraws.
    val beat = remember { mutableIntStateOf(0) }
    LaunchedWhileStarted(Unit) {
        var tick = 0
        while (true) {
            delay(150)
            tick = (tick + 1) % 6
            beat.intValue = if (tick <= 3) tick else 6 - tick
        }
    }
    return beat
}

/** How many times a second the Retro theme's idle motion steps (the background, the swaying case), like an old console. */
const val RETRO_FPS = 15

/**
 * The Retro theme's clock for idle motion: a step count, [RETRO_FPS] a second, taken from the
 * device's uptime so motion carries on where it would be after a pause instead of starting over.
 *
 * One clock for the background and the case in focus, so both step together and the screen
 * redraws [RETRO_FPS] times a second in all (a frame animation would redraw on every display frame,
 * 60 or 120 times a second). It stops while a game covers the launcher, and when [running] is false.
 */
@Composable
fun rememberRetroTick(running: Boolean): State<Long> {
    val tick = remember { mutableLongStateOf(0L) }
    LaunchedWhileStarted(running) {
        if (!running) return@LaunchedWhileStarted
        while (true) {
            val now = SystemClock.uptimeMillis()
            tick.longValue = now * RETRO_FPS / 1000
            delay(retroMillis(tick.longValue + 1) - now)
        }
    }
    return tick
}

/** The time of step [tick] of the Retro clock, in milliseconds of uptime. */
fun retroMillis(tick: Long): Long = tick * 1000 / RETRO_FPS

/** Provided by the Retro theme (see [rememberRetroTick]). Outside it, time stands still. */
val LocalRetroTick = staticCompositionLocalOf<State<Long>> { mutableLongStateOf(0L) }

/** Provided by the Retro theme. Outside it the brackets stand still. */
val LocalFocusBeat = staticCompositionLocalOf<State<Int>> { mutableIntStateOf(0) }

/**
 * Four pixel corner brackets around the item in focus, breathing in and out in pixel steps like a
 * cursor locking on in an old game. Drawn outside the item's bounds, so it never covers the content.
 */
@Composable
fun Modifier.focusBrackets(active: () -> Boolean, color: Color = RetroTheme.Tomato): Modifier {
    val beat = LocalFocusBeat.current
    return drawWithContent {
        drawContent()
        if (active()) drawFocusBrackets(beat.value, color)
    }
}

private fun DrawScope.drawFocusBrackets(beat: Int, color: Color) {
    val t = 4.dp.toPx().roundToInt().toFloat()
    val arm = (min(size.width, size.height) * 0.14f).coerceIn(12.dp.toPx(), 34.dp.toPx()).roundToInt().toFloat()
    val gap = (3 + 2 * beat).dp.toPx().roundToInt().toFloat()
    val left = -gap - t
    val top = -gap - t
    val right = size.width + gap
    val bottom = size.height + gap
    val shadow = t / 2f
    for (pass in 0..1) {
        val c = if (pass == 0) RetroTheme.Shadow else color
        val o = if (pass == 0) shadow else 0f
        fun bar(x: Float, y: Float, w: Float, h: Float) = drawRect(c, Offset(x + o, y + o), Size(w, h))
        bar(left, top, arm, t)
        bar(left, top, t, arm)
        bar(right + t - arm, top, arm, t)
        bar(right, top, t, arm)
        bar(left, bottom, arm, t)
        bar(left, bottom + t - arm, t, arm)
        bar(right + t - arm, bottom, arm, t)
        bar(right, bottom + t - arm, t, arm)
    }
}

// ------------------------------------------------------------------ loaders

/**
 * Three blocks marching through a paper track, the way the Windows XP boot screen showed it was
 * busy. Moves in whole pixel steps. For small spots: a top bar, a settings row.
 */
@Composable
fun RetroLoader(modifier: Modifier = Modifier, width: Dp = 64.dp) {
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(80)
            step++
        }
    }
    Canvas(modifier.size(width = width, height = 16.dp)) {
        val u = 2.dp.toPx().roundToInt().toFloat()
        drawPath(steppedPath(size.width, size.height, u, 1), RetroTheme.Khaki)
        val left = 2 * u
        val top = 2 * u
        val innerW = size.width - 4 * u
        val innerH = size.height - 4 * u
        drawRect(RetroTheme.Paper, Offset(u, u), Size(size.width - 2 * u, size.height - 2 * u))
        val block = 3 * u
        val gap = u
        val train = 3 * block + 2 * gap
        val travel = innerW + train
        val x0 = (step * u) % travel - train
        clipRect(left, top, left + innerW, top + innerH) {
            for (i in 0 until 3) {
                val x = left + x0 + i * (block + gap)
                drawRect(RetroTheme.Teal, Offset(x, top), Size(block, innerH))
                drawRect(RetroTheme.Mint, Offset(x, top), Size(block, u))
            }
        }
    }
}

private val hourglassGlass = PixelArt(
    "#########",
    ".#.....#.",
    ".#.....#.",
    "..#...#..",
    "...#.#...",
    "...#.#...",
    "..#...#..",
    ".#.....#.",
    ".#.....#.",
    "#########",
)

/** The sand of each step: the top drains through the neck into the bottom. */
private val hourglassSand = listOf(
    PixelArt(".........", "..#####..", "..#####..", "...###...", "....#....", ".........", ".........", ".........", ".........", "........."),
    PixelArt(".........", ".........", "..#####..", "...###...", "....#....", "....#....", "....#....", "....#....", "...###...", "........."),
    PixelArt(".........", ".........", ".........", "...###...", "....#....", "....#....", "....#....", "...###...", "..#####..", "........."),
    PixelArt(".........", ".........", ".........", ".........", "....#....", "....#....", "...###...", "..#####..", "..#####..", "........."),
    PixelArt(".........", ".........", ".........", ".........", ".........", "....#....", "...###...", "..#####..", "..#####..", "........."),
)

/**
 * A pixel hourglass: the sand runs down in steps, then the glass turns over and starts again. For
 * waits that fill a page or a dialog.
 */
@Composable
fun RetroHourglass(modifier: Modifier = Modifier, size: Dp = 54.dp) {
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(220)
            frame = (frame + 1) % (hourglassSand.size + 2)
        }
    }
    Canvas(modifier.size(width = size * 0.9f, height = size)) {
        val cell = floor(min(this.size.width / 9f, this.size.height / 10f)).coerceAtLeast(1f)
        val x = ((this.size.width - cell * 9) / 2f).roundToInt().toFloat()
        val y = ((this.size.height - cell * 10) / 2f).roundToInt().toFloat()
        // The last two steps turn the full glass over: a quarter turn, then upright again.
        val turning = frame >= hourglassSand.size
        val sand = hourglassSand[if (turning) hourglassSand.lastIndex else frame]
        rotate(if (frame == hourglassSand.size) 90f else 0f, pivot = center) {
            drawPixelArt(sand, x, y, cell, RetroTheme.Marigold)
            drawPixelArt(hourglassGlass, x, y, cell, RetroTheme.Deep)
        }
    }
}

/**
 * [text] typed out one letter at a time with a blinking underscore after it, like a terminal. The
 * letters not typed yet take their place already, so the line doesn't move while it types.
 */
@Composable
fun RetroTypewriter(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    var typed by remember(text) { mutableIntStateOf(0) }
    val blink = rememberBlink(400)
    LaunchedEffect(text) {
        while (typed < text.length) {
            delay(55)
            typed++
        }
    }
    val shown = buildAnnotatedString {
        withStyle(SpanStyle(color = color)) { append(text.take(typed)) }
        withStyle(SpanStyle(color = if (blink) color else Color.Transparent)) { append("_") }
        withStyle(SpanStyle(color = Color.Transparent)) { append(text.drop(typed)) }
    }
    Text(shown, style = style, maxLines = 1, modifier = modifier)
}

/**
 * Longer [text] typed out quickly (about a hundred letters a second) with a blinking underscore,
 * like an RPG text box. As with [RetroTypewriter] the rest already takes its place, so the lines
 * don't reflow while it types. Only what fits in [maxLines] is typed; the rest ends in "...".
 */
@Composable
fun RetroTypedText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 2,
) {
    // Enough for the lines that show; typing further would only run behind the "...".
    val shown = remember(text) { text.replace(Regex("""\s+"""), " ").trim().take(400) }
    var typed by remember(shown) { mutableIntStateOf(0) }
    val blink = rememberBlink(400)
    LaunchedEffect(shown) {
        while (typed < shown.length) {
            delay(30)
            typed = (typed + 3).coerceAtMost(shown.length)
        }
    }
    val done = typed >= shown.length
    val annotated = buildAnnotatedString {
        withStyle(SpanStyle(color = color)) { append(shown.take(typed)) }
        if (!done) withStyle(SpanStyle(color = if (blink) color else Color.Transparent)) { append("_") }
        withStyle(SpanStyle(color = Color.Transparent)) { append(shown.drop(typed)) }
    }
    Text(
        annotated,
        style = style,
        maxLines = maxLines,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** A row of segments filling up one by one and starting over, like a battery charging. */
@Composable
fun RetroSegments(modifier: Modifier = Modifier, segments: Int = 10) {
    var lit by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(130)
            lit = (lit + 1) % (segments + 3)
        }
    }
    Canvas(modifier.size(width = (segments * 14 + 8).dp, height = 24.dp)) {
        val u = 2.dp.toPx().roundToInt().toFloat()
        drawPath(steppedPath(size.width, size.height, u, 1), RetroTheme.Deep)
        drawRect(RetroTheme.Paper, Offset(u, u), Size(size.width - 2 * u, size.height - 2 * u))
        val gap = u
        val segment = (size.width - 4 * u - gap * (segments - 1)) / segments
        for (i in 0 until segments) {
            val x = 2 * u + i * (segment + gap)
            drawRect(if (i < lit) RetroTheme.Teal else RetroTheme.Sand, Offset(x, 2 * u), Size(segment, size.height - 4 * u))
        }
    }
}

/** Covers in the Retro theme: two pixel steps per corner. */
val RetroCardShape = PixelShape(4.dp, 2)

/** Flips every [periodMillis], for blinking cursors. */
@Composable
fun rememberBlink(periodMillis: Long = 480): Boolean {
    var on by remember { mutableStateOf(true) }
    LaunchedWhileStarted(periodMillis) {
        while (true) {
            delay(periodMillis)
            on = !on
        }
    }
    return on
}

/**
 * Like [LaunchedEffect], but [block] only runs while Sunset is on screen (started): it is cancelled
 * when a game or another app covers the launcher and starts again when the launcher comes back. For
 * timers that would otherwise keep waking the launcher up behind a game.
 */
@Composable
fun LaunchedWhileStarted(key: Any?, block: suspend CoroutineScope.() -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(key, lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED, block) }
}

// ------------------------------------------------------------------ patterns

/**
 * A repeating pattern of white pixels for dithering and scanlines, drawn with a colour filter to tint
 * it. [rows] uses '#' for the pixels that are drawn; each one is [cell] device pixels.
 */
fun patternBrush(cell: Int, vararg rows: String): ShaderBrush {
    val w = rows.maxOf { it.length } * cell
    val h = rows.size * cell
    val pixels = IntArray(w * h)
    rows.forEachIndexed { y, row ->
        row.forEachIndexed { x, c ->
            if (c == '#') {
                for (dy in 0 until cell) for (dx in 0 until cell) pixels[(y * cell + dy) * w + x * cell + dx] = -1
            }
        }
    }
    val bitmap = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
    return ShaderBrush(ImageShader(bitmap, TileMode.Repeated, TileMode.Repeated))
}

/**
 * A window from an old OS: a paper panel with a teal title bar and its "- + x" buttons (x calls
 * [onClose]). The [content] goes under the title bar.
 */
@Composable
fun RetroWindow(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    androidx.compose.foundation.layout.Column(
        modifier.pixelPanel(fill = RetroTheme.Paper, outline = RetroTheme.Khaki, unit = 3.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .background(RetroTheme.Teal)
                .padding(start = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title.uppercase(),
                style = RetroTheme.label(12),
                color = RetroTheme.Ink,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Row(
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(start = 16.dp),
            ) {
                listOf(PixelIcons.Minus, PixelIcons.Plus, PixelIcons.Cross).forEach { glyph ->
                    Box(
                        Modifier
                            .size(28.dp)
                            .pixelPanel(
                                fill = RetroTheme.Paper,
                                outline = RETRO_TITLE_EDGE,
                                shadow = null,
                                unit = 2.dp,
                                light = Color.White,
                                dark = Color(0xFFEFE2AE),
                            )
                            .then(if (glyph === PixelIcons.Cross) Modifier.clickable(onClick = onClose) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        PixelIcon(glyph, RetroTheme.Deep, Modifier.size(10.dp))
                    }
                }
            }
        }
        // The line under the title bar.
        Box(Modifier.fillMaxWidth().height(3.dp).background(RETRO_TITLE_EDGE))
        content()
    }
}

private val RETRO_TITLE_EDGE = Color(0xFF1E8C77)

/** A small marigold label, for console names and tags. */
@Composable
fun RetroTag(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.height(40.dp).pixelPanel(fill = RetroTheme.Marigold, outline = Color(0xFFD98B14), shadow = null, unit = 2.dp)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * A faint linen weave, like the printed paper of a 70s poster. Generated once, tiled, and drawn at a
 * few percent over backgrounds and panels.
 */
object PaperTexture {
    val brush: ShaderBrush by lazy {
        val size = 96
        val pixels = IntArray(size * size)
        var seed = 424242
        for (y in 0 until size) for (x in 0 until size) {
            seed = seed * 1103515245 + 12345
            val noise = ((seed ushr 8) and 0xFF) / 255f
            // Threads every third pixel each way, plus noise: a woven look rather than grain.
            val weave = (if (x % 3 == 0) 0.22f else 0f) + (if (y % 3 == 0) 0.22f else 0f)
            val v = noise * 0.56f + weave
            val alpha = ((kotlin.math.abs(v - 0.5f) * 2f).coerceIn(0f, 1f) * 36).toInt()
            pixels[y * size + x] = (alpha shl 24) or (if (v > 0.5f) 0xFFFFFF else 0x5A4210)
        }
        val bitmap = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
        ShaderBrush(ImageShader(bitmap, TileMode.Repeated, TileMode.Repeated))
    }
}
