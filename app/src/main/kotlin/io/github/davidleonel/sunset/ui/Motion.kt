package io.github.davidleonel.sunset.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/*
 * The motion every page shares: things rising into place one after the other when a page opens
 * (covers by their distance from the middle, list rows and tiles in a wave from the top left), the
 * item in focus popping up, titles typing out (Retro), pages revealed from the top down, menus
 * floating down, and glints running over trophies. All of it answers something the player did
 * (opening a page, moving the focus), is over in well under a second, and waits while the start-up
 * curtain still covers the screen. The glint is the one that repeats; it stops with the Animations
 * setting and while a game covers Sunset.
 */

/** Items composed this long after their group showed just appear; earlier ones rise in. */
private const val RISE_WINDOW_MS = 900L

/**
 * When a group of items (a page, a row, a console's games) showed, so the items that were there
 * rise in one after the other, and items that come into view later (scrolling) simply appear.
 * [startedAt] stays null while the start-up curtain is up.
 */
@Stable
class Entrance {
    var startedAt by mutableStateOf<Long?>(null)
        internal set

    internal fun over(): Boolean = startedAt?.let { SystemClock.uptimeMillis() - it > RISE_WINDOW_MS } ?: false
}

/** A new [Entrance] for every [key] (a console, a page), starting once the start-up curtain is gone. */
@Composable
fun rememberEntrance(key: Any? = Unit): Entrance {
    val entrance = remember(key) { Entrance() }
    val curtainUp = LocalCurtainUp.current
    LaunchedEffect(entrance, curtainUp) {
        if (!curtainUp && entrance.startedAt == null) entrance.startedAt = SystemClock.uptimeMillis()
    }
    return entrance
}

/**
 * Rises into place from below (and from smaller), [order] steps of 45 ms after [entrance] started.
 * Once the entrance is over it appears as it is.
 */
@Composable
fun Modifier.riseIn(entrance: Entrance, order: Int, distance: Dp = 36.dp): Modifier {
    val rise = remember { Animatable(if (entrance.over()) 1f else 0f) }
    val start = entrance.startedAt
    LaunchedEffect(start) {
        if (start == null || rise.value >= 1f) return@LaunchedEffect
        val wait = start + 100L + 45L * order.coerceIn(0, 10) - SystemClock.uptimeMillis()
        if (wait > 0) delay(wait)
        rise.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 320f))
    }
    return graphicsLayer {
        val r = rise.value
        if (r < 1f) {
            val scale = lerp(0.55f, 1f, r)
            scaleX = scale
            scaleY = scale
            translationY = (1f - r) * distance.toPx()
        }
    }
}

/**
 * Slides up into place and fades in, for the rows and tiles of lists and grids. The delay comes
 * from where the item first lands on screen, so what a page shows first comes in as a wave from the
 * top left, whatever the list and however far it is scrolled. In Retro it moves in a few hard steps.
 * Items that come into view after the entrance (scrolling) simply appear.
 */
@Composable
fun Modifier.riseInPlace(entrance: Entrance, distance: Dp = 24.dp, shrink: Boolean = false): Modifier {
    val retro = LocalRetro.current
    val rise = remember { Animatable(if (entrance.over()) 1f else 0f) }
    // How long after the entrance this item starts, from its place on screen; null until placed.
    var wait by remember { mutableStateOf<Long?>(null) }
    val start = entrance.startedAt
    LaunchedEffect(start, wait) {
        val after = wait
        if (start == null || after == null || rise.value >= 1f) return@LaunchedEffect
        val left = start + 80L + after - SystemClock.uptimeMillis()
        if (left > 0) delay(left)
        rise.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 380f))
    }
    return onPlaced { coordinates ->
        if (wait == null && rise.value < 1f) {
            val root = coordinates.findRootCoordinates().size
            val place = coordinates.positionInRoot()
            val wave = place.y / root.height.coerceAtLeast(1) + 0.4f * place.x / root.width.coerceAtLeast(1)
            wait = (wave.coerceIn(0f, 1.4f) * 380f).toLong()
        }
    }.graphicsLayer {
        val raw = rise.value
        if (raw != 1f) {
            val r = if (retro) (raw * 5).roundToInt() / 5f else raw
            alpha = r.coerceIn(0f, 1f)
            translationY = (1f - r) * distance.toPx()
            if (shrink) {
                val scale = lerp(0.8f, 1f, r)
                scaleX = scale
                scaleY = scale
            }
        }
    }
}

/**
 * Every item added inside [content] rises into place with [riseInPlace] when the list first shows:
 * `LazyColumn { rising(entrance) { item { ... } } }`.
 */
fun LazyListScope.rising(entrance: Entrance, content: LazyListScope.() -> Unit) {
    RisingListScope(this, entrance).content()
}

private class RisingListScope(private val scope: LazyListScope, private val group: Entrance) : LazyListScope by scope {
    // The entrance is copied to a local before each lambda: the list's scope marker keeps the
    // lambdas from reaching this class's members.
    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) {
        val entrance = group
        scope.item(key, contentType) {
            val itemScope = this
            Box(Modifier.riseInPlace(entrance)) { itemScope.content() }
        }
    }

    override fun items(
        count: Int,
        key: ((index: Int) -> Any)?,
        contentType: (index: Int) -> Any?,
        itemContent: @Composable LazyItemScope.(index: Int) -> Unit,
    ) {
        val entrance = group
        scope.items(count, key, contentType) { index ->
            val itemScope = this
            Box(Modifier.riseInPlace(entrance)) { itemScope.itemContent(index) }
        }
    }
}

/** Pops up a little (with a bounce) while [focused]; read while drawing, so it never recomposes. */
@Composable
fun Modifier.focusPop(focused: Boolean, amount: Float = 0.07f, lift: Dp = 4.dp): Modifier {
    val pop by animateFloatAsState(if (focused) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 420f), label = "pop")
    return graphicsLayer {
        val p = pop
        val scale = 1f + amount * p
        scaleX = scale
        scaleY = scale
        translationY = -p * lift.toPx()
    }
}

/**
 * [text] typed out a few letters at a time (the whole line within about half a second), like a
 * game printing its dialogue. The letters not typed yet keep their place, so nothing moves.
 */
@Composable
fun TypedText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, maxLines: Int = 1) {
    var typed by remember(text) { mutableIntStateOf(0) }
    val curtainUp = LocalCurtainUp.current
    LaunchedEffect(text, curtainUp) {
        if (curtainUp) return@LaunchedEffect
        val step = ceil(text.length / 12f).toInt().coerceAtLeast(1)
        while (typed < text.length) {
            delay(40)
            typed = (typed + step).coerceAtMost(text.length)
        }
    }
    val shown = buildAnnotatedString {
        append(text.take(typed))
        withStyle(SpanStyle(color = Color.Transparent)) { append(text.drop(typed)) }
    }
    Text(shown, style = style, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

/** A title that types out in Retro and simply shows in Modern. */
@Composable
fun ThemedTitle(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, maxLines: Int = 1) {
    if (LocalRetro.current) TypedText(text, style, color, modifier, maxLines)
    else Text(text, style = style, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

/**
 * Every [periodMs], a glint runs once across what is drawn here (only across its pixels, not the
 * empty space around them). Nothing redraws between glints, and nothing runs while a game covers Sunset.
 */
@Composable
fun Modifier.shine(enabled: Boolean, periodMs: Long, delayMs: Long = 0): Modifier {
    if (!enabled || !LocalAnimations.current) return this
    val retro = LocalRetro.current
    val sweep = remember { Animatable(-1f) }
    LaunchedWhileStarted(Unit) {
        delay(delayMs + 300)
        while (true) {
            sweep.snapTo(0f)
            sweep.animateTo(1f, tween(650, easing = LinearEasing))
            sweep.snapTo(-1f)
            delay(periodMs)
        }
    }
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val t = sweep.value
        if (t < 0f) return@drawWithContent
        // Retro: the glint jumps across in eight steps, a hard white band.
        val p = if (retro) (t * 8).toInt() / 8f else t
        val band = size.width * 0.45f
        val x = -band + (size.width + band) * p
        val brush = if (retro) Brush.linearGradient(
            0f to Color.Transparent, 0.35f to Color.Transparent, 0.35f to Color.White.copy(alpha = 0.85f),
            0.65f to Color.White.copy(alpha = 0.85f), 0.65f to Color.Transparent, 1f to Color.Transparent,
            start = Offset(x, 0f), end = Offset(x + band, size.height),
        ) else Brush.linearGradient(
            listOf(Color.Transparent, Color.White.copy(alpha = 0.7f), Color.Transparent),
            start = Offset(x, 0f), end = Offset(x + band, size.height),
        )
        drawRect(brush, blendMode = BlendMode.SrcAtop)
    }
}

/** The 4x4 Bayer matrix, for dithered fades, dissolves and wipes. */
internal val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

/** Rows of a 4x4 pattern with the Bayer cells under [level] (0-16) set: [level] sixteenths of it covered. */
internal fun bayerRows(level: Int): Array<String> =
    Array(4) { y -> String(CharArray(4) { x -> if (BAYER[y * 4 + x] < level) '#' else '.' }) }

/** Dither patterns by level and cell size, made once. */
internal object DitherBrushes {
    private val brushes = HashMap<Int, ShaderBrush>()

    fun level(level: Int, cell: Int): ShaderBrush = synchronized(brushes) {
        brushes.getOrPut(level * 1000 + cell) { patternBrush(cell, *bayerRows(level)) }
    }
}

/**
 * The page shows from the top down when it opens (or [key] changes): a soft edge in Modern, a
 * dithered one in Retro, like an old screen drawing itself. Over in about half a second.
 */
@Composable
fun Modifier.revealIn(key: Any? = Unit): Modifier {
    val retro = LocalRetro.current
    val curtainUp = LocalCurtainUp.current
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key, curtainUp) {
        if (!curtainUp) progress.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
    }
    return graphicsLayer {
        compositingStrategy = if (progress.value < 1f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    }.drawWithContent {
        drawContent()
        val p = progress.value
        if (p >= 1f) return@drawWithContent
        val band = 64.dp.toPx()
        // The edge runs from above the top to below the bottom, so the band clears both ends.
        val edge = -band + (size.height + 2 * band) * p
        if (retro) {
            val cell = 4.dp.toPx().roundToInt().coerceAtLeast(1)
            val steps = 8
            val stepHeight = band / steps
            for (k in 0 until steps) {
                // Towards the edge, more and more of the content is cut away.
                val top = edge - band + k * stepHeight
                if (top + stepHeight <= 0f || top >= size.height) continue
                drawRect(DitherBrushes.level(2 * (k + 1), cell), Offset(0f, top), Size(size.width, stepHeight), blendMode = BlendMode.DstOut)
            }
            if (edge < size.height) drawRect(Color.Black, Offset(0f, edge.coerceAtLeast(0f)), Size(size.width, size.height - edge.coerceAtLeast(0f)), blendMode = BlendMode.DstOut)
        } else {
            drawRect(
                Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = edge - band, endY = edge),
                blendMode = BlendMode.DstIn,
            )
        }
    }
}

/**
 * Floats down into place from just above, as a menu drops from its button: in a few steps in
 * Retro, smoothly in Modern.
 */
@Composable
fun Modifier.floatDown(): Modifier {
    val retro = LocalRetro.current
    val drop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { drop.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 500f)) }
    return graphicsLayer {
        val d = drop.value.let { if (retro) (it * 5).roundToInt() / 5f else it }
        transformOrigin = TransformOrigin(0.5f, 0f)
        translationY = (1f - d) * -18.dp.toPx()
        scaleY = lerp(0.85f, 1f, d.coerceAtMost(1f))
        alpha = d.coerceIn(0f, 1f)
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}
