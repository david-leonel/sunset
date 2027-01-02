package io.github.davidleonel.sunset.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.davidleonel.sunset.data.AppTheme
import io.github.davidleonel.sunset.data.BackgroundStyle
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameMedia
import io.github.davidleonel.sunset.data.MenuStyle
import io.github.davidleonel.sunset.viewmodel.RootViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private enum class Screen { Games, Apps, Settings, Setup }

/**
 * The window: the background, the screen showing (each from its route, with its own view model),
 * the launch animation over all of them, and the messages.
 */
@Composable
fun SunsetRoot(vm: RootViewModel = viewModel()) {
    var screen by rememberSaveable { mutableStateOf(Screen.Games) }
    // The view picked in the Groups menu style's top bar. Starts on Home every time the app starts.
    var libraryView by rememberSaveable { mutableStateOf(LibraryView.HOME) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val settings by vm.settings.collectAsStateWithLifecycle()
    val entries by vm.games.collectAsStateWithLifecycle()

    // The image behind the games: the one in focus (reported by the games view), or the first one
    // there is, so the Apps page and the previews in Settings and Setup have something to show.
    var focusedArtwork by remember { mutableStateOf<String?>(null) }
    val previewArtwork = focusedArtwork ?: inGamesFirstArtwork(entries)

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResume() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    // The Groups menu style replaces Android's status bar with its status button, so the bar stays
    // hidden on every screen (Settings, the Apps page, the setup) instead of coming back with them.
    if (settings.menuStyle == MenuStyle.GROUPS) HideStatusBar()

    // Home, while Sunset is the home app: back to the games view, on its Home view in the Groups
    // style. The games screens close their own overlays on the same count. The setup isn't left this
    // way (it shows until it is done).
    val homePresses by vm.homePresses.collectAsStateWithLifecycle()
    LaunchedEffect(homePresses) {
        if (homePresses > 0) {
            screen = Screen.Games
            libraryView = LibraryView.HOME
        }
    }

    // This app can be the home screen, so "back" must never close it.
    BackHandler { if (screen != Screen.Games) screen = Screen.Games }

    // Launch animation: the screen goes black first, then the emulator is started. If we are still
    // here a moment later the launch failed (the message says why), so the launcher comes back.
    var launching by remember { mutableStateOf(false) }
    var launchingGame by remember { mutableStateOf<Game?>(null) }
    // Retro: the case flies out and the screen dissolves first, so the emulator starts a little later.
    val launchDelay = if (settings.appTheme == AppTheme.RETRO) 650L else 300L
    fun launchWithAnimation(game: Game) {
        if (launching) return
        Feedback.play(Cue.LAUNCH)
        launchingGame = game
        launching = true
        scope.launch {
            delay(launchDelay)
            vm.launch(game)
            delay(2500)
            launching = false
        }
    }
    // Once the game's window has taken over there is nothing left to cover.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { launching = false }
    BackHandler(enabled = launching) { }

    // After a cold start (for example when Android ended the launcher while a heavy game ran) the
    // screen stays black until the first covers are read, then fades in. If the process is still
    // warm (rotation, theme change) there is nothing to wait for.
    var coversReady by remember { mutableStateOf(CoverCache.isWarm()) }
    LaunchedEffect(entries) {
        val list = entries ?: return@LaunchedEffect
        val covers = list.filter { it.inGames }.mapNotNull { it.artworkUri }
        if (!coversReady) {
            withTimeoutOrNull(1500) { CoverCache.preload(covers.take(14)) }
            coversReady = true
        }
        CoverCache.preload(covers.take(80))
    }

    // The colour of the selected palette, used for the tile outline and the dock. Without a
    // background the plain device colours apply.
    val darkTheme = darkLook()
    val scheme = MaterialTheme.colorScheme
    val accent = if (settings.backgroundStyle == BackgroundStyle.NONE || settings.backgroundStyle == BackgroundStyle.ARTWORK) scheme.primary
    else paletteAccent(settings.backgroundPalette, scheme, darkTheme, LocalRetro.current)

    // Surface provides the default text/icon colour (onSurface); without it they are black.
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Box(Modifier.fillMaxSize()) {
            // The first run always starts with the setup, whatever screen was remembered.
            val visible = if (!settings.setupDone) Screen.Setup else screen
            // Settings and the setup stay plain so text and previews remain easy to read.
            if (visible != Screen.Settings && visible != Screen.Setup) {
                AppBackground(
                    settings.backgroundStyle, settings.backgroundPalette, settings.animateBackground,
                    artworkUri = previewArtwork, artBlur = settings.artBlur, artDim = settings.artDim,
                )
            }
            // The screens can tell whether the start-up curtain still covers them.
            CompositionLocalProvider(LocalCurtainUp provides !coversReady) {
                Crossfade(targetState = visible, label = "screen") { current ->
                    when (current) {
                        Screen.Games -> GamesRoute(
                            libraryView = libraryView,
                            onViewChange = { libraryView = it },
                            accent = accent,
                            homePresses = homePresses,
                            onLaunch = { launchWithAnimation(it) },
                            onFocusedArtwork = { focusedArtwork = it },
                            onOpenApps = { screen = Screen.Apps },
                            onOpenSettings = { screen = Screen.Settings },
                        )
                        Screen.Apps -> AppsRoute(
                            onBack = { screen = Screen.Games },
                            onOpenSettings = { screen = Screen.Settings },
                        )
                        Screen.Setup -> SetupRoute(
                            previewArtwork = previewArtwork,
                            onFinished = { screen = Screen.Games },
                        )
                        Screen.Settings -> SettingsRoute(
                            previewArtwork = previewArtwork,
                            onBack = { screen = Screen.Games },
                            onRunSetup = { screen = Screen.Setup },
                            onMessage = { scope.launch { snackbar.showSnackbar(it) } },
                        )
                    }
                }
            }
            if (LocalRetro.current) {
                RetroLaunchOverlay(
                    active = launching,
                    game = launchingGame,
                    discPhoto = { vm.cachedMedia(it, GameMedia.DISC) },
                )
            } else {
                LaunchOverlay(active = launching)
            }
            BootCurtain(visible = !coversReady)
            SnackbarHost(
                snackbar,
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
            )
        }
    }
}

/** The first hero image or cover in the games view, used when nothing is in focus yet. */
private fun inGamesFirstArtwork(entries: List<Game>?): String? =
    entries?.firstNotNullOfOrNull { game -> if (game.inGames) game.heroUri ?: game.artworkUri else null }
