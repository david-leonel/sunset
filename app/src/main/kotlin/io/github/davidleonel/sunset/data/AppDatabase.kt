package io.github.davidleonel.sunset.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * Schemas of every version are in app/schemas. To change the schema: bump [version], add an
 * [AutoMigration] (or a manual Migration if Room can't work it out), build, and commit the new JSON file.
 *
 * Versions:
 *   1  games
 *   3  early development builds. Same tables as version 1 (identical Room identity hash), only numbered 3.
 *   4  collections (collections, collection_entries)
 *   5  game_details (descriptions and videos from ScreenScraper)
 *   6  games.playTimeMs, games.playCount (play time)
 *   7  ra_games (RetroAchievements matches and progress); game_details.backCoverUrl, mediaUrl, manualUrl
 * Version 2 was never released.
 */
@Database(
    entities = [Game::class, GameCollection::class, CollectionEntry::class, GameDetails::class, RaGame::class],
    version = 7,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
    ],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao
    abstract fun collectionDao(): CollectionDao
    abstract fun gameDetailsDao(): GameDetailsDao
    abstract fun raGameDao(): RaGameDao

    companion object {
        /** Version 3 has version 1's tables, so it needs the same steps as the 1 -> 4 auto migration. */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `collections` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
                )
                connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_collections_name` ON `collections` (`name`)")
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `collection_entries` (`collectionId` INTEGER NOT NULL, " +
                        "`gameId` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`collectionId`, `gameId`), " +
                        "FOREIGN KEY(`collectionId`) REFERENCES `collections`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                        "FOREIGN KEY(`gameId`) REFERENCES `games`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_collection_entries_gameId` ON `collection_entries` (`gameId`)",
                )
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "sunset.db")
                .addMigrations(MIGRATION_3_4)
                .build()
    }
}
