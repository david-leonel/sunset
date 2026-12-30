package io.github.davidleonel.sunset.ui

import android.net.Uri
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.SgdbGame
import io.github.davidleonel.sunset.data.SgdbGrid

/** Everything the edit dialog and artwork picker can do, so screens don't need to know about the view model. */
class ArtworkActions(
    val hasKey: Boolean,
    /** Square covers are in use (the picker shows square thumbnails). */
    val square: Boolean,
    /** Search SteamGridDB for games by name. Throws [io.github.davidleonel.sunset.data.SgdbException]. */
    val search: suspend (String) -> List<SgdbGame>,
    /** Cover art for one SteamGridDB game. */
    val grids: suspend (Int) -> List<SgdbGrid>,
    /** Use [SgdbGrid] as the artwork of a game (downloads in the background). */
    val apply: (Game, SgdbGrid) -> Unit,
    /** Use an image from the device. */
    val applyLocal: (Game, Uri) -> Unit,
    /** Remove the artwork again. */
    val clear: (Game) -> Unit,
)
