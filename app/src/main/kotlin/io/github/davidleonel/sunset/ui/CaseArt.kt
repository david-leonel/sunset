package io.github.davidleonel.sunset.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameDetails
import io.github.davidleonel.sunset.data.Platforms
import java.io.File
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ------------------------------------------------------------------ the disc or cartridge

/** What a console's games come on. */
enum class MediaShape(
    /** Width / height of the drawn piece. */
    val aspect: Float,
    /** Its height next to a case as tall as 1. */
    val scale: Float,
    /** Discs come out of the side of the case and spin; cartridges and cards come out of the top. */
    val disc: Boolean,
) {
    DISC(1f, 0.62f, true),
    /** GameCube mini discs. */
    MINI_DISC(1f, 0.48f, true),
    /** The PSP's UMD, a small disc. */
    UMD(1f, 0.42f, true),
    CART(0.86f, 0.56f, false),
    /** DS, 3DS, Switch and Vita game cards, the PC Engine's HuCards. */
    CARD(0.84f, 0.34f, false),
}

/** What [platformId]'s games come on, or null (arcade boards, apps, recomps). */
fun mediaShape(platformId: String?): MediaShape? = when (platformId) {
    "psx", "ps2", "ps3", "saturn", "dreamcast", "wii", "wiiu", "xbox", "xbox360" -> MediaShape.DISC
    "gc" -> MediaShape.MINI_DISC
    "psp" -> MediaShape.UMD
    "nes", "snes", "n64", "gb", "gbc", "gba", "genesis", "mastersystem", "gamegear", "atari2600", "neogeo" -> MediaShape.CART
    "nds", "n3ds", "switch", "psvita", "pcengine" -> MediaShape.CARD
    else -> null
}

/** The plastic of each console's cartridges and cards. */
private fun shellColor(platformId: String?): Color = when (platformId) {
    "nes" -> Color(0xFF8E8E8E)
    "snes" -> Color(0xFFA3A3AB)
    "n64" -> Color(0xFF4A4A4E)
    "gb", "gbc" -> Color(0xFFA9A9A9)
    "gba" -> Color(0xFF5A5A66)
    "genesis", "mastersystem", "gamegear", "neogeo" -> Color(0xFF2E2E32)
    "atari2600" -> Color(0xFF242424)
    "nds", "n3ds" -> Color(0xFF3C3C44)
    "switch" -> Color(0xFFD9D9D9)
    "psvita" -> Color(0xFF2A2A30)
    "pcengine" -> Color(0xFFE8E4D8)
    else -> Color(0xFF6A6A70)
}

/**
 * [game]'s disc or cartridge: [photo] (ScreenScraper's picture of it) if there is one, otherwise one
 * drawn in big pixels with the cover art as its label. Discs turn by [spin] degrees.
 */
@Composable
fun GameMediaPiece(game: Game, shape: MediaShape, photo: File?, spin: () -> Float, modifier: Modifier = Modifier) {
    var image by remember(game.id, photo?.path, game.artworkUri) { mutableStateOf<ImageBitmap?>(null) }
    var pixelated by remember(game.id) { mutableStateOf(true) }
    LaunchedEffect(game.id, photo?.path, game.artworkUri) {
        val real = photo?.let { file -> withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(file.path) }.getOrNull() } }
        if (real != null) {
            pixelated = false
            image = real.asImageBitmap()
            return@LaunchedEffect
        }
        val cover = game.artworkUri?.let { CoverCache.peek(it) ?: CoverCache.load(it) }
        image = withContext(Dispatchers.Default) { drawPiece(shape, cover, game.platformId).asImageBitmap() }
        pixelated = true
    }
    val bitmap = image ?: return
    Canvas(modifier.aspectRatio(shape.aspect)) {
        val draw = {
            drawImage(
                bitmap,
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                filterQuality = if (pixelated) FilterQuality.None else FilterQuality.Low,
            )
        }
        if (shape.disc) rotate(spin()) { draw() } else draw()
    }
}

/** The pixel picture of a piece: a few dozen cells across, drawn stretched without smoothing. */
private fun drawPiece(shape: MediaShape, cover: Bitmap?, platformId: String?): Bitmap = when (shape) {
    MediaShape.DISC, MediaShape.MINI_DISC, MediaShape.UMD -> pixelDisc(if (shape == MediaShape.DISC) 56 else 44, cover)
    MediaShape.CART -> pixelCart(cover, shellColor(platformId))
    MediaShape.CARD -> pixelCard(cover, shellColor(platformId))
}

/**
 * A disc [n] cells across: a silver rim, the label (the cover art, or a plain paper label with a
 * marigold band), the clear hub and the hole, with a glint across it.
 */
private fun pixelDisc(n: Int, cover: Bitmap?): Bitmap {
    val out = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
    val c = (n - 1) / 2f
    val half = n / 2f
    for (y in 0 until n) for (x in 0 until n) {
        val r = hypot(x - c, y - c) / half
        val angle = Math.toDegrees(atan2((y - c).toDouble(), (x - c).toDouble())).toFloat()
        var color = when {
            r > 1f -> Color.Transparent
            r > 0.92f -> Color(0xFFBFC6CC)
            r > 0.36f -> when {
                cover != null -> sampleSquare(cover, x, y, n)
                r in 0.62f..0.74f -> RetroTheme.Marigold
                else -> RetroTheme.Paper
            }
            r > 0.30f -> Color(0xFFE3E6E8)
            r > 0.16f -> Color(0xCCB4BEC6)
            else -> Color.Transparent
        }
        // A glint: a lighter band across the disc, as light catches it.
        if (color.alpha > 0.5f && r > 0.3f && (angle in -140f..-122f || angle in 40f..58f)) color = lighten(color, 0.35f)
        out.setPixel(x, y, color.toArgb())
    }
    return out
}

/** A cartridge: notched top corners, the label on its upper part, grip ridges along the bottom. */
private fun pixelCart(cover: Bitmap?, shell: Color): Bitmap {
    val w = 44
    val h = 51
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val dark = darken(shell, 0.22f)
    val light = lighten(shell, 0.18f)
    val label = IntRect(5, 5, w - 6, h - 17)
    for (y in 0 until h) for (x in 0 until w) {
        val notch = y < 3 && (x < 3 - y || x > w - 4 + y)
        val color = when {
            notch -> Color.Transparent
            x == 0 || y == 0 || x == w - 1 || y == h - 1 -> dark
            x == 1 || y == 1 -> light
            label.contains(x, y) -> if (cover != null) sampleFit(cover, x - label.left, y - label.top, label.width, label.height) else RetroTheme.Paper
            label.grown(1).contains(x, y) -> dark
            // The grip: ridges along the bottom.
            y > h - 12 && y < h - 3 && x in 6..(w - 7) && x % 3 == 0 -> dark
            else -> shell
        }
        out.setPixel(x, y, color.toArgb())
    }
    return out
}

/** A game card: small, rounded, nearly all label, with the contacts showing at the bottom. */
private fun pixelCard(cover: Bitmap?, shell: Color): Bitmap {
    val w = 36
    val h = 43
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val dark = darken(shell, 0.25f)
    val label = IntRect(3, 3, w - 4, h - 10)
    for (y in 0 until h) for (x in 0 until w) {
        val corner = (x < 2 && y < 2 && x + y < 2) || (x > w - 3 && y < 2 && (w - 1 - x) + y < 2) ||
            (x < 2 && y > h - 3 && x + (h - 1 - y) < 2) || (x > w - 3 && y > h - 3 && (w - 1 - x) + (h - 1 - y) < 2)
        val color = when {
            corner -> Color.Transparent
            x == 0 || y == 0 || x == w - 1 || y == h - 1 -> dark
            label.contains(x, y) -> if (cover != null) sampleFit(cover, x - label.left, y - label.top, label.width, label.height) else RetroTheme.Paper
            y in (h - 7)..(h - 3) && x in 4..(w - 5) && x % 3 != 0 -> Color(0xFFD7B460)
            else -> shell
        }
        out.setPixel(x, y, color.toArgb())
    }
    return out
}

private class IntRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
    fun contains(x: Int, y: Int) = x in left until right && y in top until bottom
    fun grown(by: Int) = IntRect(left - by, top - by, right + by, bottom + by)
}

/** The cover's colour at cell [x], [y] of an [n]-cell square, from the middle of the cover. */
private fun sampleSquare(cover: Bitmap, x: Int, y: Int, n: Int): Color {
    val side = minOf(cover.width, cover.height)
    val left = (cover.width - side) / 2
    val top = (cover.height - side) / 2
    val px = left + ((x + 0.5f) / n * side).toInt().coerceIn(0, side - 1)
    val py = top + ((y + 0.5f) / n * side).toInt().coerceIn(0, side - 1)
    return Color(cover.getPixel(px, py))
}

/** The cover's colour at cell [x], [y] of a [w] x [h] label, the cover cropped to fill it. */
private fun sampleFit(cover: Bitmap, x: Int, y: Int, w: Int, h: Int): Color {
    val scale = maxOf(w.toFloat() / cover.width, h.toFloat() / cover.height)
    val cropW = w / scale
    val cropH = h / scale
    val left = (cover.width - cropW) / 2f
    val top = (cover.height - cropH) / 2f
    val px = (left + (x + 0.5f) / scale).toInt().coerceIn(0, cover.width - 1)
    val py = (top + (y + 0.5f) / scale).toInt().coerceIn(0, cover.height - 1)
    return Color(cover.getPixel(px, py))
}

private fun lighten(c: Color, by: Float) = Color(c.red + (1 - c.red) * by, c.green + (1 - c.green) * by, c.blue + (1 - c.blue) * by, c.alpha)

private fun darken(c: Color, by: Float) = Color(c.red * (1 - by), c.green * (1 - by), c.blue * (1 - by), c.alpha)

// ------------------------------------------------------------------ the back of the case

/**
 * The back of [game]'s case: [photo] (ScreenScraper's scan of the real one) if there is one.
 * Otherwise Sunset prints one: the title, a picture from the game, the blurb (its description),
 * the facts, and the console and a barcode along the bottom, like the back of a real box.
 */
@Composable
fun BackCover(game: Game, details: GameDetails?, photo: File?, modifier: Modifier = Modifier) {
    val retro = LocalRetro.current
    var image by remember(photo?.path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(photo?.path) {
        image = photo?.let { file -> withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }.getOrNull() } }
    }
    val paper = if (retro) RetroTheme.Paper else MaterialTheme.colorScheme.surfaceContainerHighest
    val ink = if (retro) RetroTheme.Deep else MaterialTheme.colorScheme.onSurface
    val soft = if (retro) RetroTheme.DeepSoft else MaterialTheme.colorScheme.onSurfaceVariant
    val real = image
    if (real != null) {
        Image(real, contentDescription = "Back of the box", contentScale = ContentScale.Crop, modifier = modifier.fillMaxSize().background(paper))
        return
    }
    Column(modifier.fillMaxSize().background(paper).padding(12.dp)) {
        Text(
            game.title,
            style = if (retro) RetroTheme.label(9) else MaterialTheme.typography.titleSmall,
            color = ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        // A picture from the game: its wide banner if there is one, else a strip of the cover.
        val art = game.heroUri ?: game.artworkUri
        var bitmap by remember(art) { mutableStateOf(art?.let { CoverCache.peek(it)?.asImageBitmap() }) }
        LaunchedEffect(art) { if (bitmap == null && art != null) bitmap = CoverCache.load(art)?.asImageBitmap() }
        val shot = bitmap
        Box(
            Modifier
                .padding(top = 8.dp)
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(if (retro) RetroCardShape else RoundedCornerShape(6.dp))
                .background(soft.copy(alpha = 0.2f)),
        ) {
            if (shot != null) {
                Image(shot, contentDescription = null, contentScale = ContentScale.Crop, filterQuality = if (retro) FilterQuality.None else FilterQuality.Low, modifier = Modifier.fillMaxSize())
            }
        }
        val blurb = details?.description?.replace(Regex("""\s+"""), " ")?.trim()
        Text(
            blurb ?: "Another great adventure from your Sunset library.",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, lineHeight = 13.sp),
            color = ink,
            maxLines = 9,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        Spacer(Modifier.weight(1f))
        details?.facts()?.takeIf { it.isNotEmpty() }?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
            Box(
                Modifier
                    .background(ink)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            ) {
                Text(
                    (Platforms.byId(game.platformId)?.name ?: "Sunset").uppercase(),
                    style = if (retro) RetroTheme.label(6) else MaterialTheme.typography.labelSmall,
                    color = paper,
                    maxLines = 1,
                )
            }
            Barcode(game.title, ink, Modifier.size(width = 54.dp, height = 26.dp))
        }
    }
}

/** A barcode made from the title, so every game's is its own. */
@Composable
private fun Barcode(seed: String, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.background(Color.White).padding(3.dp)) {
        val bars = 30
        val w = size.width / bars
        var h = seed.hashCode()
        for (i in 0 until bars) {
            h = h * 1103515245 + 12345
            if ((h ushr 16) and 1 == 0 || i == 0 || i == bars - 1) {
                drawRect(color, Offset(i * w, 0f), Size(w * if ((h ushr 17) and 1 == 0) 1f else 0.6f, size.height))
            }
        }
    }
}
