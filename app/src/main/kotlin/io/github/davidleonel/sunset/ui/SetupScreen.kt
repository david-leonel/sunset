package io.github.davidleonel.sunset.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import io.github.davidleonel.sunset.data.AppTheme
import io.github.davidleonel.sunset.data.BackgroundPalette
import io.github.davidleonel.sunset.data.BackgroundStyle
import io.github.davidleonel.sunset.data.MenuStyle
import io.github.davidleonel.sunset.data.RomRoot
import io.github.davidleonel.sunset.data.SortOrder

private enum class Step { Welcome, Theme, Menu, Titles, Shape, Sort, Platforms, Hints, Background, ArtBackdrop, Colors, Access, Folders, Artwork, Done }

/**
 * First-run setup: one question per page, each with small live previews. Choices are saved
 * straight away, so leaving early (Skip) keeps whatever was picked so far. It can be run again
 * from Settings, in which case [canExit] lets the back button leave it.
 */
@Composable
fun SetupScreen(
    appTheme: AppTheme,
    onAppTheme: (AppTheme) -> Unit,
    animateBackground: Boolean,
    menuStyle: MenuStyle,
    showTitles: Boolean,
    autoHidePlatforms: Boolean,
    squareArt: Boolean,
    backgroundStyle: BackgroundStyle,
    backgroundPalette: BackgroundPalette,
    sortOrder: SortOrder,
    showHints: Boolean,
    artBlur: Float,
    artDim: Float,
    /** An image to preview the artwork background with (null if there is no artwork yet). */
    previewArtwork: String?,
    onSortOrder: (SortOrder) -> Unit,
    onShowHints: (Boolean) -> Unit,
    onArtBlur: (Float) -> Unit,
    onArtDim: (Float) -> Unit,
    hasAccess: Boolean,
    romRoots: List<RomRoot>,
    hasApiKey: Boolean,
    canExit: Boolean,
    onMenuStyle: (MenuStyle) -> Unit,
    onShowTitles: (Boolean) -> Unit,
    onAutoHidePlatforms: (Boolean) -> Unit,
    onSquareArt: (Boolean) -> Unit,
    onBackgroundStyle: (BackgroundStyle) -> Unit,
    onBackgroundPalette: (BackgroundPalette) -> Unit,
    onRequestAccess: () -> Unit,
    onPickFolder: () -> Unit,
    onSetApiKey: (String) -> Unit,
    onFinish: () -> Unit,
) {
    // The colour page only makes sense for the drawn backgrounds, the blur page only for game artwork.
    val steps = remember(backgroundStyle) {
        val drawn = backgroundStyle == BackgroundStyle.GRADIENT || backgroundStyle == BackgroundStyle.SHAPES ||
            backgroundStyle == BackgroundStyle.WAVES
        Step.values().filter {
            when (it) {
                Step.Colors -> drawn
                Step.ArtBackdrop -> backgroundStyle == BackgroundStyle.ARTWORK
                else -> true
            }
        }
    }
    val retro = LocalRetro.current
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    val index = stepIndex.coerceIn(0, steps.lastIndex)
    val step = steps[index]
    val isLast = index == steps.lastIndex

    fun next() { if (isLast) onFinish() else stepIndex = index + 1 }
    fun back() { if (index > 0) stepIndex = index - 1 }

    BackHandler(enabled = index > 0) { back() }
    BackHandler(enabled = index == 0 && canExit) { onFinish() }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            steps.forEachIndexed { i, _ ->
                Box(
                    Modifier
                        .padding(end = 6.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (i <= index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                )
            }
            Spacer(Modifier.weight(1f))
            if (!isLast) {
                TextButton(onClick = onFinish) { Text(if (canExit) "Cancel" else "Skip setup") }
            }
        }

        // Re-created per step so every page starts scrolled to the top.
        key(step) {
          BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // The room left for the cards: the page height minus the heading, measured below.
            val pageHeight = maxHeight
            var headerPx by remember { mutableStateOf(0) }
            val density = LocalDensity.current
            val cardsHeight = (pageHeight - with(density) { headerPx.toDp() }).coerceAtLeast(120.dp)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            ) {
                val (title, description) = pageText(step)
                val entrance = rememberEntrance()
                Column(Modifier.onSizeChanged { headerPx = it.height }) {
                    ThemedTitle(title, MaterialTheme.typography.headlineMedium, LocalContentColor.current, maxLines = 2)
                    Text(
                        description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, bottom = 16.dp).riseInPlace(entrance, distance = 16.dp),
                    )
                }
                when (step) {
                    Step.Welcome, Step.Done -> Unit

                    // Each card is drawn in its own theme, so both can be compared side by side.
                    Step.Theme -> OptionCards(
                        availableHeight = cardsHeight,
                        options = AppTheme.entries,
                        selected = appTheme,
                        onSelect = onAppTheme,
                        label = { it.label },
                    ) { option, isSelected ->
                        SunsetTheme(option) {
                            ThemePreview(
                                backgroundStyle, backgroundPalette, animated = isSelected && animateBackground,
                                artworkUri = previewArtwork, artBlur = artBlur, artDim = artDim,
                            )
                        }
                    }

                    Step.Menu -> OptionCards(
                        availableHeight = cardsHeight,
                        options = MenuStyle.values().toList(),
                        selected = menuStyle,
                        onSelect = onMenuStyle,
                        label = { it.label },
                    ) { option, _ ->
                        when (option) {
                            MenuStyle.CAROUSEL -> CarouselPreview()
                            MenuStyle.TILES -> TilesPreview()
                            MenuStyle.GROUPS -> GroupsPreview()
                        }
                    }

                    Step.Titles -> OptionCards(
                        availableHeight = cardsHeight,
                        options = listOf(true, false),
                        selected = showTitles,
                        onSelect = onShowTitles,
                        label = { if (it) "Show titles" else "Artwork only" },
                    ) { option, _ -> TitlesPreview(option) }

                    Step.Shape -> OptionCards(
                        availableHeight = cardsHeight,
                        options = listOf(false, true),
                        selected = squareArt,
                        onSelect = onSquareArt,
                        label = { if (it) "Square (1:1)" else "Portrait (2:3)" },
                    ) { option, _ -> ShapePreview(square = option) }

                    Step.Sort -> OptionCards(
                        availableHeight = cardsHeight,
                        options = SortOrder.values().toList(),
                        selected = sortOrder,
                        onSelect = onSortOrder,
                        label = { it.label },
                    ) { option, _ -> SortPreview(option) }

                    Step.Hints -> OptionCards(
                        availableHeight = cardsHeight,
                        options = listOf(true, false),
                        selected = showHints,
                        onSelect = onShowHints,
                        label = { if (it) "Show hints" else "No hints" },
                    ) { option, _ -> HintsPreview(option) }

                    Step.Platforms -> OptionCards(
                        availableHeight = cardsHeight,
                        options = listOf(false, true),
                        selected = autoHidePlatforms,
                        onSelect = onAutoHidePlatforms,
                        label = { if (it) "Hide until I switch" else "Always visible" },
                    ) { option, _ -> PlatformsPreview(hidden = option) }

                    Step.Background -> OptionCards(
                        availableHeight = cardsHeight,
                        options = BackgroundStyle.values().toList(),
                        selected = backgroundStyle,
                        onSelect = onBackgroundStyle,
                        label = { it.title(retro) },
                    ) { option, isSelected ->
                        if (option == BackgroundStyle.NONE) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("Plain", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            AppBackground(
                                option, backgroundPalette, animated = isSelected,
                                artworkUri = previewArtwork, artBlur = artBlur, artDim = artDim,
                            )
                        }
                    }

                    Step.ArtBackdrop -> {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height((cardsHeight - 190.dp).coerceIn(90.dp, 220.dp))
                                .clip(MaterialTheme.shapes.large),
                        ) {
                            ArtworkBackdrop(previewArtwork, artBlur, artDim)
                            Row(
                                Modifier.fillMaxSize().padding(vertical = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val side = MaterialTheme.colorScheme.surfaceContainerHighest
                                MiniCover(Modifier.fillMaxHeight(0.7f).aspectRatio(2f / 3f, matchHeightConstraintsFirst = true), side)
                                MiniCover(
                                    Modifier.fillMaxHeight(0.9f).aspectRatio(2f / 3f, matchHeightConstraintsFirst = true),
                                    MaterialTheme.colorScheme.primaryContainer,
                                )
                                MiniCover(Modifier.fillMaxHeight(0.7f).aspectRatio(2f / 3f, matchHeightConstraintsFirst = true), side)
                            }
                        }
                        Text("Blur", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                        Slider(value = artBlur, onValueChange = onArtBlur, valueRange = 0f..1f)
                        Text("Dimming", style = MaterialTheme.typography.titleSmall)
                        Slider(value = artDim, onValueChange = onArtDim, valueRange = 0f..1f)
                        Text(
                            if (hasApiKey) "Wide background images are fetched automatically. Games without one use their cover."
                            else "Wide background images come from SteamGridDB once you add your API key in a later step. Until then the covers are used.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }

                    Step.Colors -> OptionCards(
                        availableHeight = cardsHeight,
                        options = BackgroundPalette.values().toList(),
                        selected = backgroundPalette,
                        onSelect = onBackgroundPalette,
                        label = { if (it == BackgroundPalette.DEVICE) (if (retro) "Theme colors" else "Device colors") else it.label },
                    ) { option, isSelected ->
                        AppBackground(backgroundStyle, option, animated = isSelected)
                    }

                    Step.Access -> {
                        StatusRow(
                            done = hasAccess,
                            text = if (hasAccess) "All files access is granted" else "All files access is not granted yet",
                        )
                        if (!hasAccess) {
                            Button(onClick = onRequestAccess, modifier = Modifier.padding(top = 16.dp)) {
                                Text("Open permission settings")
                            }
                            Text(
                                "Allow it there, then come back with the back button.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }

                    Step.Folders -> {
                        romRoots.forEach { root -> StatusRow(done = true, text = root.path) }
                        OutlinedButton(onClick = onPickFolder, modifier = Modifier.padding(top = 12.dp)) {
                            Text(if (romRoots.isEmpty()) "Choose ROM folder" else "Add another folder")
                        }
                    }

                    Step.Artwork -> {
                        var keyText by remember { mutableStateOf("") }
                        if (hasApiKey) StatusRow(done = true, text = "API key saved. Covers are fetched in the background")
                        OutlinedTextField(
                            value = keyText,
                            onValueChange = { keyText = it },
                            label = { Text("SteamGridDB API key") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = if (hasApiKey) 12.dp else 0.dp),
                        )
                        OutlinedButton(
                            onClick = { onSetApiKey(keyText); keyText = "" },
                            enabled = keyText.isNotBlank(),
                            modifier = Modifier.padding(top = 12.dp),
                        ) { Text("Save key") }
                    }
                }
            }
          }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (index > 0) TextButton(onClick = { back() }) { Text("Back") }
            Spacer(Modifier.weight(1f))
            Button(onClick = { next() }) { Text(if (isLast) "Start" else "Next") }
        }
    }
}

private fun pageText(step: Step): Pair<String, String> = when (step) {
    Step.Welcome -> "Welcome to Sunset" to
        "A games launcher for your handheld that follows Material You. A few quick choices to make it yours. " +
        "You can change all of them later in Settings."
    Step.Theme -> "Pick a theme" to
        "Modern follows Material You: your wallpaper's colors, rounded shapes and the system font. " +
        "Retro brings pixel fonts, warm 70s colors, pixel corners and pixel-art backgrounds."
    Step.Menu -> "How should your games look?" to
        "Carousel keeps one game in the centre. Tiles shows a row you scroll through, with an app dock along the bottom. " +
        "Groups shows one console at a time: press its name to pick another from a menu."
    Step.Titles -> "Show game titles?" to "Titles can appear under the artwork, or you can keep it to artwork only."
    Step.Shape -> "Cover shape" to
        "Most covers on SteamGridDB are portrait like a game box. Square covers suit cartridges, discs and apps. " +
        "Covers are fetched in the chosen shape."
    Step.Sort -> "How should games be ordered?" to
        "Recently played puts what you played last first. A-Z sorts by title, and L2 / R2 then jump from letter to letter."
    Step.Hints -> "Button hints" to
        "A small row along the bottom shows what the buttons do: A to launch, X to edit, L1 / R1 to switch platform. " +
        "Hide it once you know them."
    Step.ArtBackdrop -> "Blur and dimming" to
        "The artwork behind your games follows the selected game. Choose how soft and how dark it should be."
    Step.Platforms -> "Platform switcher" to
        "Switch platforms with L1 and R1, or by touch. It can stay visible, or only appear for a moment while you switch."
    Step.Background -> "Pick a background" to
        "It is shown behind your games and the Apps page. \"Game artwork\" shows the selected game's artwork, blurred."
    Step.Colors -> "Pick your colors" to "Device colors follow your wallpaper. The others are fixed palettes."
    Step.Access -> "Allow access to your files" to
        "Sunset needs \"All files access\" to find your games and hand them to your emulators."
    Step.Folders -> "Where are your games?" to
        "Choose the folder that holds one subfolder per system (psp, snes, gc, ...). You can add more than one, " +
        "for example one on your SD card. You can also do this later."
    Step.Artwork -> "Game artwork (optional)" to
        "Sunset can download covers from SteamGridDB. Make a free account at steamgriddb.com, copy the API key from " +
        "your profile preferences and paste it here. You can also do this later."
    Step.Done -> "You're all set" to
        "Your games appear on the home page. Press Start (or the cog) any time for Settings, where you can change " +
        "everything again. Tip: set Sunset as your home app there so it opens when you press Home."
}

// ------------------------------------------------------------------ option cards

/** A row (or grid, on narrow screens) of selectable cards, each with a small preview. */
@Composable
private fun <T> OptionCards(
    availableHeight: Dp,
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    preview: @Composable (T, Boolean) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Read the width here, at the top: nested lambdas can't access maxWidth implicitly.
        val gap = 12.dp
        val labelHeight = 46.dp
        val width = maxWidth
        // Use as many cards per row as it takes for everything to fit on screen without scrolling,
        // but keep the previews big enough to recognise.
        val minPerRow = if (width >= 520.dp) options.size.coerceAtMost(4) else 2
        val maxPerRow = options.size.coerceAtMost(5).coerceAtLeast(minPerRow)
        fun previewFor(perRow: Int): Dp {
            val rows = (options.size + perRow - 1) / perRow
            return (availableHeight - gap * (rows - 1)) / rows - labelHeight
        }
        fun cardWidth(perRow: Int): Dp = (width - gap * (perRow - 1)) / perRow
        var perRow = minPerRow
        while (perRow < maxPerRow && (previewFor(perRow) < cardWidth(perRow) / 2.2f) && cardWidth(perRow + 1) >= 96.dp) perRow++
        val cardW = cardWidth(perRow)
        val previewHeight = previewFor(perRow).coerceIn(cardW / 2.6f, cardW / 1.6f)
        // A new page (the cards live inside the page's key) brings its cards in as a wave.
        val entrance = rememberEntrance()
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            options.chunked(perRow).forEach { rowOptions ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    rowOptions.forEach { option ->
                        OptionCard(
                            selected = option == selected,
                            label = label(option),
                            onClick = { onSelect(option) },
                            previewHeight = previewHeight,
                            modifier = Modifier.weight(1f).riseInPlace(entrance, distance = 40.dp, shrink = true),
                        ) { preview(option, option == selected) }
                    }
                    // Keeps the cards of a short last row the same width as the others.
                    repeat(perRow - rowOptions.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun OptionCard(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    previewHeight: Dp,
    modifier: Modifier = Modifier,
    preview: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val border = when {
        selected -> BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
        focused -> BorderStroke(2.dp, MaterialTheme.colorScheme.onSurfaceVariant)
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }
    Surface(
        modifier = modifier
            .focusPop(focused, amount = 0.04f, lift = 3.dp)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = border,
    ) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(previewHeight)
                    .background(MaterialTheme.colorScheme.surface),
            ) { preview() }
            Row(
                Modifier.fillMaxWidth().height(46.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (selected) {
                    Icon(Icons.Default.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun StatusRow(done: Boolean, text: String) {
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Default.Check,
            contentDescription = null,
            tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        )
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

// ------------------------------------------------------------------ previews

/** A stand-in for one game cover. */
@Composable
private fun MiniCover(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.secondaryContainer,
    outlined: Boolean = false,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val shape = if (LocalRetro.current) PixelShape(2.dp, 1) else RoundedCornerShape(5.dp)
    Box(
        modifier
            .clip(shape)
            .background(color)
            .then(if (outlined) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** A small games view in the current theme: its background, fonts and covers. */
@Composable
private fun ThemePreview(
    backgroundStyle: BackgroundStyle,
    backgroundPalette: BackgroundPalette,
    animated: Boolean,
    artworkUri: String?,
    artBlur: Float,
    artDim: Float,
) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        AppBackground(backgroundStyle, backgroundPalette, animated, artworkUri = artworkUri, artBlur = artBlur, artDim = artDim)
        Column(Modifier.fillMaxSize().padding(10.dp)) {
            Text("Sunset", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            Row(
                Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val side = MaterialTheme.colorScheme.surfaceContainerHighest
                MiniCover(Modifier.fillMaxHeight(0.75f).aspectRatio(2f / 3f, matchHeightConstraintsFirst = true), side)
                MiniCover(
                    Modifier.fillMaxHeight().aspectRatio(2f / 3f, matchHeightConstraintsFirst = true),
                    MaterialTheme.colorScheme.primaryContainer,
                    outlined = true,
                )
                MiniCover(Modifier.fillMaxHeight(0.75f).aspectRatio(2f / 3f, matchHeightConstraintsFirst = true), side)
            }
            Text(
                "Super Mario 64",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

@Composable
private fun CarouselPreview() {
    Row(
        Modifier.fillMaxSize().padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val side = MaterialTheme.colorScheme.surfaceContainerHighest
        MiniCover(Modifier.fillMaxHeight(0.55f).aspectRatio(2f / 3f, matchHeightConstraintsFirst = true), side)
        MiniCover(
            Modifier.fillMaxHeight(0.8f).aspectRatio(2f / 3f, matchHeightConstraintsFirst = true),
            MaterialTheme.colorScheme.primaryContainer,
        )
        MiniCover(Modifier.fillMaxHeight(0.55f).aspectRatio(2f / 3f, matchHeightConstraintsFirst = true), side)
    }
}

@Composable
private fun TilesPreview() {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Same 2:3 shape as real covers, as large as fits in the space without ever overflowing it.
        CoverRow(
            count = 4,
            ratio = 2f / 3f,
            gap = 5.dp,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            outlinedIndex = 1,
            color = { i -> if (i == 1) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer },
        )
        // The dock.
        Row(
            Modifier.align(Alignment.CenterHorizontally).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            repeat(4) { Box(Modifier.size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f))) }
        }
    }
}

@Composable
private fun GroupsPreview() {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // The top bar: the view menu, then two pills.
        Row(
            Modifier.fillMaxWidth().height(12.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(34.dp).height(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer))
            repeat(2) {
                Box(Modifier.width(22.dp).height(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest))
            }
        }
        // One console per screen: its name, then a carousel with the selected game in the middle.
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                Modifier.width(30.dp).height(4.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)),
            )
            Row(
                Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(0.84f, 0.84f, 1f, 0.84f, 0.84f).forEachIndexed { i, height ->
                    MiniCover(
                        Modifier.fillMaxHeight(height).aspectRatio(2f / 3f, matchHeightConstraintsFirst = true),
                        color = if (i == 2) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                }
            }
        }
        // The bottom bar: the console's pill, then the selected game's title.
        Row(
            Modifier.fillMaxWidth().height(12.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(28.dp).height(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer))
            Box(Modifier.width(46.dp).height(5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)))
        }
    }
}

@Composable
private fun TitlesPreview(withTitles: Boolean) {
    Column(
        Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MiniCover(
            Modifier.weight(1f, fill = true).aspectRatio(2f / 3f, matchHeightConstraintsFirst = true),
            MaterialTheme.colorScheme.primaryContainer,
        )
        if (withTitles) {
            Spacer(Modifier.height(5.dp))
            Box(Modifier.width(56.dp).height(5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)))
            Spacer(Modifier.height(3.dp))
            Box(Modifier.width(34.dp).height(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)))
        }
    }
}

@Composable
private fun ShapePreview(square: Boolean) {
    CoverRow(
        count = 3,
        ratio = if (square) 1f else 2f / 3f,
        gap = 6.dp,
        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp),
        outlinedIndex = null,
        color = { i -> if (i == 1) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer },
    )
}

/**
 * A centred row of [count] mock covers with the given width / height [ratio]. They are made as big
 * as the space allows in both directions, so a short card can't push them out of the frame.
 */
@Composable
private fun CoverRow(
    count: Int,
    ratio: Float,
    gap: Dp,
    modifier: Modifier,
    outlinedIndex: Int?,
    color: @Composable (Int) -> Color,
) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val availableWidth = maxWidth
        val availableHeight = maxHeight
        val heightByWidth = (availableWidth - gap * (count - 1)) / count / ratio
        val coverHeight = if (heightByWidth < availableHeight) heightByWidth else availableHeight
        val coverWidth = coverHeight * ratio
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            repeat(count) { i ->
                MiniCover(Modifier.size(coverWidth, coverHeight), color = color(i), outlined = i == outlinedIndex)
            }
        }
    }
}

@Composable
private fun PlatformsPreview(hidden: Boolean) {
    Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp)) {
        // The pills row keeps its space either way, so both mocks line up. When hidden it is empty.
        Row(
            Modifier.fillMaxWidth().height(14.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!hidden) {
                repeat(3) { i ->
                    Box(
                        Modifier
                            .width(30.dp)
                            .height(12.dp)
                            .clip(CircleShape)
                            .background(if (i == 0) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest),
                    )
                }
            }
        }
        Row(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val side = MaterialTheme.colorScheme.surfaceContainerHighest
            MiniCover(Modifier.fillMaxHeight(0.6f).aspectRatio(2f / 3f, matchHeightConstraintsFirst = true), side)
            MiniCover(
                Modifier.fillMaxHeight(0.85f).aspectRatio(2f / 3f, matchHeightConstraintsFirst = true),
                MaterialTheme.colorScheme.primaryContainer,
            )
            MiniCover(Modifier.fillMaxHeight(0.6f).aspectRatio(2f / 3f, matchHeightConstraintsFirst = true), side)
        }
    }
}

@Composable
private fun SortPreview(order: SortOrder) {
    val letters = when (order) {
        SortOrder.ALPHABETICAL -> listOf("A", "B", "C", "D")
        SortOrder.RECENT -> listOf("M", "Z", "A", "C")
        SortOrder.ADDED -> listOf("NEW", "K", "F", "B")
        SortOrder.PLAY_TIME -> listOf("9 h", "2 h", "A", "C")
    }
    Column(
        Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            letters.forEachIndexed { i, letter ->
                MiniCover(
                    Modifier.weight(1f).aspectRatio(2f / 3f),
                    color = if (i == 0 && order != SortOrder.ALPHABETICAL) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                    outlined = i == 0 && order != SortOrder.ALPHABETICAL,
                ) {
                    Text(letter, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer, maxLines = 1)
                }
            }
        }
        Text(
            when (order) {
                SortOrder.RECENT -> "last played first"
                SortOrder.ALPHABETICAL -> "A to Z"
                SortOrder.ADDED -> "newest first"
                SortOrder.PLAY_TIME -> "most played first"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HintsPreview(withHints: Boolean) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val faint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp)) {
        // Platform pills, with the shoulder-button hints next to them.
        Row(
            Modifier.fillMaxWidth().height(14.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (withHints) {
                MiniKey("L1", onSurface)
                MiniKey("R1", onSurface)
                Spacer(Modifier.width(2.dp))
            }
            repeat(3) { i ->
                Box(
                    Modifier
                        .width(26.dp)
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(if (i == 0) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest),
                )
            }
        }
        Row(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val side = MaterialTheme.colorScheme.surfaceContainerHighest
            MiniCover(Modifier.fillMaxHeight(0.6f).aspectRatio(2f / 3f, matchHeightConstraintsFirst = true), side)
            MiniCover(
                Modifier.fillMaxHeight(0.85f).aspectRatio(2f / 3f, matchHeightConstraintsFirst = true),
                MaterialTheme.colorScheme.primaryContainer,
            )
            MiniCover(Modifier.fillMaxHeight(0.6f).aspectRatio(2f / 3f, matchHeightConstraintsFirst = true), side)
        }
        // The bar keeps its space either way, so both mocks line up. Face buttons left, Select / Start right.
        Row(Modifier.fillMaxWidth().height(14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (withHints) {
                MiniHint("A", faint, onSurface)
                Spacer(Modifier.width(8.dp))
                MiniHint("X", faint, onSurface)
                Spacer(Modifier.weight(1f))
                MiniHint("Sel", faint, onSurface)
                Spacer(Modifier.width(8.dp))
                MiniHint("Start", faint, onSurface)
            }
        }
    }
}

@Composable
private fun MiniKey(key: String, textColor: Color) {
    Box(
        Modifier
            .height(11.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            key,
            color = textColor,
            maxLines = 1,
            // Fixed line height without the extra font padding, so the letters sit in the middle of the bubble.
            style = TextStyle(
                fontSize = 7.sp,
                lineHeight = 7.sp,
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both,
                ),
            ),
        )
    }
}

@Composable
private fun MiniHint(key: String, barColor: Color, textColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        MiniKey(key, textColor)
        Box(Modifier.width(14.dp).height(3.dp).clip(CircleShape).background(barColor))
    }
}
