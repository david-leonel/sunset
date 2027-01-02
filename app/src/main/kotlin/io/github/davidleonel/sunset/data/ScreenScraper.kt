package io.github.davidleonel.sunset.data

import android.net.Uri
import io.github.davidleonel.sunset.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.CRC32
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** What ScreenScraper returned for one game. */
data class ScrapedGame(
    val id: Long?,
    val description: String?,
    val year: String?,
    val developer: String?,
    val publisher: String?,
    val genre: String?,
    val players: String?,
    /** Credentials removed, see [ScreenScraperClient.withCredentials]. */
    val videoUrl: String?,
    val coverUrl: String?,
    val backCoverUrl: String? = null,
    /** The disc or cartridge. */
    val mediaUrl: String? = null,
    /** The manual, a PDF. */
    val manualUrl: String? = null,
)

/**
 * A problem talking to ScreenScraper, in words for the user. [lasting] problems (credentials
 * rejected, daily limit reached) won't go away by trying the next game.
 */
class ScreenScraperException(message: String, val lasting: Boolean = false) : Exception(message)

/**
 * Minimal client for ScreenScraper's API v2 (https://api.screenscraper.fr/webapi2.php).
 *
 * Every request carries Sunset's developer credentials (from the build, see app/build.gradle.kts)
 * and, when set, the user's own account, which gives them their own daily quota. A game is found by
 * its file (checksums and size, which ScreenScraper needs to identify a ROM) or, failing that, by
 * its name.
 */
class ScreenScraperClient(private val user: String?, private val password: String?) {

    /** Looks [game] up. Null when ScreenScraper doesn't know it. */
    /** Checks the user's account: returns their ScreenScraper name, or throws why it doesn't work. */
    suspend fun checkAccount(): String = withContext(Dispatchers.IO) {
        val user = get("ssuserInfos.php", emptyList())?.optJSONObject("ssuser")
        user?.optString("id")?.ifEmpty { null }
            ?: throw ScreenScraperException("ScreenScraper rejected your username or password", lasting = true)
    }

    suspend fun lookup(game: Game): ScrapedGame? = withContext(Dispatchers.IO) {
        val system = SYSTEM_IDS[game.platformId]
        val file = game.path?.let(::File)?.takeIf { it.isFile && game.kind == GameKind.ROM }
        // By file first: exact, whatever the file is called. Only for files small enough to read quickly.
        if (file != null && file.length() in 1..MAX_HASHED_BYTES) {
            val hashes = hashes(file)
            val params = buildList {
                if (system != null) add("systemeid" to system.toString())
                add("romtype" to "rom")
                add("romnom" to file.name)
                add("romtaille" to file.length().toString())
                add("crc" to hashes.crc)
                add("md5" to hashes.md5)
                add("sha1" to hashes.sha1)
            }
            get("jeuInfos.php", params)?.optJSONObject("jeu")?.let { jeu -> parse(jeu)?.let { return@withContext it } }
        }
        // Then by name, best match first.
        val params = buildList {
            if (system != null) add("systemeid" to system.toString())
            add("recherche" to searchName(game.title))
        }
        val first = get("jeuRecherche.php", params)?.optJSONArray("jeux")?.let(::firstGame) ?: return@withContext null
        // Search results may leave out the media and texts; then fetch the game itself.
        if (first.has("medias") || first.has("synopsis")) return@withContext parse(first)
        val id = first.optString("id").toLongOrNull() ?: return@withContext null
        get("jeuInfos.php", listOf("gameid" to id.toString()))?.optJSONObject("jeu")?.let(::parse)
    }

    private fun firstGame(games: JSONArray): JSONObject? = (0 until games.length())
        .mapNotNull { games.optJSONObject(it) }
        .firstOrNull { it.optString("id").isNotEmpty() && !it.optBoolean("notgame", false) }

    /**
     * The "response" object, or null when the game isn't in ScreenScraper's database. Everything
     * else that goes wrong becomes a [ScreenScraperException].
     */
    private fun get(endpoint: String, params: List<Pair<String, String>>): JSONObject? {
        val url = withCredentials(BuildConfig.SS_API_BASE + endpoint + "?output=json&" +
            params.joinToString("&") { (key, value) -> "$key=${Uri.encode(value)}" })
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.setRequestProperty("User-Agent", "Sunset/${AppInfo.VERSION}")
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            val code = connection.responseCode
            val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            // Problems come as a short text instead of JSON. Only those are searched for error
            // messages: a game's description could contain the same words.
            if (!body.trimStart().startsWith("{")) {
                problem(code, body)?.let { throw it }
                if (code == 404 || body.contains("non trouvée") || body.contains("not found", ignoreCase = true)) return null
                throw ScreenScraperException("ScreenScraper error ($code)")
            }
            if (code == 404) return null
            if (code !in 200..299) throw problem(code, "") ?: ScreenScraperException("ScreenScraper error ($code)")
            // ScreenScraper sometimes leaves a comma before a closing brace (as Skyscraper notes).
            val json = JSONObject(body.replace(TRAILING_COMMA_OBJECT, "}").replace(TRAILING_COMMA_ARRAY, "]"))
            return json.optJSONObject("response")
        } catch (e: IOException) {
            throw ScreenScraperException("Couldn't reach ScreenScraper. Check your internet connection")
        } catch (e: JSONException) {
            throw ScreenScraperException("ScreenScraper sent an answer Sunset doesn't understand")
        } finally {
            connection.disconnect()
        }
    }

    /** ScreenScraper answers problems with a short text (in French or English) and a status code. */
    private fun problem(code: Int, body: String): ScreenScraperException? {
        val text = body.take(400)
        return when {
            text.contains("identifiants développeur") || (code == 403 && text.contains("developer", ignoreCase = true)) ->
                ScreenScraperException("ScreenScraper doesn't accept Sunset's developer ID", lasting = true)
            text.contains("Erreur de login") || code == 403 ->
                ScreenScraperException("ScreenScraper rejected your username or password. Check them in Settings", lasting = true)
            text.contains("quota", ignoreCase = true) || code == 430 ->
                ScreenScraperException("Your ScreenScraper limit for today is used up. It resets tomorrow", lasting = true)
            text.contains("non membres") || text.contains("non-registered", ignoreCase = true) || code == 401 ->
                ScreenScraperException("ScreenScraper only serves signed-in members right now. Add your account in Settings", lasting = true)
            text.contains("totalement fermé") || code == 423 ->
                ScreenScraperException("ScreenScraper is closed for maintenance. Try again later", lasting = true)
            text.contains("blacklisté") || code == 426 ->
                ScreenScraperException("ScreenScraper doesn't accept this version of Sunset", lasting = true)
            code == 429 -> ScreenScraperException("ScreenScraper is busy. Trying again in a moment")
            code == 431 -> ScreenScraperException("ScreenScraper's limit of unknown games for today is reached", lasting = true)
            else -> null
        }
    }

    /** Pulls the useful parts out of a ScreenScraper game. Null for entries that aren't games. */
    private fun parse(jeu: JSONObject): ScrapedGame? {
        val names = jeu.optJSONArray("noms")
        if (names != null && (0 until names.length()).any {
                names.optJSONObject(it)?.optString("text")?.contains("notgame", ignoreCase = true) == true
            }
        ) {
            return null
        }
        val medias = jeu.optJSONArray("medias")
        return ScrapedGame(
            id = jeu.optString("id").toLongOrNull(),
            description = localized(jeu.optJSONArray("synopsis"), "langue", LANGUAGES)?.trim()?.ifEmpty { null },
            year = earliestYear(jeu.optJSONArray("dates")),
            developer = jeu.optJSONObject("developpeur")?.optString("text")?.ifEmpty { null },
            publisher = jeu.optJSONObject("editeur")?.optString("text")?.ifEmpty { null },
            genre = jeu.optJSONArray("genres")?.let { genres ->
                (0 until genres.length()).asSequence()
                    .mapNotNull { genres.optJSONObject(it) }
                    // The main genre if one is marked, otherwise the first.
                    .sortedByDescending { it.optString("principale") == "1" }
                    .firstNotNullOfOrNull { localized(it.optJSONArray("noms"), "langue", LANGUAGES) }
            },
            players = jeu.optJSONObject("joueurs")?.optString("text")?.ifEmpty { null },
            videoUrl = media(medias, listOf("video-normalized", "video"))?.let(::withoutCredentials),
            coverUrl = media(medias, listOf("box-2D"))?.let(::withoutCredentials),
            backCoverUrl = media(medias, listOf("box-2D-back"))?.let(::withoutCredentials),
            mediaUrl = media(medias, listOf("support-2D"))?.let(::withoutCredentials),
            manualUrl = media(medias, listOf("manuel"))?.let(::withoutCredentials),
        )
    }

    /** The text of [items] in the first of [wanted] that is there (by [key]), or the first item's. */
    private fun localized(items: JSONArray?, key: String, wanted: List<String>): String? {
        if (items == null || items.length() == 0) return null
        val all = (0 until items.length()).mapNotNull { items.optJSONObject(it) }
        val pick = wanted.firstNotNullOfOrNull { want -> all.firstOrNull { it.optString(key) == want } } ?: all.firstOrNull()
        return pick?.optString("text")?.ifEmpty { null }
    }

    private fun earliestYear(dates: JSONArray?): String? {
        if (dates == null) return null
        return (0 until dates.length())
            .mapNotNull { dates.optJSONObject(it)?.optString("text")?.take(4)?.takeIf { year -> year.all(Char::isDigit) && year.length == 4 } }
            .minOrNull()
    }

    /** The URL of the first media of [types] (in that order), preferring the regions in [REGIONS]. */
    private fun media(medias: JSONArray?, types: List<String>): String? {
        if (medias == null) return null
        val all = (0 until medias.length()).mapNotNull { medias.optJSONObject(it) }
        for (type in types) {
            val ofType = all.filter { it.optString("type") == type && it.optString("url").isNotEmpty() }
            if (ofType.isEmpty()) continue
            val best = REGIONS.firstNotNullOfOrNull { region -> ofType.firstOrNull { it.optString("region") == region } } ?: ofType.first()
            return best.optString("url")
        }
        return null
    }

    /** Adds Sunset's and the user's credentials to a ScreenScraper URL (replacing any already there). */
    fun withCredentials(url: String): String {
        val base = withoutCredentials(url)
        val separator = if ('?' in base) "&" else "?"
        val parts = buildList {
            add("devid" to BuildConfig.SS_DEV_ID)
            add("devpassword" to BuildConfig.SS_DEV_PASSWORD)
            add("softname" to SOFTNAME)
            if (!user.isNullOrBlank() && !password.isNullOrEmpty()) {
                add("ssid" to user.trim())
                add("sspassword" to password)
            }
        }
        return base + separator + parts.joinToString("&") { (key, value) -> "$key=${Uri.encode(value)}" }
    }

    companion object {
        const val SOFTNAME = "Sunset"

        /** True when this build has Sunset's developer credentials, so ScreenScraper can be used at all. */
        val available: Boolean get() = BuildConfig.SS_DEV_ID.isNotEmpty()

        /** Files up to this size are identified by their checksums; bigger ones by name (reading them takes too long). */
        private const val MAX_HASHED_BYTES = 256L * 1024 * 1024

        // Android's regex engine wants the closing brace and bracket escaped.
        private val TRAILING_COMMA_OBJECT = Regex(""",\s*\}""")
        private val TRAILING_COMMA_ARRAY = Regex(""",\s*\]""")

        private val LANGUAGES = listOf("en", "us", "wor")
        private val REGIONS = listOf("us", "wor", "eu", "ss", "uk", "jp")
        private val CREDENTIAL_KEYS = setOf("devid", "devpassword", "softname", "ssid", "sspassword")

        /** ScreenScraper's system ids for Sunset's platforms (from Skyscraper's platforms_idmap.csv). */
        private val SYSTEM_IDS = mapOf(
            "nes" to 3, "snes" to 4, "n64" to 14, "gb" to 9, "gbc" to 10, "gba" to 12, "nds" to 15,
            "gc" to 13, "wii" to 16, "switch" to 225, "psx" to 57, "ps2" to 58, "psvita" to 62, "psp" to 61,
            "genesis" to 1, "mastersystem" to 2, "gamegear" to 21, "saturn" to 22, "dreamcast" to 23,
            "pcengine" to 31, "neogeo" to 142, "arcade" to 75, "xbox" to 32, "xbox360" to 33, "atari2600" to 26,
            "n3ds" to 17, "wiiu" to 18, "ps3" to 59, "windows" to 138,
            // Peanuts Native builds Switch games. Banana Native (Switch 2) and Recompa's ports are
            // searched by name without a system.
            PeanutsNative.PLATFORM_ID to 225,
        )

        /** Removes the credentials ScreenScraper puts in its media URLs, so they can be stored safely. */
        fun withoutCredentials(url: String): String {
            val question = url.indexOf('?')
            if (question < 0) return url
            val kept = url.substring(question + 1).split('&')
                .filter { it.isNotEmpty() && it.substringBefore('=').lowercase() !in CREDENTIAL_KEYS }
            return url.substring(0, question) + if (kept.isEmpty()) "" else "?" + kept.joinToString("&")
        }

        /** The title without bracketed tags such as "(USA)" or "[!]", which only confuse a name search. */
        fun searchName(title: String): String =
            title.replace(Regex("""\s*[(\[][^)\]]*[)\]]"""), "").trim().ifEmpty { title }
    }
}

private class Hashes(val crc: String, val md5: String, val sha1: String)

/** CRC32, MD5 and SHA-1 of [file] in one read. */
private fun hashes(file: File): Hashes {
    val crc = CRC32()
    val md5 = MessageDigest.getInstance("MD5")
    val sha1 = MessageDigest.getInstance("SHA-1")
    val buffer = ByteArray(1 shl 16)
    file.inputStream().use { input ->
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            crc.update(buffer, 0, read)
            md5.update(buffer, 0, read)
            sha1.update(buffer, 0, read)
        }
    }
    fun ByteArray.hex() = joinToString("") { "%02X".format(it) }
    return Hashes("%08X".format(crc.value), md5.digest().hex(), sha1.digest().hex())
}
