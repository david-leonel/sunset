package io.github.davidleonel.sunset.data

import android.net.Uri
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import io.github.davidleonel.sunset.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * A library game as RetroAchievements knows it, and the user's progress in it as last read. Kept so
 * the bottom info bar can show progress without asking the server, and so a game is matched (its
 * file hashed) only once. Deleted with its game, and when the game is renamed.
 */
@Entity(
    tableName = "ra_games",
    foreignKeys = [
        ForeignKey(entity = Game::class, parentColumns = ["id"], childColumns = ["gameId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class RaGame(
    @PrimaryKey val gameId: Long,
    /** RetroAchievements' id for the game, or null when it has none (see [checkedAt]). */
    val raId: Long?,
    /** "hash" when the file's hash is one RetroAchievements lists, "title" when only the name matched. */
    val matchedBy: String?,
    val checkedAt: Long,
    /** The game's name on RetroAchievements. */
    val title: String? = null,
    val achievements: Int = 0,
    val earned: Int = 0,
    val earnedHardcore: Int = 0,
    /** When [earned] was last read; 0 before the first time. */
    val progressAt: Long = 0,
)

@Dao
interface RaGameDao {
    @Query("SELECT * FROM ra_games WHERE gameId = :gameId")
    suspend fun get(gameId: Long): RaGame?

    @Query("SELECT * FROM ra_games WHERE raId IS NOT NULL")
    fun observeMatched(): Flow<List<RaGame>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(game: RaGame)

    @Query("DELETE FROM ra_games WHERE gameId = :gameId")
    suspend fun delete(gameId: Long)

    @Query("DELETE FROM ra_games")
    suspend fun deleteAll()
}

/** One achievement of a game, with when the user earned it (null: not yet). */
data class RaAchievement(
    val id: Long,
    val title: String,
    val description: String,
    val points: Int,
    /** The picture's name on RetroAchievements' media server (see [badgeUrl]). */
    val badge: String,
    val order: Int,
    /** "progression", "win_condition", "missable" or empty. */
    val type: String,
    val earnedAt: String?,
    val earnedHardcoreAt: String?,
) {
    val earned: Boolean get() = earnedAt != null || earnedHardcoreAt != null

    /** The badge in colour, or greyed out while it isn't earned. */
    val badgeUrl: String get() = "${RetroAchievementsClient.MEDIA}/Badge/$badge${if (earned) "" else "_lock"}.png"
}

/** A user's progress in one game. */
data class RaProgress(
    val raId: Long,
    val title: String,
    val iconUrl: String?,
    val achievements: List<RaAchievement>,
    val earned: Int,
    val earnedHardcore: Int,
    val points: Int,
    val earnedPoints: Int,
    /** "mastered", "completed", "beaten-hardcore", "beaten-softcore" or null. */
    val award: String?,
)

/** A game in RetroAchievements' list for a console, with the hashes of the files it supports. */
data class RaListedGame(val id: Long, val title: String, val achievements: Int, val hashes: List<String>)

data class RaProfile(val user: String, val points: Int, val softcorePoints: Int)

/** An achievement the user earned lately (see [RetroAchievementsClient.recentUnlocks]). */
data class RaUnlock(
    val id: Long,
    val title: String,
    val description: String,
    val points: Int,
    val badge: String,
    val game: String,
    /** As RetroAchievements writes it: "2024-05-01 18:22:03". */
    val date: String,
    val hardcore: Boolean,
) {
    val badgeUrl: String get() = "${RetroAchievementsClient.MEDIA}/Badge/$badge.png"
}

/** The user's points and latest unlocks, for the Home view. */
data class RaSummary(val user: String, val points: Int, val softcorePoints: Int, val unlocks: List<RaUnlock>)

class RaException(message: String, val lasting: Boolean = false) : Exception(message)

/**
 * RetroAchievements' web API (https://api-docs.retroachievements.org): a user's web API key, from
 * their control panel on the site, reads their progress. Nothing is ever written.
 */
class RetroAchievementsClient(private val user: String, private val key: String) {
    fun profile(): RaProfile {
        val json = get("API_GetUserProfile.php", listOf("u" to user)) as? JSONObject
            ?: throw RaException("RetroAchievements sent an answer Sunset doesn't understand")
        if (json.optString("User").isEmpty()) throw RaException("RetroAchievements doesn't know the user $user", lasting = true)
        return RaProfile(json.optString("User"), json.optInt("TotalPoints"), json.optInt("TotalSoftcorePoints"))
    }

    /** The achievements the user earned in the last [minutes], newest first (hardcore ones win over the same softcore ones). */
    fun recentUnlocks(minutes: Int): List<RaUnlock> {
        val array = get("API_GetUserRecentAchievements.php", listOf("u" to user, "m" to minutes.toString())) as? JSONArray
            ?: throw RaException("RetroAchievements sent an answer Sunset doesn't understand")
        return (0 until array.length()).mapNotNull { i ->
            val a = array.optJSONObject(i) ?: return@mapNotNull null
            RaUnlock(
                id = a.optLong("AchievementID"),
                title = a.optString("Title"),
                description = a.optString("Description"),
                points = a.optInt("Points"),
                badge = a.optString("BadgeName"),
                game = a.optString("GameTitle"),
                date = a.optString("Date"),
                hardcore = a.optInt("HardcoreMode") == 1,
            )
        }
    }

    /** Every game of a console that has achievements, with its hashes. A big answer: cache it. */
    fun gameList(consoleId: Int): String {
        val body = request("API_GetGameList.php", listOf("i" to consoleId.toString(), "h" to "1", "f" to "1"))
        if (!body.trimStart().startsWith("[")) throw RaException("RetroAchievements sent an answer Sunset doesn't understand")
        return body
    }

    fun progress(raId: Long): RaProgress {
        val json = get("API_GetGameInfoAndUserProgress.php", listOf("g" to raId.toString(), "u" to user)) as? JSONObject
            ?: throw RaException("RetroAchievements sent an answer Sunset doesn't understand")
        val list = json.optJSONObject("Achievements")
        val achievements = list?.keys()?.asSequence()?.mapNotNull { list.optJSONObject(it) }?.map { a ->
            RaAchievement(
                id = a.optLong("ID"),
                title = a.optString("Title"),
                description = a.optString("Description"),
                points = a.optInt("Points"),
                badge = a.optString("BadgeName"),
                order = a.optInt("DisplayOrder"),
                type = a.optString("type").takeIf { it != "null" }.orEmpty(),
                earnedAt = a.optString("DateEarned").takeIf { it.isNotEmpty() && it != "null" },
                earnedHardcoreAt = a.optString("DateEarnedHardcore").takeIf { it.isNotEmpty() && it != "null" },
            )
        }?.sortedWith(compareBy<RaAchievement> { it.order }.thenBy { it.id })?.toList().orEmpty()
        return RaProgress(
            raId = raId,
            title = json.optString("Title"),
            iconUrl = json.optString("ImageIcon").takeIf { it.startsWith("/") }?.let { MEDIA + it },
            achievements = achievements,
            earned = json.optInt("NumAwardedToUser"),
            earnedHardcore = json.optInt("NumAwardedToUserHardcore"),
            points = achievements.sumOf { it.points },
            earnedPoints = achievements.filter { it.earned }.sumOf { it.points },
            award = json.optString("HighestAwardKind").takeIf { it.isNotEmpty() && it != "null" },
        )
    }

    private fun get(endpoint: String, params: List<Pair<String, String>>): Any? {
        val body = request(endpoint, params)
        return try {
            if (body.trimStart().startsWith("[")) JSONArray(body) else JSONObject(body)
        } catch (e: JSONException) {
            throw RaException("RetroAchievements sent an answer Sunset doesn't understand")
        }
    }

    private fun request(endpoint: String, params: List<Pair<String, String>>): String {
        val query = (params + ("y" to key)).joinToString("&") { (k, v) -> "$k=${Uri.encode(v)}" }
        val connection = URL("${BuildConfig.RA_API_BASE}$endpoint?$query").openConnection() as HttpURLConnection
        try {
            connection.setRequestProperty("User-Agent", "Sunset/${AppInfo.VERSION}")
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            val code = connection.responseCode
            val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            when {
                code == 401 || code == 403 -> throw RaException("RetroAchievements didn't accept the web API key", lasting = true)
                code == 429 -> throw RaException("RetroAchievements is busy. Try again in a minute")
                code == 404 -> throw RaException("RetroAchievements doesn't know this game")
                code !in 200..299 -> throw RaException("RetroAchievements error ($code)")
            }
            return body
        } catch (e: IOException) {
            throw RaException("Couldn't reach RetroAchievements. Check your internet connection")
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        /** Badges and game icons (a stand-in server in debug builds, see app/build.gradle.kts). */
        val MEDIA: String = BuildConfig.RA_MEDIA_BASE

        /** Parses a cached [gameList] answer. */
        fun parseGameList(body: String): List<RaListedGame> = try {
            val array = JSONArray(body)
            (0 until array.length()).mapNotNull { i ->
                val item = array.optJSONObject(i) ?: return@mapNotNull null
                val hashes = item.optJSONArray("Hashes")
                RaListedGame(
                    id = item.optLong("ID"),
                    title = item.optString("Title"),
                    achievements = item.optInt("NumAchievements"),
                    hashes = (0 until (hashes?.length() ?: 0)).map { hashes!!.optString(it).lowercase() },
                )
            }
        } catch (e: JSONException) {
            emptyList()
        }
    }
}
