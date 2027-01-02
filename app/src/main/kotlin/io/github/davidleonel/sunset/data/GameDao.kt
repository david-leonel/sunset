package io.github.davidleonel.sunset.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Query("SELECT * FROM games")
    fun observeAll(): Flow<List<Game>>

    @Query("SELECT * FROM games WHERE kind = 'ROM'")
    suspend fun roms(): List<Game>

    @Query("SELECT * FROM games WHERE kind = 'APP'")
    suspend fun apps(): List<Game>

    @Query("SELECT * FROM games WHERE kind = 'SHORTCUT'")
    suspend fun shortcuts(): List<Game>

    @Query("SELECT COUNT(*) FROM games WHERE kind = 'SHORTCUT' AND packageName = :packageName AND shortcutId = :shortcutId")
    suspend fun shortcutCount(packageName: String, shortcutId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(game: Game)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(games: List<Game>)

    @Update
    suspend fun update(game: Game)

    @Delete
    suspend fun delete(game: Game)

    @Query("DELETE FROM games WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("SELECT * FROM games WHERE inGames = 1")
    suspend fun library(): List<Game>

    @Query("SELECT * FROM games WHERE inGames = 1 AND artworkUri IS NULL")
    suspend fun libraryWithoutArtwork(): List<Game>

    @Query("SELECT artworkUri FROM games WHERE id = :id")
    suspend fun artworkOf(id: Long): String?

    @Query("UPDATE games SET artworkUri = :uri WHERE id = :id")
    suspend fun setArtwork(id: Long, uri: String?)

    @Query("SELECT * FROM games")
    suspend fun all(): List<Game>

    @Query("DELETE FROM games")
    suspend fun deleteAll()

    @Query("UPDATE games SET title = :title WHERE id = :id")
    suspend fun setTitle(id: Long, title: String)

    /** The game's file moved: the same row, with everything saved for it, now points at [path]. */
    @Query("UPDATE games SET path = :path WHERE id = :id")
    suspend fun setPath(id: Long, path: String)

    @Query("UPDATE games SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE games SET emulatorId = :emulatorId WHERE id = :id")
    suspend fun setEmulator(id: Long, emulatorId: String?)

    @Query("SELECT * FROM games WHERE inGames = 1 AND heroUri IS NULL")
    suspend fun libraryWithoutHero(): List<Game>

    @Query("SELECT heroUri FROM games WHERE id = :id")
    suspend fun heroOf(id: Long): String?

    @Query("UPDATE games SET heroUri = :uri WHERE id = :id")
    suspend fun setHero(id: Long, uri: String?)

    @Query("UPDATE games SET lastPlayed = :time WHERE id = :id")
    suspend fun markPlayed(id: Long, time: Long)

    @Query("UPDATE games SET inGames = :inGames, hidden = :hidden WHERE id = :id")
    suspend fun setPlacement(id: Long, inGames: Boolean, hidden: Boolean)

    /** Adds one timed session to a game's play time. */
    @Query("UPDATE games SET playTimeMs = playTimeMs + :durationMs, playCount = playCount + 1 WHERE id = :id")
    suspend fun addPlayTime(id: Long, durationMs: Long)
}
