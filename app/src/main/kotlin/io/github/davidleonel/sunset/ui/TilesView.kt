package io.github.davidleonel.sunset.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.davidleonel.sunset.data.Game
import kotlin.math.floor
import kotlin.math.max

/**
 * A row of equally sized tiles, like the Switch home screen. The selected tile gets an outline;
 * it does not grow and it does not have to be in the middle. As many tiles as fit are shown, and
 * moving past the edge slides the row by one tile.
 */
@Composable
fun TileRow(
    games: List<Game>,
    selectedIndex: Int,
    /** False while the dock has the focus: the selected tile then gets a quiet outline. */
    active: Boolean,
    showTitles: Boolean,
    /** Square (1:1) tiles instead of portrait (2:3). */
    square: Boolean,
    /** The outline colour of the selected tile (follows the chosen palette). */
    accent: Color,
    onSelect: (Int) -> Unit,
    onLaunch: (Game) -> Unit,
    onEdit: (Game) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val quiet = MaterialTheme.colorScheme.outlineVariant
    // The tiles come in one after the other, from the left, when the row shows.
    val entrance = rememberEntrance()

    // Everything is measured here, at the top of the scope: maxWidth / maxHeight can't be read
    // inside the nested lambdas below.
    BoxWithConstraints(modifier) {
        val inset = 6.dp
        val gap = 8.dp
        val margin = 16.dp
        val titleSpace = if (showTitles) 60.dp else 0.dp

        val byHeight = maxHeight - titleSpace
        val byWidth = ((maxWidth - margin * 2) / 2f - inset * 2) * 1.5f + inset * 2
        val slotHeight = minOf(byHeight, byWidth).coerceAtLeast(120.dp)
        // Square covers are made a little smaller than portrait ones are tall, so a row still fits
        // about the same number of tiles.
        val tileHeight = if (square) (slotHeight - inset * 2) * 0.78f else slotHeight - inset * 2
        val tileWidth = if (square) tileHeight else tileHeight * (2f / 3f)
        val slotWidth = tileWidth + inset * 2
        val tileSlotHeight = tileHeight + inset * 2
        val step = slotWidth + gap

        val perPage = max(1, floor((maxWidth - margin * 2 + gap) / step).toInt())
        val usedWidth = step * perPage - gap
        val sidePad = ((maxWidth - usedWidth) / 2f).coerceAtLeast(0.dp)

        // Scrolls one tile at a time: while the selection stays on screen nothing moves, and as soon
        // as it steps past the left or right edge the row slides by just enough to show it. Dragging
        // by touch is left alone until the selection changes again.
        LaunchedEffect(selectedIndex, perPage, games.size) {
            val firstShown = listState.firstVisibleItemIndex +
                if (listState.firstVisibleItemScrollOffset > 0) 1 else 0
            val lastShown = firstShown + perPage - 1
            val target = when {
                selectedIndex < firstShown -> selectedIndex
                selectedIndex > lastShown -> selectedIndex - perPage + 1
                else -> null
            }
            if (target != null) runCatching { listState.animateScrollToItem(target.coerceAtLeast(0)) }
        }

        val selectedGame = games.getOrNull(selectedIndex)

        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxWidth().height(slotHeight),
                contentPadding = PaddingValues(horizontal = sidePad),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                itemsIndexed(games, key = { _, game -> game.id }) { index, game ->
                    val selected = index == selectedIndex
                    val ring by animateColorAsState(
                        when {
                            selected && active -> accent
                            selected -> quiet
                            else -> Color.Transparent
                        },
                        label = "tileRing",
                    )
                    // Retro: the cover's own frame and brackets show the selection instead of a rounded ring.
                    val retro = LocalRetro.current
                    Box(
                        Modifier
                            .riseInPlace(entrance, distance = 48.dp, shrink = true)
                            .size(slotWidth, tileSlotHeight)
                            .then(if (retro) Modifier else Modifier.border(3.dp, ring, RoundedCornerShape(inset + 20.dp)))
                            .padding(inset),
                    ) {
                        GameCard(
                            game = game,
                            onClick = { if (selected) onLaunch(game) else onSelect(index) },
                            onLongClick = { onEdit(game) },
                            dim = { 0f },
                            highlight = { selected && active },
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            if (showTitles && selectedGame != null) {
                Column(Modifier.padding(start = sidePad + inset + 4.dp, end = margin, top = 12.dp)) {
                    ThemedTitle(selectedGame.title, MaterialTheme.typography.titleMedium, LocalContentColor.current)
                    Text(
                        selectedGame.subtitle(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
