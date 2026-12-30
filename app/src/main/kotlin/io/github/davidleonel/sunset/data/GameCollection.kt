package io.github.davidleonel.sunset.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A collection the user made, for example a franchise like "Metroid". */
@Entity(
    tableName = "collections",
    indices = [Index(value = ["name"], unique = true)],
)
data class GameCollection(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)

/**
 * One game in one collection. A game can be in any number of collections. Deleting a collection or a
 * game removes its rows here too (the games themselves are never deleted through a collection).
 */
@Entity(
    tableName = "collection_entries",
    primaryKeys = ["collectionId", "gameId"],
    foreignKeys = [
        ForeignKey(
            entity = GameCollection::class,
            parentColumns = ["id"],
            childColumns = ["collectionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = Game::class,
            parentColumns = ["id"],
            childColumns = ["gameId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["gameId"])],
)
data class CollectionEntry(
    val collectionId: Long,
    val gameId: Long,
    val addedAt: Long = System.currentTimeMillis(),
)

/** A collection with the ids of its games, as the screens use it. */
data class CollectionInfo(
    val id: Long,
    val name: String,
    val gameIds: Set<Long>,
)
