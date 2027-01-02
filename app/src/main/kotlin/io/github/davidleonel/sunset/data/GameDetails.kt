package io.github.davidleonel.sunset.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/**
 * What ScreenScraper knows about one game: its description and facts, and where its gameplay video
 * is. Kept in a table of its own, so the game list (loaded all the time) stays small. Deleted with
 * its game.
 *
 * [found] false means ScreenScraper had no match; [scrapedAt] decides when to look again.
 */
@Entity(
    tableName = "game_details",
    foreignKeys = [
        ForeignKey(entity = Game::class, parentColumns = ["id"], childColumns = ["gameId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class GameDetails(
    @PrimaryKey val gameId: Long,
    val found: Boolean,
    val scrapedAt: Long,
    /** ScreenScraper's own id for the game. */
    val screenScraperId: Long? = null,
    val description: String? = null,
    /** The year of the first release, for example "2001". */
    val year: String? = null,
    val developer: String? = null,
    val publisher: String? = null,
    val genre: String? = null,
    /** As ScreenScraper writes it, for example "1-4". */
    val players: String? = null,
    /** The gameplay video, without any credentials in it (they are added when it is downloaded). */
    val videoUrl: String? = null,
    /** The back of the box (ScreenScraper's "box-2D-back"), likewise without credentials. */
    val backCoverUrl: String? = null,
    /** The disc or cartridge itself ("support-2D"). */
    val mediaUrl: String? = null,
    /** The game's manual, a PDF ("manuel"). */
    val manualUrl: String? = null,
)

@Dao
interface GameDetailsDao {
    @Query("SELECT * FROM game_details WHERE gameId = :gameId")
    suspend fun get(gameId: Long): GameDetails?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(details: GameDetails)

    @Query("DELETE FROM game_details WHERE gameId = :gameId")
    suspend fun delete(gameId: Long)

    /** Forgets every game ScreenScraper didn't find, so they are looked up again. */
    @Query("DELETE FROM game_details WHERE found = 0")
    suspend fun forgetMisses()

    @Query("SELECT COUNT(*) FROM game_details WHERE found = 1")
    suspend fun foundCount(): Int

    @Query("DELETE FROM game_details")
    suspend fun deleteAll()
}
