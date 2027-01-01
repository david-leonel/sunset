package io.github.davidleonel.sunset.ui

import io.github.davidleonel.sunset.data.DetailsResult
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameDetails
import java.io.File

/** The description and video of a game, from ScreenScraper. Null where they are off. */
class DetailsActions(
    val details: suspend (Game) -> DetailsResult,
    /** The game's video file, downloaded first if needed; null when it has none or videos are off. */
    val video: suspend (Game, GameDetails) -> File?,
)

/** "2001 · Strategy · 1-4 players": the short facts shown next to the title. */
fun GameDetails.facts(): String = listOfNotNull(
    year,
    genre,
    players?.let { if (it == "1") "1 player" else "$it players" },
).joinToString(" · ")
