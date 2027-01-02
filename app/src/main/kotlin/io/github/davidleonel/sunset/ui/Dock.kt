package io.github.davidleonel.sunset.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.MAX_DOCK_APPS

/** Everything the games screen needs to show and change the dock. */
class DockActions(
    /** Apps in the dock, in order. */
    val apps: List<Game>,
    /** Apps that could still be added. */
    val candidates: List<Game>,
    val onAdd: (Game) -> Unit,
    val onRemove: (Game) -> Unit,
    val onMove: (Game, Int) -> Unit,
) {
    val canAdd: Boolean get() = apps.size < MAX_DOCK_APPS

    // Slot order: your apps, a "+" (while there is room), then the fixed Apps and Settings buttons.
    val appsIndex: Int get() = apps.size + if (canAdd) 1 else 0
    val settingsIndex: Int get() = appsIndex + 1
    val itemCount: Int get() = settingsIndex + 1
}

/**
 * A small pill at the bottom with apps of your choice, in the spirit of the Switch's dock.
 * [focusedIndex] is the item highlighted by the D-pad (null = the dock isn't focused).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Dock(
    dock: DockActions,
    focusedIndex: Int?,
    /** The colour of the selected palette: tints the dock and draws the focus ring. */
    accent: Color,
    onLaunch: (Game) -> Unit,
    onEdit: (Game) -> Unit,
    onAdd: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // The slots come in one after the other when the dock shows.
    val entrance = rememberEntrance()
    Box(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            // A light wash of the palette colour over the usual surface.
            color = lerp(MaterialTheme.colorScheme.surfaceContainerHigh, accent, 0.22f).copy(alpha = 0.9f),
        ) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                dock.apps.forEachIndexed { index, game ->
                    DockSlot(entrance, accent = accent, focused = focusedIndex == index) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .combinedClickable(onClick = { onLaunch(game) }, onLongClick = { onEdit(game) }),
                            contentAlignment = Alignment.Center,
                        ) {
                            // The icon fills the whole circle and is zoomed in a little, so only the
                            // middle of the artwork shows and the corners of square icons are cut off.
                            EntryIcon(
                                game,
                                size = 46.dp,
                                modifier = Modifier.graphicsLayer { scaleX = 1.15f; scaleY = 1.15f },
                            )
                        }
                    }
                }
                if (dock.canAdd) {
                    DockSlot(entrance, accent = accent, focused = focusedIndex == dock.apps.size) {
                        Box(
                            Modifier.fillMaxSize().clickable(onClick = onAdd),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = "Add app to dock",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                // The Apps page and Settings live here in the tiles view, always at the end.
                Box(
                    Modifier
                        .padding(horizontal = 4.dp)
                        .size(width = 1.dp, height = 28.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
                DockSlot(entrance, accent = accent, focused = focusedIndex == dock.appsIndex) {
                    Box(Modifier.fillMaxSize().clickable(onClick = onOpenApps), contentAlignment = Alignment.Center) {
                        Icon(AppsIcon, contentDescription = "Apps", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                DockSlot(entrance, accent = accent, focused = focusedIndex == dock.settingsIndex) {
                    Box(Modifier.fillMaxSize().clickable(onClick = onOpenSettings), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private val DOCK_SLOT = 52.dp

@Composable
private fun DockSlot(entrance: Entrance, accent: Color, focused: Boolean, content: @Composable () -> Unit) {
    val ring by animateColorAsState(
        if (focused) accent else Color.Transparent,
        label = "dockRing",
    )
    Box(
        Modifier
            .riseInPlace(entrance, distance = 20.dp, shrink = true)
            .focusPop(focused, amount = 0.1f, lift = 2.dp)
            .size(DOCK_SLOT)
            .border(3.dp, ring, CircleShape)
            .padding(3.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        content()
    }
}

/** Pick an app to put in the dock. */
@Composable
fun DockPickerDialog(
    candidates: List<Game>,
    onPick: (Game) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to dock") },
        text = {
            if (candidates.isEmpty()) {
                Text("No more apps to add.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                LazyColumn {
                    items(candidates, key = { it.id }) { game ->
                        ListItem(
                            headlineContent = { Text(game.title, maxLines = 1) },
                            leadingContent = { EntryIcon(game, size = 40.dp) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { onPick(game) },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Move or remove an app that is in the dock. */
@Composable
fun DockEditDialog(
    game: Game,
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(game.title, maxLines = 1) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                TextButton(onClick = { onMove(-1); onDismiss() }, enabled = canMoveLeft) { Text("Move left") }
                TextButton(onClick = { onMove(1); onDismiss() }, enabled = canMoveRight) { Text("Move right") }
                TextButton(onClick = { onRemove(); onDismiss() }) { Text("Remove from dock") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
