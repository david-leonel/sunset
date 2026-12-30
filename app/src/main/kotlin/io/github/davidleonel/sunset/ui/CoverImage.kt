package io.github.davidleonel.sunset.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Game covers kept in memory for as long as the app process lives. Unlike an image library's cache,
 * nothing here is thrown away when an emulator needs memory, so returning to the launcher shows the
 * covers in the very first frame instead of loading them again.
 */
object CoverCache {
    private const val MAX_BYTES = 48 * 1024 * 1024

    /** Covers are 600 px wide at most, so decoding never needs to go smaller than this. */
    private const val TARGET_WIDTH = 540

    private val cache = object : LruCache<String, Bitmap>(MAX_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    /** True once any cover has been loaded in this process (so the process wasn't just started). */
    fun isWarm(): Boolean = cache.size() > 0

    /** The cover if it is already in memory. Cheap enough to call while composing. */
    fun peek(uri: String): Bitmap? = cache.get(uri)

    /** Reads the cover from disk (once) and keeps it. Returns null when the file is missing or broken. */
    suspend fun load(uri: String): Bitmap? = withContext(Dispatchers.IO) {
        val known = cache.get(uri)
        if (known != null) {
            known
        } else {
            val path = Uri.parse(uri).path
            if (path == null) {
                null
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, bounds)
                if (bounds.outWidth <= 0) {
                    null
                } else {
                    var sample = 1
                    while (bounds.outWidth / (sample * 2) >= TARGET_WIDTH) sample *= 2
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeFile(path, options)?.also { cache.put(uri, it) }
                }
            }
        }
    }

    /** Warms the cache, so covers are ready before they are first drawn. */
    suspend fun preload(uris: List<String>) {
        for (uri in uris) {
            if (cache.get(uri) == null) load(uri)
        }
    }
}

/**
 * A game cover. If it is in [CoverCache] it is drawn in the first frame. [onFailed] is called when
 * the file can't be read, so the caller can show something else.
 */
@Composable
fun CoverImage(
    uri: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    onFailed: () -> Unit = {},
) {
    var bitmap by remember(uri) { mutableStateOf(CoverCache.peek(uri)?.asImageBitmap()) }
    LaunchedEffect(uri) {
        if (bitmap == null) {
            val loaded = CoverCache.load(uri)
            if (loaded != null) bitmap = loaded.asImageBitmap() else onFailed()
        }
    }
    val shown = bitmap
    if (shown != null) {
        Image(
            bitmap = shown,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    }
}
