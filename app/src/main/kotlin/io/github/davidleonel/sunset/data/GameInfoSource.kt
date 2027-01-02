package io.github.davidleonel.sunset.data

import java.io.File

/**
 * A game's details, video, pictures and manual, from ES-DE's data on the device first and
 * ScreenScraper after (see [EsDe], [GameDetailsRepository]).
 */
class GameInfoSource(
    private val esde: EsDe,
    private val screenScraper: GameDetailsRepository,
    private val settings: SettingsStore,
) {
    /** The description and facts of [game]: ES-DE's game list, else ScreenScraper's (saved, or looked up now). */
    suspend fun details(game: Game): DetailsResult =
        esde.details(game)?.let { DetailsResult(it, source = DetailsSource.ESDE) } ?: screenScraper.details(game)

    /**
     * The gameplay video of [game]: ES-DE's, or ScreenScraper's (from [found], its details when it
     * found the game) downloaded now if needed. Null when videos are off or there is none.
     */
    suspend fun video(game: Game, found: GameDetails?): File? {
        if (!settings.current.gameVideos) return null
        return esde.video(game) ?: found?.let { screenScraper.video(game, it) }
    }

    /** [game]'s back cover or disc picture: ES-DE's, or ScreenScraper's downloaded now if needed. */
    suspend fun media(game: Game, found: GameDetails?, media: GameMedia): File? =
        esde.media(game, media) ?: found?.let { screenScraper.media(game, it, media) }

    /** A picture found or downloaded before, or null (no waiting, for the launch animation). */
    fun cachedMedia(gameId: Long, media: GameMedia): File? = esde.cachedMedia(gameId, media) ?: screenScraper.cachedMedia(gameId, media)

    /** [game]'s manual (the user's own PDF, ES-DE's, or ScreenScraper's downloaded now), or null. */
    suspend fun manual(game: Game): File? = screenScraper.manual(game, esde.manual(game))

    suspend fun hasManual(game: Game): Boolean = esde.manual(game) != null || screenScraper.hasManual(game)
}
