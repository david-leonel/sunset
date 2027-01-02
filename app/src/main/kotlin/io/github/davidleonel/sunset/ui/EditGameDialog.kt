package io.github.davidleonel.sunset.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import io.github.davidleonel.sunset.data.Emulator
import io.github.davidleonel.sunset.data.CollectionInfo
import io.github.davidleonel.sunset.data.Game

/**
 * Edit one entry of the games view: rename it, favorite it, put it in collections, and change or
 * remove its artwork. [onMoveToApps] is only given for apps and shortcuts.
 */
@Composable
fun EditGameDialog(
    game: Game,
    artwork: ArtworkActions,
    onSave: (String) -> Unit,
    onMoveToApps: (() -> Unit)?,
    /** Only given for apps that can be uninstalled. Android asks for confirmation itself. */
    onUninstall: (() -> Unit)?,
    favorite: Boolean,
    onToggleFavorite: () -> Unit,
    collections: List<CollectionInfo>,
    /**
     * The collection whose pill is selected, or null. The game can be taken out of it directly, and it
     * is left out of the list of other collections.
     */
    openCollection: CollectionInfo?,
    /** Takes the game out of [openCollection]. */
    onRemoveFromOpenCollection: () -> Unit,
    onSetInCollection: (collectionId: Long, inCollection: Boolean) -> Unit,
    /** Creates a collection with this game in it. */
    onCreateCollection: (String) -> Unit,
    /** Emulators that suit this game's platform. null for apps and shortcuts, which have no emulator. */
    emulatorOptions: List<Emulator>?,
    /** The emulator picked for this game, or null for the platform's. */
    emulatorId: String?,
    installedEmulators: Set<String>,
    onSetEmulator: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember(game.id) { mutableStateOf(game.title) }
    var showPicker by remember { mutableStateOf(false) }
    var showEmulators by remember { mutableStateOf(false) }
    var showCollections by remember { mutableStateOf(false) }
    val otherCollections = collections.filter { it.id != openCollection?.id }
    // The title field only appears after "Rename", so opening this dialog never pops up the keyboard.
    var renaming by remember(game.id) { mutableStateOf(false) }
    val titleFocus = remember { FocusRequester() }
    LaunchedEffect(renaming) { if (renaming) titleFocus.requestFocus() }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            artwork.applyLocal(game, uri)
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (renaming) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().focusRequester(titleFocus),
                    )
                    Text(
                        "Saving a new title looks up artwork for it again, unless you picked the artwork yourself.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
                    )
                } else {
                    DialogAction("Rename: $title") { renaming = true }
                }
                DialogAction(if (favorite) "Remove from favorites" else "Add to favorites") {
                    onToggleFavorite()
                    onDismiss()
                }
                if (openCollection != null && game.id in openCollection.gameIds) {
                    DialogAction("Remove from ${openCollection.name}") {
                        onRemoveFromOpenCollection()
                        onDismiss()
                    }
                }
                val memberOf = otherCollections.filter { game.id in it.gameIds }.map { it.name }
                DialogAction(
                    when {
                        memberOf.isNotEmpty() && openCollection != null -> "Other collections: ${memberOf.joinToString()}"
                        memberOf.isNotEmpty() -> "Collections: ${memberOf.joinToString()}"
                        openCollection != null -> "Add to another collection"
                        else -> "Add to a collection"
                    },
                ) { showCollections = true }
                if (emulatorOptions != null) {
                    val chosen = emulatorOptions.firstOrNull { it.id == emulatorId }
                    DialogAction("Emulator: ${chosen?.name ?: "platform default"}") { showEmulators = true }
                }
                DialogAction("Find artwork online", enabled = artwork.hasKey) { showPicker = true }
                if (!artwork.hasKey) {
                    Text(
                        "Add your SteamGridDB API key in Settings to search for artwork.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
                DialogAction("Choose image from device") { pickImage.launch("image/*") }
                if (game.artworkUri != null) {
                    DialogAction("Remove artwork") {
                        artwork.clear(game)
                        onDismiss()
                    }
                }
                if (onMoveToApps != null) {
                    DialogAction("Move back to Apps page") {
                        onMoveToApps()
                        onDismiss()
                    }
                }
                if (onUninstall != null) {
                    DialogAction("Uninstall app") {
                        onUninstall()
                        onDismiss()
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(title); onDismiss() }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )

    if (showEmulators && emulatorOptions != null) {
        AlertDialog(
            onDismissRequest = { showEmulators = false },
            title = { Text("Emulator for this game") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    ChoiceRow(
                        title = "Platform default",
                        subtitle = "Whatever Settings > Emulators says for this system",
                        selected = emulatorId == null,
                        enabled = true,
                        onClick = { onSetEmulator(null); showEmulators = false; onDismiss() },
                    )
                    emulatorOptions.forEach { emulator ->
                        val isInstalled = emulator.id in installedEmulators
                        ChoiceRow(
                            title = emulator.name,
                            subtitle = if (isInstalled) null else "Not installed",
                            selected = emulatorId == emulator.id,
                            enabled = isInstalled,
                            onClick = { onSetEmulator(emulator.id); showEmulators = false; onDismiss() },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showEmulators = false }) { Text("Close") } },
        )
    }

    if (showCollections) {
        CollectionPickerDialog(
            gameId = game.id,
            gameTitle = game.title,
            collections = otherCollections,
            hidingOpenCollection = openCollection != null,
            onToggle = onSetInCollection,
            onCreate = onCreateCollection,
            onDismiss = { showCollections = false },
        )
    }

    if (showPicker) {
        ArtworkPickerDialog(
            initialQuery = title,
            artwork = artwork,
            onPick = { grid ->
                artwork.apply(game, grid)
                onDismiss()
            },
            onDismiss = { showPicker = false },
        )
    }
}

@Composable
private fun DialogAction(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.fillMaxWidth())
    }
}
