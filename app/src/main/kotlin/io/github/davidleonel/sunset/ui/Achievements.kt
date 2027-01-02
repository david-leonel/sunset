package io.github.davidleonel.sunset.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.RaAchievement
import io.github.davidleonel.sunset.data.RaGame
import io.github.davidleonel.sunset.data.RaResult
import io.github.davidleonel.sunset.data.RaSummary
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** RetroAchievements for the screens: null while the user hasn't signed in. */
class AchievementsActions(
    /** A game's achievements; read again when [force] is true or the last read is old. */
    val load: suspend (game: Game, force: Boolean) -> RaResult,
    /** Whether the game's console is on RetroAchievements at all. */
    val supports: (Game) -> Boolean,
    /** The user's points and latest unlocks (the Home view); null when they couldn't be read. */
    val summary: suspend () -> RaSummary? = { null },
)

val TROPHY = PixelArt(
    "#########",
    "#.#####.#",
    "#.#####.#",
    ".#.###.#.",
    "...###...",
    "....#....",
    "...###...",
    "..#####..",
)

/** "12/40" with a trophy, for the bottom info bar. Gold once every achievement is earned. */
@Composable
fun AchievementCount(game: RaGame, color: Color, modifier: Modifier = Modifier) {
    if (game.achievements <= 0 || game.progressAt == 0L) return
    val retro = LocalRetro.current
    val done = game.earned >= game.achievements
    val trophy = if (done) (if (retro) RetroTheme.Marigold else Color(0xFFE0A526)) else color
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PixelIcon(TROPHY, trophy, Modifier.size(width = 18.dp, height = 16.dp))
        Text(
            "${game.earned}/${game.achievements}",
            style = if (retro) RetroTheme.label(10) else MaterialTheme.typography.titleSmall,
            color = color,
            maxLines = 1,
        )
    }
}

/**
 * The game info's Achievements tab: how far the user is (count, points, a bar, the award), then
 * every achievement with its badge, what it asks, its points and when it was earned.
 */
@Composable
fun AchievementsTab(result: RaResult?, modifier: Modifier = Modifier) {
    val retro = LocalRetro.current
    val strong = if (retro) RetroTheme.Deep else MaterialTheme.colorScheme.onSurface
    val soft = if (retro) RetroTheme.DeepSoft else MaterialTheme.colorScheme.onSurfaceVariant
    val progress = result?.progress
    val game = result?.game
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            progress == null -> {
                val note = when {
                    result == null -> "Looking this game up on RetroAchievements..."
                    result.error != null -> result.error
                    game != null && game.raId == null -> "RetroAchievements has no achievements for this game, or doesn't know it under this name."
                    else -> "RetroAchievements has no achievements for this game."
                }
                Text(note, style = MaterialTheme.typography.bodyLarge, color = soft)
            }
            progress.achievements.isEmpty() -> Text("This game has no achievements yet.", style = MaterialTheme.typography.bodyLarge, color = soft)
            else -> {
                val total = progress.achievements.size
                Row(verticalAlignment = Alignment.CenterVertically) {
                    progress.iconUrl?.let { url ->
                        AsyncImage(
                            model = url,
                            contentDescription = null,
                            filterQuality = if (retro) FilterQuality.None else FilterQuality.Low,
                            modifier = Modifier.size(48.dp).clip(if (retro) RetroCardShape else RoundedCornerShape(8.dp)),
                        )
                    }
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(
                            "${progress.earned} of $total unlocked" +
                                if (progress.earnedHardcore in 1 until progress.earned) " (${progress.earnedHardcore} in hardcore)" else "",
                            style = MaterialTheme.typography.titleMedium,
                            color = strong,
                            maxLines = 1,
                        )
                        Text(
                            "${progress.earnedPoints} of ${progress.points} points" + (awardName(progress.award)?.let { " · $it" } ?: ""),
                            style = MaterialTheme.typography.bodyMedium,
                            color = soft,
                            maxLines = 1,
                        )
                    }
                    Text(
                        "${(progress.earned * 100f / total).roundToInt()}%",
                        style = if (retro) RetroTheme.label(12) else MaterialTheme.typography.titleLarge,
                        color = strong,
                    )
                }
                ProgressBar(progress.earned.toFloat() / total, strong)
                if (game?.matchedBy == "title") {
                    Text(
                        "Found by name. If achievements don't unlock, this file may not be a version RetroAchievements supports.",
                        style = MaterialTheme.typography.bodySmall,
                        color = soft,
                    )
                }
                progress.achievements.forEach { AchievementRow(it, strong, soft) }
            }
        }
    }
}

private fun awardName(award: String?): String? = when (award) {
    "mastered" -> "Mastered"
    "completed" -> "Completed"
    "beaten-hardcore" -> "Beaten (hardcore)"
    "beaten-softcore" -> "Beaten"
    else -> null
}

/** Earned / total as a bar: pixel segments in Retro, a rounded bar in Modern. */
@Composable
private fun ProgressBar(fraction: Float, color: Color) {
    val retro = LocalRetro.current
    val f = fraction.coerceIn(0f, 1f)
    Canvas(Modifier.fillMaxWidth().height(if (retro) 12.dp else 8.dp)) {
        if (retro) {
            val segments = 24
            val gap = 2.dp.toPx().roundToInt().toFloat()
            val w = floor((size.width - gap * (segments - 1)) / segments)
            val lit = ceil(f * segments - 0.001f).toInt()
            for (i in 0 until segments) {
                drawRect(if (i < lit) RetroTheme.Teal else color.copy(alpha = 0.15f), Offset(i * (w + gap), 0f), Size(w, size.height))
            }
        } else {
            drawRoundRect(color.copy(alpha = 0.15f), size = size, cornerRadius = CornerRadius(size.height / 2f))
            drawRoundRect(color, size = Size(size.width * f, size.height), cornerRadius = CornerRadius(size.height / 2f))
        }
    }
}

/** One achievement: its badge (grey until earned), title, description, points and date. */
@Composable
private fun AchievementRow(achievement: RaAchievement, strong: Color, soft: Color) {
    val retro = LocalRetro.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(44.dp)
                .clip(if (retro) RetroCardShape else RoundedCornerShape(8.dp))
                .background(soft.copy(alpha = 0.12f)),
        ) {
            AsyncImage(
                model = achievement.badgeUrl,
                contentDescription = null,
                // Badges are small pixel pictures: kept sharp in Retro.
                filterQuality = if (retro) FilterQuality.None else FilterQuality.Low,
                modifier = Modifier.size(44.dp).alpha(if (achievement.earned) 1f else 0.7f),
            )
        }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(achievement.title, style = MaterialTheme.typography.titleSmall, color = strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(achievement.description, style = MaterialTheme.typography.bodyMedium, color = soft, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.padding(start = 12.dp).width(96.dp), horizontalAlignment = Alignment.End) {
            Text("${achievement.points} pts", style = MaterialTheme.typography.labelLarge, color = strong, maxLines = 1)
            Text(
                when {
                    achievement.earnedHardcoreAt != null -> achievement.earnedHardcoreAt.take(10)
                    achievement.earnedAt != null -> achievement.earnedAt.take(10)
                    else -> "Locked"
                },
                style = MaterialTheme.typography.labelMedium,
                color = soft,
                maxLines = 1,
            )
        }
    }
}
