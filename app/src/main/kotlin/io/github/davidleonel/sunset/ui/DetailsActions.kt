package io.github.davidleonel.sunset.ui

import io.github.davidleonel.sunset.data.DetailsResult
import io.github.davidleonel.sunset.data.DetailsSource
import io.github.davidleonel.sunset.data.Game
import io.github.davidleonel.sunset.data.GameDetails
import io.github.davidleonel.sunset.data.GameMedia
import java.io.File

/**
 * The description, video and pictures of a game, from ES-DE's data on the device or from
 * ScreenScraper. Null where neither is there.
 */
class DetailsActions(
    val details: suspend (Game) -> DetailsResult,
    /**
     * The game's video file (ES-DE's, or ScreenScraper's downloaded first if needed); null when it
     * has none or videos are off. The details are ScreenScraper's, when it found the game.
     */
    val video: suspend (Game, GameDetails?) -> File?,
    /** The back cover or disc picture, likewise; null when there is none. */
    val media: suspend (Game, GameDetails?, GameMedia) -> File?,
)

/**
 * What the game info and the launch need besides ScreenScraper (and work without it): the game's
 * manual, and pictures of its box and disc downloaded earlier.
 */
class CaseActions(
    /** Whether the game has a manual to open (checks files, so called off the main thread by the caller's coroutine). */
    val hasManual: suspend (Game) -> Boolean,
    /** The manual as a PDF, downloaded first if needed; null when there is none. */
    val manual: suspend (Game) -> File?,
    /** A picture downloaded before, without waiting; null when there is none yet. */
    val cachedMedia: (Long, GameMedia) -> File?,
)

/** What shows for a game that was found, but without a description. */
fun noDescription(source: DetailsSource): String = when (source) {
    DetailsSource.SCREENSCRAPER -> "No description on ScreenScraper yet."
    DetailsSource.ESDE -> "No description in ES-DE's game list."
}

/** "2001 · Strategy · 1-4 players": the short facts shown next to the title. */
fun GameDetails.facts(): String = listOfNotNull(
    year,
    genre,
    players?.let { if (it == "1") "1 player" else "$it players" },
).joinToString(" · ")
