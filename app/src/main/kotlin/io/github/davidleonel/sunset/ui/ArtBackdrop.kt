package io.github.davidleonel.sunset.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Blurred copies of artwork for the "Game artwork" background.
 *
 * The blur is not done by the GPU on every frame (that would be slow on a handheld). Instead the
 * image is shrunk to a small size once, softened with a box blur, and then simply drawn stretched
 * to the screen, which the GPU does for free. A higher blur level means a smaller picture.
 */
object BackdropCache {
    private val cache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    private fun key(uri: String, level: Float) = "$uri|${(level * 20).roundToInt()}"

    fun peek(uri: String, level: Float): Bitmap? = cache.get(key(uri, level))

    /** The blurred picture for [uri], or null if the file can't be read. [level] is 0 (sharp) to 1. */
    suspend fun render(uri: String, level: Float): Bitmap? = withContext(Dispatchers.IO) {
        cache.get(key(uri, level))?.let { return@withContext it }
        val path = Uri.parse(uri).path ?: return@withContext null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        val inverse = 1f - level
        val targetWidth = (640f * inverse * inverse + 32f).toInt().coerceAtLeast(32)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetWidth) sample *= 2
        val decoded = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return@withContext null

        val width = targetWidth.coerceAtMost(decoded.width)
        val height = max(1, (width.toLong() * decoded.height / decoded.width).toInt())
        val small = if (width == decoded.width) decoded else Bitmap.createScaledBitmap(decoded, width, height, true)
        if (small !== decoded) decoded.recycle()

        val result = if (level > 0.05f) {
            val radius = (width * 0.04f * level).roundToInt().coerceAtLeast(1)
            boxBlur(small, radius)
        } else {
            small
        }
        cache.put(key(uri, level), result)
        result
    }

    /**
     * [uri] shrunk to [columns] pixels across without blurring, for the Retro theme's Home view: drawn
     * stretched without smoothing, it shows as big, sharp pixels. Null if the file can't be read.
     */
    suspend fun pixels(uri: String, columns: Int): Bitmap? = withContext(Dispatchers.IO) {
        val key = "$uri|px$columns"
        cache.get(key)?.let { return@withContext it }
        val path = Uri.parse(uri).path ?: return@withContext null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= columns) sample *= 2
        val decoded = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return@withContext null
        val width = columns.coerceAtMost(decoded.width)
        val height = max(1, (width.toLong() * decoded.height / decoded.width).toInt())
        val small = if (width == decoded.width) decoded else Bitmap.createScaledBitmap(decoded, width, height, true)
        if (small !== decoded) decoded.recycle()
        cache.put(key, small)
        small
    }

    /** Two rounds of horizontal and vertical box blur on a small bitmap. */
    private fun boxBlur(source: Bitmap, radius: Int): Bitmap {
        val w = source.width
        val h = source.height
        var from = IntArray(w * h)
        var to = IntArray(w * h)
        source.getPixels(from, 0, w, 0, 0, w, h)
        repeat(2) {
            blurPass(from, to, w, h, radius, horizontal = true)
            blurPass(to, from, w, h, radius, horizontal = false)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(from, 0, w, 0, 0, w, h)
        return out
    }

    private fun blurPass(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val length = if (horizontal) w else h
        val window = 2 * radius + 1
        for (line in 0 until lines) {
            val base = if (horizontal) line * w else line
            val step = if (horizontal) 1 else w
            var a = 0
            var r = 0
            var g = 0
            var b = 0
            for (i in -radius..radius) {
                val c = src[base + i.coerceIn(0, length - 1) * step]
                a += c ushr 24
                r += (c shr 16) and 255
                g += (c shr 8) and 255
                b += c and 255
            }
            for (i in 0 until length) {
                dst[base + i * step] =
                    ((a / window) shl 24) or ((r / window) shl 16) or ((g / window) shl 8) or (b / window)
                val add = src[base + (i + radius + 1).coerceAtMost(length - 1) * step]
                val drop = src[base + (i - radius).coerceAtLeast(0) * step]
                a += (add ushr 24) - (drop ushr 24)
                r += ((add shr 16) and 255) - ((drop shr 16) and 255)
                g += ((add shr 8) and 255) - ((drop shr 8) and 255)
                b += (add and 255) - (drop and 255)
            }
        }
    }
}

/**
 * The "Game artwork" background: [uri] blurred by [blur] and covered by the surface colour at
 * [dim] strength. Without an image it shows a soft colour glow, and while a new image is being
 * prepared the previous one stays, then they cross-fade.
 */
@Composable
fun ArtworkBackdrop(uri: String?, blur: Float, dim: Float, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val surface = scheme.surface
    val retro = LocalRetro.current
    var current by remember { mutableStateOf<ImageBitmap?>(null) }
    val level = (blur.coerceIn(0f, 1f) * 20).roundToInt() / 20f

    LaunchedEffect(uri, level) {
        if (uri == null) {
            current = null
            return@LaunchedEffect
        }
        val cached = BackdropCache.peek(uri, level)
        if (cached != null) {
            current = cached.asImageBitmap()
            return@LaunchedEffect
        }
        // A short pause, so dragging the slider or scrolling quickly doesn't render every step.
        delay(120)
        BackdropCache.render(uri, level)?.let { current = it.asImageBitmap() }
    }

    Box(modifier.fillMaxSize()) {
        // Always there underneath: the plain look while nothing is loaded.
        Canvas(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(surface, scheme.surfaceContainer)))) {
            val reach = max(size.width, size.height)
            drawRect(
                Brush.radialGradient(
                    listOf(scheme.primary.copy(alpha = 0.30f), Color.Transparent),
                    center = Offset(size.width * 0.2f, size.height * 0.15f),
                    radius = reach * 0.7f,
                ),
            )
            drawRect(
                Brush.radialGradient(
                    listOf(scheme.tertiary.copy(alpha = 0.28f), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.9f),
                    radius = reach * 0.65f,
                ),
            )
        }
        Crossfade(targetState = current, animationSpec = tween(450), label = "backdrop") { image ->
            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    // Retro: the small picture is stretched without smoothing, so it shows as big pixels.
                    filterQuality = if (retro) FilterQuality.None else FilterQuality.High,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        // Dimming (darkens in dark mode, lightens in light mode) keeps text and covers readable.
        Box(Modifier.fillMaxSize().background(surface.copy(alpha = (dim.coerceIn(0f, 1f) * 0.92f))))
        if (retro) {
            // The same linen weave as the other retro backgrounds: the artwork looks printed on paper.
            Canvas(Modifier.fillMaxSize()) { drawRect(PaperTexture.brush) }
        }
    }
}
