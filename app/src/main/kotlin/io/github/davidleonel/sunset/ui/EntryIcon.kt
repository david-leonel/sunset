package io.github.davidleonel.sunset.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.drawable.toBitmap
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameKind
import io.github.davidleonel.sunset.data.ShortcutIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val iconCache = LruCache<String, ImageBitmap>(256)

private fun cacheKey(game: Game) = "${game.kind}:${game.packageName}:${game.shortcutId}"

/** The icon of an Android app or shortcut. Loaded off the main thread and cached. */
@Composable
fun EntryIcon(game: Game, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val bitmap by produceState<ImageBitmap?>(iconCache.get(cacheKey(game)), game.id, game.packageName) {
        value = withContext(Dispatchers.IO) { loadIcon(context, game) }
    }
    val loaded = bitmap
    if (loaded != null) {
        Image(bitmap = loaded, contentDescription = null, modifier = modifier.size(size))
    } else {
        Spacer(modifier.size(size))
    }
}

private fun loadIcon(context: Context, game: Game): ImageBitmap? {
    val key = cacheKey(game)
    iconCache.get(key)?.let { return it }
    val packageName = game.packageName ?: return null
    val shortcutId = game.shortcutId
    val bitmap: Bitmap? = try {
        var found: Bitmap? = null
        if (game.kind == GameKind.SHORTCUT && shortcutId != null) {
            val file = ShortcutIcons.file(context, packageName, shortcutId)
            if (file.exists()) found = BitmapFactory.decodeFile(file.path)
        }
        found ?: context.packageManager.getApplicationIcon(packageName).toBitmap(160, 160)
    } catch (e: Exception) {
        null
    }
    return bitmap?.asImageBitmap()?.also { iconCache.put(key, it) }
}
