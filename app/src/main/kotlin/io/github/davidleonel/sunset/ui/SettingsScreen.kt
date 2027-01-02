package io.github.davidleonel.sunset.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.davidleonel.sunset.data.BackgroundPalette
import io.github.davidleonel.sunset.data.AppTheme
import io.github.davidleonel.sunset.data.Definitions
import io.github.davidleonel.sunset.data.DefinitionsState
import io.github.davidleonel.sunset.data.EsDeState
import io.github.davidleonel.sunset.data.SavedDetails
import io.github.davidleonel.sunset.data.BackgroundStyle
import io.github.davidleonel.sunset.data.CollectionInfo
import io.github.davidleonel.sunset.data.Emulators
import io.github.davidleonel.sunset.data.AppInfo
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.MenuStyle
import io.github.davidleonel.sunset.data.Platform
import io.github.davidleonel.sunset.data.Platforms
import io.github.davidleonel.sunset.data.RomRoot
import io.github.davidleonel.sunset.data.SortOrder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    romRoots: List<RomRoot>,
    hasAccess: Boolean,
    scanning: Boolean,
    choices: Map<String, String>,
    installed: Set<String>,
    swapAB: Boolean,
    showTitles: Boolean,
    isDefaultHome: Boolean,
    hiddenApps: List<Game>,
    hasApiKey: Boolean,
    artworkStatus: String?,
    appTheme: AppTheme,
    onAppTheme: (AppTheme) -> Unit,
    menuStyle: MenuStyle,
    showDock: Boolean,
    autoHidePlatforms: Boolean,
    onAutoHidePlatforms: (Boolean) -> Unit,
    onRunSetup: () -> Unit,
    onMenuStyle: (MenuStyle) -> Unit,
    onShowDock: (Boolean) -> Unit,
    squareArt: Boolean,
    onSquareArt: (Boolean) -> Unit,
    backgroundStyle: BackgroundStyle,
    backgroundPalette: BackgroundPalette,
    animateBackground: Boolean,
    onBackgroundStyle: (BackgroundStyle) -> Unit,
    onBackgroundPalette: (BackgroundPalette) -> Unit,
    onAnimateBackground: (Boolean) -> Unit,
    onBack: () -> Unit,
    onPickFolder: () -> Unit,
    onRemoveRoot: (RomRoot) -> Unit,
    onRequestAccess: () -> Unit,
    onChangeHomeApp: () -> Unit,
    onUnhideApp: (Game) -> Unit,
    onSetApiKey: (String) -> Unit,
    onFetchArtwork: () -> Unit,
    onRescan: () -> Unit,
    onSelectEmulator: (platformId: String, emulatorId: String?) -> Unit,
    onSwapAB: (Boolean) -> Unit,
    onShowTitles: (Boolean) -> Unit,
    sortOrder: SortOrder,
    onSortOrder: (SortOrder) -> Unit,
    showHints: Boolean,
    onShowHints: (Boolean) -> Unit,
    artBlur: Float,
    artDim: Float,
    onArtBlur: (Float) -> Unit,
    onArtDim: (Float) -> Unit,
    /** An image to preview the artwork background with (null if there is no artwork yet). */
    previewArtwork: String?,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onCopyDebugInfo: () -> Unit,
    collections: List<CollectionInfo>,
    onCreateCollection: (String) -> Unit,
    onRenameCollection: (CollectionInfo, String) -> Unit,
    onDeleteCollection: (CollectionInfo) -> Unit,
    /** This build has Sunset's ScreenScraper developer credentials. */
    screenScraperAvailable: Boolean,
    screenScraperUser: String?,
    onSetScreenScraperAccount: (user: String, password: String) -> Unit,
    gameVideos: Boolean,
    onGameVideos: (Boolean) -> Unit,
    savedDetails: SavedDetails,
    onRefreshSavedDetails: () -> Unit,
    onClearSavedDetails: () -> Unit,
    esDe: EsDeState,
    onEsDeAutomatic: () -> Unit,
    onEsDeOff: () -> Unit,
    onPickEsDeFolder: () -> Unit,
    /** Which emulator and system files of the player's are in use, and what was wrong in them. */
    definitions: DefinitionsState,
    sounds: Boolean,
    onSounds: (Boolean) -> Unit,
    soundVolume: Float,
    onSoundVolume: (Float) -> Unit,
    vibration: Boolean,
    onVibration: (Boolean) -> Unit,
    raUser: String?,
    onSetRaAccount: (user: String, key: String) -> Unit,
) {
    var showAccountDialog by remember { mutableStateOf(false) }
    var showEsDeDialog by remember { mutableStateOf(false) }
    var showRaDialog by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { onRefreshSavedDetails() }
    var showSortDialog by remember { mutableStateOf(false) }
    var showEmulatorStatus by remember { mutableStateOf(false) }
    var showRestoreConfirm by remember { mutableStateOf(false) }
    var dialogPlatform by remember { mutableStateOf<Platform?>(null) }
    var rootToRemove by remember { mutableStateOf<RomRoot?>(null) }
    var showHidden by remember { mutableStateOf(false) }
    var showCollections by remember { mutableStateOf(false) }
    var showKeyDialog by remember { mutableStateOf(false) }
    var showStyleDialog by remember { mutableStateOf(false) }
    var showMenuStyleDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    val retro = LocalRetro.current
    var showShapeDialog by remember { mutableStateOf(false) }
    var showPaletteDialog by remember { mutableStateOf(false) }
    // The rows come in as a wave when the page opens.
    val entrance = rememberEntrance()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { ThemedTitle("Settings", LocalTextStyle.current, LocalContentColor.current) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) { rising(entrance) {
            item { SectionHeader("Library") }
            items(romRoots, key = { it.path }) { root ->
                ListItem(
                    headlineContent = { Text(root.path) },
                    supportingContent = { Text("ROM folder") },
                    trailingContent = {
                        IconButton(onClick = { rootToRemove = root }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove folder")
                        }
                    },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Add ROM folder") },
                    supportingContent = {
                        Text(
                            if (romRoots.isEmpty()) "No folder chosen yet"
                            else "Games from all folders are combined, e.g. internal storage and SD card",
                        )
                    },
                    leadingContent = { Icon(Icons.Default.Add, contentDescription = null) },
                    modifier = Modifier.clickable(onClick = onPickFolder),
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("All files access") },
                    supportingContent = {
                        Text(if (hasAccess) "Granted" else "Not granted. Tap to open the permission page")
                    },
                    modifier = Modifier.clickable(enabled = !hasAccess, onClick = onRequestAccess),
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Rescan library") },
                    supportingContent = { Text("Look for new and removed games") },
                    trailingContent = {
                        if (scanning) {
                            if (retro) RetroLoader() else CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                    },
                    modifier = Modifier.clickable(enabled = !scanning, onClick = onRescan),
                )
            }

            item { SectionHeader("Collections") }
            item {
                ListItem(
                    headlineContent = { Text("Manage collections") },
                    supportingContent = {
                        Text(
                            when (collections.size) {
                                0 -> "None yet. Group games, for example a series like Metroid"
                                1 -> "1 collection. Tap to create, rename or delete"
                                else -> "${collections.size} collections. Tap to create, rename or delete"
                            },
                        )
                    },
                    modifier = Modifier.clickable { showCollections = true },
                )
            }

            item { SectionHeader("Artwork") }
            item {
                ListItem(
                    headlineContent = { Text("SteamGridDB API key") },
                    supportingContent = {
                        Text(if (hasApiKey) "Set. Tap to change or remove it" else "Not set. Needed to fetch artwork (free at steamgriddb.com)")
                    },
                    modifier = Modifier.clickable { showKeyDialog = true },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Fetch artwork now") },
                    supportingContent = { Text(artworkStatus ?: "Look up covers for games that have none, including earlier misses") },
                    trailingContent = {
                        if (artworkStatus != null) {
                            if (retro) RetroLoader() else CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                    },
                    modifier = Modifier.clickable(enabled = hasApiKey && artworkStatus == null, onClick = onFetchArtwork),
                )
            }

            item { SectionHeader("Descriptions and videos") }
            item {
                ListItem(
                    headlineContent = { Text("ES-DE's game data") },
                    supportingContent = {
                        Text(
                            when {
                                esDe.wanted == null -> "Off. Tap to use the descriptions, covers and videos ES-DE downloaded"
                                esDe.folder == null -> "Nothing found in ${esDe.wanted}. Tap to pick ES-DE's folder"
                                else -> "${esDe.folder}: ${esDe.gameLists} ${if (esDe.gameLists == 1) "game list" else "game lists"}, " +
                                    "media for ${esDe.mediaSystems} ${if (esDe.mediaSystems == 1) "system" else "systems"}. Used before ScreenScraper"
                            },
                        )
                    },
                    modifier = Modifier.clickable { showEsDeDialog = true },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("ScreenScraper account") },
                    supportingContent = {
                        Text(
                            when {
                                screenScraperUser != null -> "Signed in as $screenScraperUser. Tap to change or remove"
                                else -> "Not set. A free account at screenscraper.fr gives each game a description and a gameplay video"
                            },
                        )
                    },
                    modifier = Modifier.clickable { showAccountDialog = true },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Play game videos") },
                    supportingContent = {
                        Text("A short clip in the game info (hold a game, then R1). Each is downloaded the first time (a few MB), up to 1 GB is kept")
                    },
                    trailingContent = { Switch(checked = gameVideos, onCheckedChange = null) },
                    modifier = Modifier.clickable { onGameVideos(!gameVideos) },
                )
            }
            item {
                val (games, bytes) = savedDetails
                val nothing = games == 0 && bytes <= 0L
                ListItem(
                    headlineContent = { Text("Saved descriptions and videos") },
                    supportingContent = {
                        Text(
                            if (nothing) "None yet"
                            else "$games ${if (games == 1) "game" else "games"}, videos ${formatBytes(bytes)}. " +
                                "Tap to delete them all (they are fetched again when needed)",
                        )
                    },
                    modifier = Modifier.clickable(enabled = !nothing, onClick = onClearSavedDetails),
                )
            }
            item {
                Text(
                    when {
                        !screenScraperAvailable ->
                            "This build doesn't have Sunset's ScreenScraper developer ID yet, so only ES-DE's descriptions and videos show."
                        else -> "Shown in the game info. The Retro theme's Groups menu style also shows the year, genre and players in the bottom info bar."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            item { SectionHeader("RetroAchievements") }
            item {
                ListItem(
                    headlineContent = { Text("RetroAchievements account") },
                    supportingContent = {
                        Text(
                            if (raUser != null) "Signed in as $raUser. Tap to change or sign out"
                            else "Not set. Sign in to see your achievements for each game in the game info (Groups), and your progress in the bottom info bar",
                        )
                    },
                    modifier = Modifier.clickable { showRaDialog = true },
                )
            }

            item { SectionHeader("Apps") }
            item {
                ListItem(
                    headlineContent = { Text("Default home app") },
                    supportingContent = {
                        Text(
                            if (isDefaultHome) {
                                "Sunset is your home app. Shortcuts from other apps are added to the Apps page."
                            } else {
                                "Not set. Make Sunset your home app so apps like Peanuts Native can add shortcuts."
                            },
                        )
                    },
                    modifier = Modifier.clickable(onClick = onChangeHomeApp),
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Hidden apps") },
                    supportingContent = { Text(if (hiddenApps.isEmpty()) "None" else "${hiddenApps.size} hidden. Tap to show again") },
                    modifier = Modifier.clickable(enabled = hiddenApps.isNotEmpty()) { showHidden = true },
                )
            }

            item { SectionHeader("Theme") }
            item {
                ListItem(
                    headlineContent = { Text("Theme") },
                    supportingContent = { Text(appTheme.label) },
                    modifier = Modifier.clickable { showThemeDialog = true },
                )
            }

            item { SectionHeader("Background") }
            item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .height(120.dp)
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    AppBackground(
                        backgroundStyle, backgroundPalette, animateBackground,
                        artworkUri = previewArtwork, artBlur = artBlur, artDim = artDim,
                    )
                    if (backgroundStyle == BackgroundStyle.NONE) {
                        Text(
                            "No background",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }
            }
            item {
                ListItem(
                    headlineContent = { Text("Style") },
                    supportingContent = { Text(backgroundStyle.title(retro)) },
                    modifier = Modifier.clickable { showStyleDialog = true },
                )
            }
            if (backgroundStyle == BackgroundStyle.ARTWORK) {
                item {
                    ListItem(
                        headlineContent = { Text("Blur") },
                        supportingContent = {
                            Slider(value = artBlur, onValueChange = onArtBlur, valueRange = 0f..1f)
                        },
                        trailingContent = { Text("${(artBlur * 100).toInt()}%") },
                    )
                }
                item {
                    ListItem(
                        headlineContent = { Text("Dimming") },
                        supportingContent = {
                            Slider(value = artDim, onValueChange = onArtDim, valueRange = 0f..1f)
                        },
                        trailingContent = { Text("${(artDim * 100).toInt()}%") },
                    )
                }
                item {
                    Text(
                        if (hasApiKey) "Wide background images are fetched from SteamGridDB automatically. Games without one use their cover."
                        else "Add your SteamGridDB API key (Artwork) to fetch wide background images. Until then the covers are used.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }
            item {
                val enabled = backgroundStyle != BackgroundStyle.NONE && backgroundStyle != BackgroundStyle.ARTWORK
                ListItem(
                    headlineContent = { Text("Colors") },
                    supportingContent = { Text(backgroundPalette.title(retro)) },
                    trailingContent = { PaletteSwatches(backgroundPalette) },
                    modifier = Modifier
                        .alpha(if (enabled) 1f else 0.5f)
                        .clickable(enabled = enabled) { showPaletteDialog = true },
                )
            }
            item {
                // In Retro the game case in focus sways too, whatever the background.
                val canAnimate = retro || backgroundStyle == BackgroundStyle.SHAPES || backgroundStyle == BackgroundStyle.WAVES
                ListItem(
                    headlineContent = { Text("Animations") },
                    supportingContent = {
                        Text(
                            if (retro) "The moving background and the swaying game case. Turn off to save battery."
                            else "Slow drifting background. Turn off to save battery.",
                        )
                    },
                    trailingContent = { Switch(checked = animateBackground, onCheckedChange = null, enabled = canAnimate) },
                    modifier = Modifier
                        .alpha(if (canAnimate) 1f else 0.5f)
                        .clickable(enabled = canAnimate) { onAnimateBackground(!animateBackground) },
                )
            }

            item { SectionHeader("Display & controls") }
            item {
                ListItem(
                    headlineContent = { Text("Menu style") },
                    supportingContent = { Text(menuStyle.label) },
                    modifier = Modifier.clickable { showMenuStyleDialog = true },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Sort order") },
                    supportingContent = { Text(sortOrder.label) },
                    modifier = Modifier.clickable { showSortDialog = true },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Cover shape") },
                    supportingContent = { Text(if (squareArt) "Square (1:1)" else "Portrait (2:3)") },
                    modifier = Modifier.clickable { showShapeDialog = true },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Auto-hide platform switcher") },
                    supportingContent = { Text("Only show the platform pills for a moment after switching with L1 / R1") },
                    trailingContent = { Switch(checked = autoHidePlatforms, onCheckedChange = null) },
                    modifier = Modifier.clickable { onAutoHidePlatforms(!autoHidePlatforms) },
                )
            }
            item {
                val enabled = menuStyle == MenuStyle.TILES
                ListItem(
                    headlineContent = { Text("Show dock") },
                    supportingContent = { Text("Your own apps along the bottom, plus the Apps and Settings buttons. Tiles menu style only. When off, those two go back to the top right.") },
                    trailingContent = { Switch(checked = showDock, onCheckedChange = null, enabled = enabled) },
                    modifier = Modifier
                        .alpha(if (enabled) 1f else 0.5f)
                        .clickable(enabled = enabled) { onShowDock(!showDock) },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Show titles under artwork") },
                    trailingContent = { Switch(checked = showTitles, onCheckedChange = null) },
                    modifier = Modifier.clickable { onShowTitles(!showTitles) },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Show button hints") },
                    supportingContent = { Text("A small row along the bottom of the games view: A launch, X edit, L1 / R1 platform ...") },
                    trailingContent = { Switch(checked = showHints, onCheckedChange = null) },
                    modifier = Modifier.clickable { onShowHints(!showHints) },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Swap A and B buttons") },
                    supportingContent = { Text("A confirms by default. Turn on if your device's A/B are swapped.") },
                    trailingContent = { Switch(checked = swapAB, onCheckedChange = null) },
                    modifier = Modifier.clickable { onSwapAB(!swapAB) },
                )
            }

            item { SectionHeader("Sounds & vibration") }
            item {
                ListItem(
                    headlineContent = { Text("Menu sounds") },
                    supportingContent = {
                        Text(if (retro) "8-bit blips as you move, pick and go back, and a jingle when a game starts" else "Soft ticks as you move, pick and go back")
                    },
                    trailingContent = { Switch(checked = sounds, onCheckedChange = null) },
                    modifier = Modifier.clickable { onSounds(!sounds) },
                )
            }
            if (sounds) {
                item {
                    ListItem(
                        headlineContent = { Text("Sound volume") },
                        supportingContent = {
                            Slider(
                                value = soundVolume,
                                onValueChange = onSoundVolume,
                                valueRange = 0.1f..1f,
                                // A sample at the new level.
                                onValueChangeFinished = { Feedback.play(Cue.SELECT) },
                            )
                        },
                        trailingContent = { Text("${(soundVolume * 100).toInt()}%") },
                    )
                }
            }
            item {
                ListItem(
                    headlineContent = { Text("Vibration") },
                    supportingContent = { Text("A short buzz with each sound, if the device can vibrate") },
                    trailingContent = { Switch(checked = vibration, onCheckedChange = null) },
                    modifier = Modifier.clickable { onVibration(!vibration) },
                )
            }

            item { SectionHeader("Emulators") }
            item {
                ListItem(
                    headlineContent = { Text("Emulator status") },
                    supportingContent = {
                        Text("${Emulators.all.count { it.id in installed }} of ${Emulators.all.size} known emulators installed. Tap for details")
                    },
                    modifier = Modifier.clickable { showEmulatorStatus = true },
                )
            }
            item {
                // The emulators and systems can be changed without a new build (see Definitions).
                val files = definitions.userFiles.map { it.substringAfterLast('/') }
                ListItem(
                    headlineContent = { Text("Emulator and system files") },
                    supportingContent = {
                        Text(
                            buildString {
                                append(
                                    if (files.isEmpty()) "Built-in. To change a launch or add an emulator, put emulators.json or platforms.json in ${Definitions.userFolder.path}"
                                    else "Built-in, changed by your ${files.joinToString(" and ")} in ${Definitions.userFolder.path}",
                                )
                                definitions.problems.forEach { append("\n").append(it) }
                            },
                            color = if (definitions.problems.isEmpty()) Color.Unspecified else MaterialTheme.colorScheme.error,
                        )
                    },
                )
            }
            // Recompa's ports are apps of their own, so there is no emulator to pick for them.
            items(Platforms.all.filter { it.emulators.isNotEmpty() }, key = { it.id }) { platform ->
                val emulator = Emulators.resolve(platform, choices, installed)
                val explicit = choices[platform.id] != null
                ListItem(
                    headlineContent = { Text(platform.name) },
                    supportingContent = {
                        Text(
                            when {
                                emulator == null -> "No emulator installed"
                                explicit -> emulator.name
                                else -> "${emulator.name} (automatic)"
                            },
                        )
                    },
                    modifier = Modifier.clickable { dialogPlatform = platform },
                )
            }

            item { SectionHeader("Backup") }
            item {
                ListItem(
                    headlineContent = { Text("Back up to a file") },
                    supportingContent = { Text("Library edits, favorites, dock, settings and artwork in one ZIP file. The API key is not included") },
                    modifier = Modifier.clickable(onClick = onBackup),
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Restore from a file") },
                    supportingContent = { Text("Replaces your current library and settings with a backup") },
                    modifier = Modifier.clickable { showRestoreConfirm = true },
                )
            }

            item { SectionHeader("About") }
            item {
                ListItem(
                    headlineContent = { Text("Run setup again") },
                    supportingContent = { Text("Walk through the first-run choices with previews") },
                    modifier = Modifier.clickable(onClick = onRunSetup),
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Sunset") },
                    supportingContent = { Text("Version ${AppInfo.VERSION}") },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Copy debug info") },
                    supportingContent = { Text("Versions, emulators, settings and the recent log, as text for a bug report") },
                    modifier = Modifier.clickable(onClick = onCopyDebugInfo),
                )
            }
        } }
    }

    rootToRemove?.let { root ->
        AlertDialog(
            onDismissRequest = { rootToRemove = null },
            title = { Text("Remove folder?") },
            text = {
                Text("${root.path}\n\nIts games disappear from the library, including any renamed titles. Your files are not touched.")
            },
            confirmButton = {
                TextButton(onClick = { onRemoveRoot(root); rootToRemove = null }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { rootToRemove = null }) { Text("Cancel") } },
        )
    }

    if (showKeyDialog) {
        var keyText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showKeyDialog = false },
            title = { Text("SteamGridDB API key") },
            text = {
                Column {
                    Text(
                        "Create a free account at steamgriddb.com, open your profile preferences and copy the API key. " +
                            "Paste it here (long-press the field). Leave it empty and save to remove the key.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = keyText,
                        onValueChange = { keyText = it },
                        label = { Text("API key") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { onSetApiKey(keyText); showKeyDialog = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showKeyDialog = false }) { Text("Cancel") } },
        )
    }

    if (showAccountDialog) {
        var userText by remember { mutableStateOf(screenScraperUser.orEmpty()) }
        var passwordText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAccountDialog = false },
            title = { Text("ScreenScraper account") },
            text = {
                Column {
                    Text(
                        "Sign up for free at screenscraper.fr and enter the same username and password here. " +
                            "Your account gives you your own daily limit. The password stays on this device and isn't in backups. " +
                            "Leave the username empty and save to remove the account.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = userText,
                        onValueChange = { userText = it },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    )
                    OutlinedTextField(
                        value = passwordText,
                        onValueChange = { passwordText = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { onSetScreenScraperAccount(userText, passwordText); showAccountDialog = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAccountDialog = false }) { Text("Cancel") } },
        )
    }

    if (showRaDialog) {
        var userText by remember { mutableStateOf(raUser.orEmpty()) }
        var keyText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRaDialog = false },
            title = { Text("RetroAchievements account") },
            text = {
                Column {
                    Text(
                        "Enter your RetroAchievements user name and your web API key: on retroachievements.org, open " +
                            "Settings, then Keys, and copy the Web API Key. Sunset only reads your progress with it. The key stays " +
                            "on this device and isn't in backups. Leave the user name empty and save to sign out.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = userText,
                        onValueChange = { userText = it },
                        label = { Text("User name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    )
                    OutlinedTextField(
                        value = keyText,
                        onValueChange = { keyText = it },
                        label = { Text("Web API key") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { onSetRaAccount(userText, keyText); showRaDialog = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showRaDialog = false }) { Text("Cancel") } },
        )
    }

    if (showCollections) {
        ManageCollectionsDialog(
            collections = collections,
            onCreate = onCreateCollection,
            onRename = onRenameCollection,
            onDelete = onDeleteCollection,
            onDismiss = { showCollections = false },
        )
    }

    if (showHidden) {
        AlertDialog(
            onDismissRequest = { showHidden = false },
            title = { Text("Hidden apps") },
            text = {
                LazyColumn {
                    items(hiddenApps, key = { it.id }) { app ->
                        ListItem(
                            headlineContent = { Text(app.title) },
                            supportingContent = { Text("Tap to show on the Apps page again") },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { onUnhideApp(app) },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showHidden = false }) { Text("Close") } },
        )
    }

    if (showSortDialog) {
        AlertDialog(
            onDismissRequest = { showSortDialog = false },
            title = { Text("Sort order") },
            text = {
                Column {
                    SortOrder.values().forEach { order ->
                        ChoiceRow(
                            title = order.label,
                            subtitle = order.description,
                            selected = sortOrder == order,
                            enabled = true,
                            onClick = { onSortOrder(order); showSortDialog = false },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSortDialog = false }) { Text("Close") } },
        )
    }

    if (showRestoreConfirm) {
        AlertDialog(
            onDismissRequest = { showRestoreConfirm = false },
            title = { Text("Restore backup?") },
            text = {
                Text(
                    "Your current library, favorites, dock and settings are replaced by the ones in the backup. " +
                        "Your SteamGridDB key stays. After a reinstall, add your ROM folders again once so emulators can open the games.",
                )
            },
            confirmButton = {
                TextButton(onClick = { showRestoreConfirm = false; onRestore() }) { Text("Choose file") }
            },
            dismissButton = { TextButton(onClick = { showRestoreConfirm = false }) { Text("Cancel") } },
        )
    }

    if (showEmulatorStatus) {
        AlertDialog(
            onDismissRequest = { showEmulatorStatus = false },
            title = { Text("Emulator status") },
            text = {
                LazyColumn {
                    items(Emulators.all, key = { it.id }) { emulator ->
                        val isInstalled = emulator.id in installed
                        val usedFor = Platforms.all
                            .filter { Emulators.resolve(it, choices, installed)?.id == emulator.id }
                            .joinToString { it.name }
                        val supports = Platforms.all.filter { emulator.id in it.emulators }.joinToString { it.name }
                        ListItem(
                            headlineContent = { Text(emulator.name) },
                            supportingContent = {
                                Text(
                                    when {
                                        !isInstalled -> "Not installed. Supports: $supports"
                                        usedFor.isEmpty() -> "Installed, but another emulator is used for: $supports"
                                        else -> "Installed. Used for: $usedFor"
                                    },
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showEmulatorStatus = false }) { Text("Close") } },
        )
    }

    if (showShapeDialog) {
        AlertDialog(
            onDismissRequest = { showShapeDialog = false },
            title = { Text("Cover shape") },
            text = {
                Column {
                    listOf(false, true).forEach { square ->
                        ChoiceRow(
                            title = if (square) "Square (1:1)" else "Portrait (2:3)",
                            subtitle = if (square) "Only square covers are fetched" else "Box-art style covers",
                            selected = squareArt == square,
                            enabled = true,
                            onClick = { onSquareArt(square); showShapeDialog = false },
                        )
                    }
                    Text(
                        "Changing it looks up covers again with SteamGridDB. Covers you picked yourself are kept.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showShapeDialog = false }) { Text("Close") } },
        )
    }

    if (showEsDeDialog) {
        val custom = esDe.wanted != null && !esDe.automatic
        AlertDialog(
            onDismissRequest = { showEsDeDialog = false },
            title = { Text("ES-DE's game data") },
            text = {
                Column {
                    ChoiceRow(
                        title = "Automatic",
                        subtitle = "The ES-DE folder on internal storage",
                        selected = esDe.automatic,
                        enabled = true,
                        onClick = { onEsDeAutomatic(); showEsDeDialog = false },
                    )
                    ChoiceRow(
                        title = "Choose the folder",
                        subtitle = if (custom) esDe.wanted else "Where ES-DE keeps its gamelists and downloaded_media",
                        selected = custom,
                        enabled = true,
                        onClick = { onPickEsDeFolder(); showEsDeDialog = false },
                    )
                    ChoiceRow(
                        title = "Off",
                        subtitle = "Don't use ES-DE's data",
                        selected = esDe.wanted == null,
                        enabled = true,
                        onClick = { onEsDeOff(); showEsDeDialog = false },
                    )
                    Text(
                        "Sunset reads ES-DE's files where they are, without copying them: each game's description and facts, " +
                            "and its cover, back cover, disc, fan art, video and manual. Games ES-DE has nothing for are looked up on ScreenScraper.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showEsDeDialog = false }) { Text("Close") } },
        )
    }

    if (showMenuStyleDialog) {
        AlertDialog(
            onDismissRequest = { showMenuStyleDialog = false },
            title = { Text("Menu style") },
            text = {
                Column {
                    MenuStyle.values().forEach { style ->
                        ChoiceRow(
                            title = style.label,
                            subtitle = when (style) {
                                MenuStyle.CAROUSEL -> "One game in the centre, the others slide past it"
                                MenuStyle.TILES -> "A row of tiles with an outline on the selected one, plus an app dock"
                                MenuStyle.GROUPS -> "One console at a time, up and down to switch, with a menu to switch views"
                            },
                            selected = menuStyle == style,
                            enabled = true,
                            onClick = { onMenuStyle(style); showMenuStyleDialog = false },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMenuStyleDialog = false }) { Text("Close") } },
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("Theme") },
            text = {
                Column {
                    AppTheme.entries.forEach { theme ->
                        ChoiceRow(
                            title = theme.label,
                            subtitle = when (theme) {
                                AppTheme.MODERN -> "Material You: your wallpaper's colors, rounded shapes, the system font"
                                AppTheme.RETRO -> "Pixel fonts, warm 70s colors, pixel corners and pixel-art backgrounds"
                            },
                            selected = appTheme == theme,
                            enabled = true,
                            onClick = { onAppTheme(theme); showThemeDialog = false },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showThemeDialog = false }) { Text("Close") } },
        )
    }

    if (showStyleDialog) {
        AlertDialog(
            onDismissRequest = { showStyleDialog = false },
            title = { Text("Background style") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    BackgroundStyle.values().forEach { style ->
                        ChoiceRow(
                            title = style.title(retro),
                            subtitle = style.description(retro),
                            selected = backgroundStyle == style,
                            enabled = true,
                            onClick = { onBackgroundStyle(style); showStyleDialog = false },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showStyleDialog = false }) { Text("Close") } },
        )
    }

    if (showPaletteDialog) {
        AlertDialog(
            onDismissRequest = { showPaletteDialog = false },
            title = { Text("Background colors") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    BackgroundPalette.values().forEach { palette ->
                        ChoiceRow(
                            title = palette.title(retro),
                            subtitle = when {
                                palette != BackgroundPalette.DEVICE -> null
                                retro -> "Butter yellow, teal and marigold, like the rest of the Retro theme"
                                else -> "Follows your wallpaper colors"
                            },
                            selected = backgroundPalette == palette,
                            enabled = true,
                            trailing = { PaletteSwatches(palette) },
                            onClick = { onBackgroundPalette(palette); showPaletteDialog = false },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPaletteDialog = false }) { Text("Close") } },
        )
    }

    dialogPlatform?.let { platform ->
        EmulatorDialog(
            platform = platform,
            selectedId = choices[platform.id],
            installed = installed,
            onSelect = { onSelectEmulator(platform.id, it); dialogPlatform = null },
            onDismiss = { dialogPlatform = null },
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 4.dp),
    )
}

@Composable
private fun EmulatorDialog(
    platform: Platform,
    selectedId: String?,
    installed: Set<String>,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(platform.name) },
        text = {
            Column {
                ChoiceRow(
                    title = "Automatic",
                    subtitle = "First installed emulator",
                    selected = selectedId == null,
                    enabled = true,
                    onClick = { onSelect(null) },
                )
                Emulators.candidates(platform).forEach { emulator ->
                    val isInstalled = emulator.id in installed
                    ChoiceRow(
                        title = emulator.name,
                        subtitle = if (isInstalled) null else "Not installed",
                        selected = selectedId == emulator.id,
                        enabled = isInstalled,
                        onClick = { onSelect(emulator.id) },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
internal fun ChoiceRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

/** "340 MB", "1.2 GB". */
private fun formatBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "${bytes shr 20} MB"
    bytes <= 0L -> "0 MB"
    else -> "${(bytes shr 10).coerceAtLeast(1)} KB"
}

/** Three small dots showing the accent colours of a palette. */
@Composable
private fun PaletteSwatches(palette: BackgroundPalette) {
    val retro = LocalRetro.current
    val colors = backgroundColors(palette, MaterialTheme.colorScheme, darkLook(), retro)
    // Square pixel swatches in the Retro theme, round dots otherwise.
    val shape = if (retro) PixelShape(2.dp, 1) else CircleShape
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        colors.accents.take(3).forEach { color ->
            Box(
                Modifier
                    .size(20.dp)
                    .clip(shape)
                    .background(color)
                    .border(1.5.dp, MaterialTheme.colorScheme.surface, shape),
            )
        }
    }
}
