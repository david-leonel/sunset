package io.github.davidleonel.sunset.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import io.github.davidleonel.sunset.data.SgdbException
import io.github.davidleonel.sunset.data.SgdbGame
import io.github.davidleonel.sunset.data.SgdbGrid
import kotlinx.coroutines.launch

/** Full-screen browser for SteamGridDB covers: search by name, pick a game, tap a cover. */
@Composable
fun ArtworkPickerDialog(
    initialQuery: String,
    artwork: ArtworkActions,
    onPick: (SgdbGrid) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(initialQuery) }
    var games by remember { mutableStateOf<List<SgdbGame>>(emptyList()) }
    var selected by remember { mutableStateOf<SgdbGame?>(null) }
    var grids by remember { mutableStateOf<List<SgdbGrid>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    suspend fun fetchGrids(game: SgdbGame) {
        grids = artwork.grids(game.id)
        if (grids.isEmpty()) message = "SteamGridDB has no covers for this game."
    }

    fun search() {
        scope.launch {
            loading = true
            message = null
            grids = emptyList()
            try {
                games = artwork.search(query).take(10)
                val first = games.firstOrNull()
                selected = first
                if (first == null) message = "No games found. Try a shorter or different name." else fetchGrids(first)
            } catch (e: SgdbException) {
                games = emptyList()
                selected = null
                message = e.message
            } finally {
                loading = false
            }
        }
    }

    fun select(game: SgdbGame) {
        scope.launch {
            loading = true
            message = null
            selected = game
            try {
                fetchGrids(game)
            } catch (e: SgdbException) {
                grids = emptyList()
                message = e.message
            } finally {
                loading = false
            }
        }
    }

    // First search with the current title.
    LaunchedEffect(Unit) { search() }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Game name") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { search() }),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { search() }) { Text("Search") }
                    TextButton(onClick = onDismiss) { Text("Close") }
                }

                if (games.size > 1) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 8.dp),
                    ) {
                        items(games, key = { it.id }) { game ->
                            FilterChip(
                                selected = game.id == selected?.id,
                                onClick = { select(game) },
                                label = { Text(game.name, maxLines = 1) },
                            )
                        }
                    }
                }

                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    when {
                        // Retro: an hourglass and a typed-out "Searching" instead of the spinner.
                        loading -> if (LocalRetro.current) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                RetroHourglass()
                                RetroTypewriter(
                                    "Searching SteamGridDB",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 12.dp),
                                )
                            }
                        } else CircularProgressIndicator()
                        message != null -> Text(
                            message.orEmpty(),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        else -> LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 110.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(grids, key = { it.id }) { grid ->
                                AsyncImage(
                                    model = grid.thumb,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .aspectRatio(if (artwork.square) 1f else 2f / 3f)
                                        .clip(MaterialTheme.shapes.medium)
                                        .clickable { onPick(grid) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
