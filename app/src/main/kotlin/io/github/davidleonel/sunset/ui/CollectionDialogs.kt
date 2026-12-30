package io.github.davidleonel.sunset.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.davidleonel.sunset.data.CollectionInfo

/**
 * Puts one game in or out of collections. Each tick takes effect straight away; "New collection"
 * creates one with this game already in it.
 */
@Composable
fun CollectionPickerDialog(
    gameId: Long,
    gameTitle: String,
    collections: List<CollectionInfo>,
    /** True when the collection being browsed was left out of [collections]. Only changes the wording. */
    hidingOpenCollection: Boolean,
    onToggle: (collectionId: Long, inCollection: Boolean) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Collections", maxLines = 1) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    gameTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                Text(
                    when {
                        collections.isNotEmpty() -> "Tick to add, untick to remove."
                        hidingOpenCollection -> "No other collections yet."
                        else -> "No collections yet. Make one for a series, for example \"Metroid\"."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                collections.forEach { collection ->
                    val checked = gameId in collection.gameIds
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .toggleable(value = checked, role = Role.Checkbox) { onToggle(collection.id, it) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null)
                        Spacer(Modifier.width(12.dp))
                        Text(collection.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { creating = true }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.padding(horizontal = 12.dp))
                    Text("New collection", style = MaterialTheme.typography.bodyLarge)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )

    if (creating) {
        CollectionNameDialog(
            title = "New collection",
            initial = "",
            confirmLabel = "Create",
            onConfirm = { onCreate(it); creating = false },
            onDismiss = { creating = false },
        )
    }
}

/** Asks for a collection name (new or renamed). */
@Composable
fun CollectionNameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try {
            focus.requestFocus()
        } catch (e: IllegalStateException) {
            // The field isn't attached yet; the user can tap it.
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                placeholder = { Text("Metroid") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onConfirm(name) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Settings > Collections: create, rename and delete collections. */
@Composable
fun ManageCollectionsDialog(
    collections: List<CollectionInfo>,
    onCreate: (String) -> Unit,
    onRename: (CollectionInfo, String) -> Unit,
    onDelete: (CollectionInfo) -> Unit,
    onDismiss: () -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var renaming by remember { mutableStateOf<CollectionInfo?>(null) }
    var deleting by remember { mutableStateOf<CollectionInfo?>(null) }
    // Looked up by id, so the dialog shows the current name and count after a change.
    val selected = collections.firstOrNull { it.id == selectedId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Collections") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (collections.isEmpty()) {
                    Text(
                        "No collections yet. Create one here, then add games to it from their edit menu (X or long-press).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
                collections.forEach { collection ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { selectedId = collection.id }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text(collection.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            gameCount(collection.gameIds.size),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { creating = true }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.padding(horizontal = 12.dp))
                    Text("New collection", style = MaterialTheme.typography.bodyLarge)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )

    selected?.let { collection ->
        AlertDialog(
            onDismissRequest = { selectedId = null },
            title = { Text(collection.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        gameCount(collection.gameIds.size) + ". To add or remove games, edit a game (X or long-press) and choose Collections.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    TextButton(onClick = { renaming = collection; selectedId = null }) { Text("Rename") }
                    TextButton(onClick = { deleting = collection; selectedId = null }) { Text("Delete") }
                }
            },
            confirmButton = { TextButton(onClick = { selectedId = null }) { Text("Close") } },
        )
    }

    if (creating) {
        CollectionNameDialog(
            title = "New collection",
            initial = "",
            confirmLabel = "Create",
            onConfirm = { onCreate(it); creating = false },
            onDismiss = { creating = false },
        )
    }

    renaming?.let { collection ->
        CollectionNameDialog(
            title = "Rename collection",
            initial = collection.name,
            confirmLabel = "Save",
            onConfirm = { onRename(collection, it); renaming = null },
            onDismiss = { renaming = null },
        )
    }

    deleting?.let { collection ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete \"${collection.name}\"?") },
            text = { Text("The collection is removed. Its games stay in your library.") },
            confirmButton = { TextButton(onClick = { onDelete(collection); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

private fun gameCount(count: Int): String = if (count == 1) "1 game" else "$count games"
