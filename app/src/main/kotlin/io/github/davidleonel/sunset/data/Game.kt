package io.github.davidleonel.sunset.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class GameKind { ROM, APP, SHORTCUT }

/**
 * One entry in the library. ROMs, Android apps and app shortcuts all live in the same table.
 *
 * [inGames] decides where an entry is shown: true = games carousel, false = Apps page.
 * ROMs are always in the games view. Apps and shortcuts start on the Apps page.
 * [hidden] hides an app or shortcut from the Apps page.
 */
@Entity(
    tableName = "games",
    indices = [Index(value = ["path"], unique = true)],
)
data class Game(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: GameKind,
    val title: String,
    val platformId: String? = null,
    val path: String? = null,
    val packageName: String? = null,
    val shortcutId: String? = null,
    val artworkUri: String? = null,
    val lastPlayed: Long = 0,
    val addedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "1") val inGames: Boolean = true,
    @ColumnInfo(defaultValue = "0") val hidden: Boolean = false,
    /** Shown under the "Favorites" pill and marked with a star. */
    @ColumnInfo(defaultValue = "0") val favorite: Boolean = false,
    /** Emulator picked for this one game ([Emulator.id]), or null to use the platform's emulator. */
    val emulatorId: String? = null,
    /** Wide "hero" image from SteamGridDB, used for the blurred artwork background. */
    val heroUri: String? = null,
    /** Time spent in the game, over the sessions Sunset timed (see [PlayTracker]). */
    @ColumnInfo(defaultValue = "0") val playTimeMs: Long = 0,
    /** How many timed sessions that was. */
    @ColumnInfo(defaultValue = "0") val playCount: Int = 0,
)
