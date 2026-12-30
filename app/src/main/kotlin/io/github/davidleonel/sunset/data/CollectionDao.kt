package io.github.davidleonel.sunset.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CollectionDao {
    @Query("SELECT * FROM collections ORDER BY name COLLATE NOCASE")
    fun observeCollections(): Flow<List<GameCollection>>

    @Query("SELECT * FROM collection_entries")
    fun observeEntries(): Flow<List<CollectionEntry>>

    @Query("SELECT * FROM collections")
    suspend fun allCollections(): List<GameCollection>

    @Query("SELECT * FROM collection_entries")
    suspend fun allEntries(): List<CollectionEntry>

    /** Returns the new id, or -1 if a collection with exactly this name already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(collection: GameCollection): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCollections(collections: List<GameCollection>)

    @Query("UPDATE collections SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM collections")
    suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addEntry(entry: CollectionEntry)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEntries(entries: List<CollectionEntry>)

    @Query("DELETE FROM collection_entries WHERE collectionId = :collectionId AND gameId = :gameId")
    suspend fun removeEntry(collectionId: Long, gameId: Long)
}
