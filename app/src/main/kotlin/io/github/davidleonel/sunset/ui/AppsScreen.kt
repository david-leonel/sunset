package io.github.davidleonel.sunset.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameKind

/** Every app and shortcut that isn't in the games carousel and isn't hidden. */
@Composable
fun AppsScreen(
    apps: List<Game>,
    swapAB: Boolean,
    onLaunch: (Game) -> Unit,
    onAddToGames: (Game) -> Unit,
    onHide: (Game) -> Unit,
    canUninstall: (Game) -> Boolean,
    onUninstall: (Game) -> Unit,
    onRemoveShortcut: (Game) -> Unit,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val firstTile = remember { FocusRequester() }

    // Put focus on the first tile so the D-pad works straight away.
    LaunchedEffect(apps.isNotEmpty()) {
        if (apps.isNotEmpty()) runCatching { firstTile.requestFocus() }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to games")
            }
            ThemedTitle("Apps", MaterialTheme.typography.titleLarge, LocalContentColor.current, Modifier.padding(start = 4.dp))
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Default.Settings, contentDescription = "Settings")
            }
        }

        AppsGrid(
            apps = apps,
            swapAB = swapAB,
            onLaunch = onLaunch,
            onAddToGames = onAddToGames,
            onHide = onHide,
            canUninstall = canUninstall,
            onUninstall = onUninstall,
            onRemoveShortcut = onRemoveShortcut,
            focusTarget = firstTile,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * The apps and shortcuts in a grid, A-Z, with the menu a long press or X / Y opens on one of them.
 * The Apps page shows it, and so does the Groups menu style's Android view.
 */
@Composable
internal fun AppsGrid(
    apps: List<Game>,
    swapAB: Boolean,
    onLaunch: (Game) -> Unit,
    onAddToGames: (Game) -> Unit,
    onHide: (Game) -> Unit,
    canUninstall: (Game) -> Boolean,
    onUninstall: (Game) -> Unit,
    onRemoveShortcut: (Game) -> Unit,
    /** Attached to the tile at [focusTargetIndex], so the caller can put the D-pad on the grid. */
    focusTarget: FocusRequester,
    modifier: Modifier = Modifier,
    focusTargetIndex: Int = 0,
    state: LazyGridState = rememberLazyGridState(),
    /** Reports the tile that gets the focus, by its place in the grid. */
    onTileFocused: (Int) -> Unit = {},
) {
    var menuFor by remember { mutableStateOf<Game?>(null) }
    val sorted = remember(apps) { apps.sortedBy { it.title.lowercase() } }
    // The tiles come in as a wave from the top left when the grid shows.
    val entrance = rememberEntrance()

    Box(modifier) {
        if (sorted.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Nothing here", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Apps you add to the games view or hide are not listed on this page.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 104.dp),
                state = state,
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(sorted, key = { _, game -> game.id }) { index, game ->
                    AppTile(
                        game = game,
                        swapAB = swapAB,
                        onLaunch = { onLaunch(game) },
                        onMenu = { menuFor = game },
                        modifier = Modifier.riseInPlace(entrance, distance = 30.dp, shrink = true)
                            .then(if (index == focusTargetIndex) Modifier.focusRequester(focusTarget) else Modifier)
                            .onFocusChanged { if (it.isFocused) onTileFocused(index) },
                    )
                }
            }
        }
    }

    menuFor?.let { game ->
        AlertDialog(
            onDismissRequest = { menuFor = null },
            title = { Text(game.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    MenuRow("Add to games") { onAddToGames(game); menuFor = null }
                    MenuRow("Hide") { onHide(game); menuFor = null }
                    if (canUninstall(game)) {
                        MenuRow("Uninstall") { onUninstall(game); menuFor = null }
                    }
                    if (game.kind == GameKind.SHORTCUT) {
                        MenuRow("Remove shortcut") { onRemoveShortcut(game); menuFor = null }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { menuFor = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun MenuRow(label: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppTile(
    game: Game,
    swapAB: Boolean,
    onLaunch: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val confirm = if (swapAB) Key.ButtonB else Key.ButtonA
    // Retro: the moving corner brackets show which app the D-pad is on.
    val retro = LocalRetro.current
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .then(if (retro) Modifier.focusBrackets({ focused }) else Modifier)
            .clip(MaterialTheme.shapes.large)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    confirm -> { onLaunch(); true }
                    Key.ButtonX, Key.ButtonY, Key.Menu -> { onMenu(); true }
                    else -> false
                }
            }
            .combinedClickable(onClick = onLaunch, onLongClick = onMenu)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EntryIcon(game, size = 56.dp, modifier = Modifier.focusPop(focused, amount = 0.14f, lift = 3.dp))
        Text(
            game.title,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
