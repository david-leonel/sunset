package io.github.davidleonel.sunset.data

import android.net.Uri
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** A game as listed by SteamGridDB's search. */
data class SgdbGame(val id: Int, val name: String)

/** One piece of cover art. [url] is the full image, [thumb] a small preview. */
data class SgdbGrid(val id: Int, val url: String, val thumb: String, val width: Int, val height: Int)

/** A readable problem (wrong key, no internet, ...). [authFailed] means the API key was rejected. */
class SgdbException(message: String, val authFailed: Boolean = false) : Exception(message)

/** Minimal client for https://www.steamgriddb.com/api/v2 (needs a free API key). */
class SteamGridDbClient(private val apiKey: String) {

    suspend fun searchGames(term: String): List<SgdbGame> {
        val query = term.replace('/', ' ').trim()
        if (query.isEmpty()) return emptyList()
        val data = get("search/autocomplete/${Uri.encode(query)}").optJSONArray("data") ?: return emptyList()
        return (0 until data.length()).map { index ->
            val item = data.getJSONObject(index)
            SgdbGame(id = item.getInt("id"), name = item.optString("name"))
        }
    }

    /** Portrait covers (about 2:3), or only square (1:1) ones if [square], best rated first. */
    suspend fun grids(gameId: Int, square: Boolean = false): List<SgdbGrid> {
        val dimensions = if (square) "512x512,1024x1024" else "600x900,342x482,660x930"
        val path = "grids/game/$gameId?dimensions=$dimensions&types=static&nsfw=false"
        val data = get(path).optJSONArray("data") ?: return emptyList()
        return (0 until data.length()).map { index ->
            val item = data.getJSONObject(index)
            val url = item.getString("url")
            SgdbGrid(
                id = item.getInt("id"),
                url = url,
                thumb = item.optString("thumb", url),
                width = item.optInt("width"),
                height = item.optInt("height"),
            )
        }
    }

    /**
     * Wide "hero" banners for the blurred artwork background, best rated first. Starts with the usual
     * banner sizes and, if there are none, accepts any size.
     */
    suspend fun heroes(gameId: Int): List<SgdbGrid> {
        val sized = parseGrids(get("heroes/game/$gameId?dimensions=1920x620,3840x1240,1600x650&types=static&nsfw=false"))
        if (sized.isNotEmpty()) return sized
        return parseGrids(get("heroes/game/$gameId?types=static&nsfw=false"))
    }

    private fun parseGrids(json: JSONObject): List<SgdbGrid> {
        val data = json.optJSONArray("data") ?: return emptyList()
        return (0 until data.length()).map { index ->
            val item = data.getJSONObject(index)
            val url = item.getString("url")
            SgdbGrid(
                id = item.getInt("id"),
                url = url,
                thumb = item.optString("thumb", url),
                width = item.optInt("width"),
                height = item.optInt("height"),
            )
        }
    }

    private suspend fun get(path: String): JSONObject = withContext(Dispatchers.IO) {
        val connection = URL("https://www.steamgriddb.com/api/v2/$path").openConnection() as HttpURLConnection
        try {
            connection.setRequestProperty("Authorization", "Bearer $apiKey")
            connection.setRequestProperty("Accept", "application/json")
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            when (val code = connection.responseCode) {
                in 200..299 -> JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                401, 403 -> throw SgdbException("SteamGridDB rejected the API key", authFailed = true)
                404 -> JSONObject()
                429 -> throw SgdbException("SteamGridDB says there were too many requests. Try again in a minute")
                else -> throw SgdbException("SteamGridDB error ($code)")
            }
        } catch (e: IOException) {
            throw SgdbException("Couldn't reach SteamGridDB. Check your internet connection")
        } catch (e: JSONException) {
            throw SgdbException("SteamGridDB sent an answer the app doesn't understand")
        } finally {
            connection.disconnect()
        }
    }
}
