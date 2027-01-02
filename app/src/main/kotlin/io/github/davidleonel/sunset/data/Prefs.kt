package io.github.davidleonel.sunset.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A ROM folder: its real path, plus the folder-picker URI that gives this app (and, through it, emulators) access. */
data class RomRoot(val path: String, val uri: String?)

/** Small key/value settings. Everything that isn't a game lives here. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("sunset", Context.MODE_PRIVATE)

    /** All ROM folders. */
    var romRoots: List<RomRoot>
        get() {
            val json = sp.getString("rom_roots", null) ?: return emptyList()
            return try {
                val array = JSONArray(json)
                (0 until array.length()).map {
                    val item = array.getJSONObject(it)
                    RomRoot(item.getString("path"), item.optString("uri").ifEmpty { null })
                }
            } catch (e: Exception) {
                emptyList()
            }
        }
        set(value) {
            val array = JSONArray()
            value.forEach { array.put(JSONObject().put("path", it.path).put("uri", it.uri.orEmpty())) }
            sp.edit().putString("rom_roots", array.toString()).apply()
        }

    /** The user's SteamGridDB API key (needed to fetch artwork). */
    var steamGridDbKey: String?
        get() = sp.getString("steamgriddb_key", null)
        set(value) = sp.edit().putString("steamgriddb_key", value).apply()

    /** Ids of games the automatic artwork lookup has already tried (so misses aren't retried forever). */
    var artTried: Set<String>
        get() = sp.getStringSet("art_tried", emptySet())?.toSet() ?: emptySet()
        set(value) = sp.edit().putStringSet("art_tried", value).apply()

    /** Swap the confirm/back buttons (for Nintendo-style A/B layouts). */
    var swapAB: Boolean
        get() = sp.getBoolean("swap_ab", false)
        set(value) = sp.edit().putBoolean("swap_ab", value).apply()

    var showTitles: Boolean
        get() = sp.getBoolean("show_titles", true)
        set(value) = sp.edit().putBoolean("show_titles", value).apply()

    /** Background drawn behind the games carousel and Apps page. */
    var backgroundStyle: BackgroundStyle
        get() = runCatching { BackgroundStyle.valueOf(sp.getString("bg_style", "") ?: "") }
            .getOrDefault(BackgroundStyle.NONE)
        set(value) = sp.edit().putString("bg_style", value.name).apply()

    var backgroundPalette: BackgroundPalette
        get() = runCatching { BackgroundPalette.valueOf(sp.getString("bg_palette", "") ?: "") }
            .getOrDefault(BackgroundPalette.DEVICE)
        set(value) = sp.edit().putString("bg_palette", value.name).apply()

    var animateBackground: Boolean
        get() = sp.getBoolean("bg_animate", true)
        set(value) = sp.edit().putBoolean("bg_animate", value).apply()

    /** The RetroAchievements account: the user name and their web API key (from the site's control panel). */
    var raUser: String?
        get() = sp.getString("ra_user", null)
        set(value) = sp.edit().apply { if (value == null) remove("ra_user") else putString("ra_user", value) }.apply()

    var raKey: String?
        get() = sp.getString("ra_key", null)
        set(value) = sp.edit().apply { if (value == null) remove("ra_key") else putString("ra_key", value) }.apply()

    /** Menu sounds (see ui/Feedback). */
    var sounds: Boolean
        get() = sp.getBoolean("sounds", true)
        set(value) = sp.edit().putBoolean("sounds", value).apply()

    /** Their volume, 0 to 1, on top of the device's media volume. */
    var soundVolume: Float
        get() = sp.getFloat("sound_volume", 0.6f)
        set(value) = sp.edit().putFloat("sound_volume", value).apply()

    /** A short vibration with each sound. */
    var vibration: Boolean
        get() = sp.getBoolean("vibration", true)
        set(value) = sp.edit().putBoolean("vibration", value).apply()

    var menuStyle: MenuStyle
        get() = runCatching { MenuStyle.valueOf(sp.getString("menu_style", "") ?: "") }
            .getOrDefault(MenuStyle.CAROUSEL)
        set(value) = sp.edit().putString("menu_style", value.name).apply()

    var appTheme: AppTheme
        get() = runCatching { AppTheme.valueOf(sp.getString("app_theme", "") ?: "") }
            .getOrDefault(AppTheme.MODERN)
        set(value) = sp.edit().putString("app_theme", value.name).apply()

    /** Hide the platform chips except for a moment after switching platforms with L1 / R1. */
    var autoHidePlatforms: Boolean
        get() = sp.getBoolean("auto_hide_platforms", false)
        set(value) = sp.edit().putBoolean("auto_hide_platforms", value).apply()

    /** Whether the first-run setup has been completed (or skipped). */
    var setupDone: Boolean
        get() = sp.getBoolean("setup_done", false)
        set(value) = sp.edit().putBoolean("setup_done", value).apply()

    /** Square (1:1) covers instead of portrait (2:3). Also decides which covers SteamGridDB is asked for. */
    var squareArt: Boolean
        get() = sp.getBoolean("square_art", false)
        set(value) = sp.edit().putBoolean("square_art", value).apply()

    var sortOrder: SortOrder
        get() = runCatching { SortOrder.valueOf(sp.getString("sort_order", "") ?: "") }
            .getOrDefault(SortOrder.RECENT)
        set(value) = sp.edit().putString("sort_order", value.name).apply()

    /** The row of button hints (A launch, X edit, ...) along the bottom of the games view. */
    var showHints: Boolean
        get() = sp.getBoolean("show_hints", true)
        set(value) = sp.edit().putBoolean("show_hints", value).apply()

    /** How blurred the "Game artwork" background is, 0 (sharp) to 1 (very soft). */
    var artBlur: Float
        get() = sp.getFloat("art_blur", 0.6f)
        set(value) = sp.edit().putFloat("art_blur", value).apply()

    /** How strongly the "Game artwork" background is darkened (or lightened in light mode), 0 to 1. */
    var artDim: Float
        get() = sp.getFloat("art_dim", 0.5f)
        set(value) = sp.edit().putFloat("art_dim", value).apply()

    /** The user's ScreenScraper account, for game descriptions and videos (their own daily quota). */
    var screenScraperUser: String?
        get() = sp.getString("ss_user", null)
        set(value) = sp.edit().putString("ss_user", value).apply()

    var screenScraperPassword: String?
        get() = sp.getString("ss_password", null)
        set(value) = sp.edit().putString("ss_password", value).apply()

    /** Download and play a short gameplay video of the game in focus. */
    var gameVideos: Boolean
        get() = sp.getBoolean("game_videos", true)
        set(value) = sp.edit().putBoolean("game_videos", value).apply()

    /** ES-DE's folder: null for the usual place (ES-DE on internal storage), [EsDe.OFF] to not use ES-DE. */
    var esDeFolder: String?
        get() = sp.getString("esde_folder", null)
        set(value) = sp.edit().apply { if (value == null) remove("esde_folder") else putString("esde_folder", value) }.apply()

    /** Ids of games whose cover the player removed, so ES-DE's cover isn't put back. */
    var esDeCoverSkip: Set<String>
        get() = sp.getStringSet("esde_cover_skip", emptySet())?.toSet() ?: emptySet()
        set(value) = sp.edit().putStringSet("esde_cover_skip", value).apply()

    /** Ids of games the hero image lookup has already tried. */
    var heroTried: Set<String>
        get() = sp.getStringSet("hero_tried", emptySet())?.toSet() ?: emptySet()
        set(value) = sp.edit().putStringSet("hero_tried", value).apply()

    var showDock: Boolean
        get() = sp.getBoolean("show_dock", true)
        set(value) = sp.edit().putBoolean("show_dock", value).apply()

    /** Groups menu style: consoles folded down to their name, by platform id ("__apps" for the apps row). */
    var collapsedGroups: Set<String>
        get() = sp.getStringSet("groups_collapsed", emptySet())?.toSet() ?: emptySet()
        set(value) = sp.edit().putStringSet("groups_collapsed", value).apply()

    /** Groups menu style: the sort order picked for one console. Consoles without one use [sortOrder]. */
    var groupSorts: Map<String, SortOrder>
        get() = try {
            val json = JSONObject(sp.getString("group_sorts", null) ?: "{}")
            json.keys().asSequence()
                .mapNotNull { key -> runCatching { key to SortOrder.valueOf(json.getString(key)) }.getOrNull() }
                .toMap()
        } catch (e: Exception) {
            emptyMap()
        }
        set(value) {
            val json = JSONObject()
            value.forEach { (groupId, order) -> json.put(groupId, order.name) }
            sp.edit().putString("group_sorts", json.toString()).apply()
        }

    /** Ids of the apps in the dock, in order (tiles view only). */
    var dockIds: List<Long>
        get() = try {
            val array = JSONArray(sp.getString("dock_ids", "[]"))
            (0 until array.length()).map { array.getLong(it) }
        } catch (e: Exception) {
            emptyList()
        }
        set(value) {
            val array = JSONArray()
            value.forEach { array.put(it) }
            sp.edit().putString("dock_ids", array.toString()).apply()
        }

    // ---- backup ----

    /**
     * Every setting as JSON, for the backup file. The SteamGridDB key is left out on purpose (a
     * backup file can end up in a chat or a cloud drive), and so are the "already tried" lists, so
     * a restored library looks for whatever artwork is missing.
     */
    fun exportJson(): JSONObject {
        val result = JSONObject()
        for ((key, value) in sp.all) {
            if (key in EXCLUDED_FROM_BACKUP || value == null) continue
            val item = JSONObject()
            when (value) {
                is Boolean -> item.put("t", "b").put("v", value)
                is Int -> item.put("t", "i").put("v", value)
                is Long -> item.put("t", "l").put("v", value)
                is Float -> item.put("t", "f").put("v", value.toDouble())
                is String -> item.put("t", "s").put("v", value)
                is Set<*> -> item.put("t", "ss").put("v", JSONArray(value.map { it.toString() }))
                else -> continue
            }
            result.put(key, item)
        }
        return result
    }

    /** Replaces all settings with those from [json]. The API key and the ScreenScraper account stay as they are. */
    fun importJson(json: JSONObject) {
        val editor = sp.edit()
        for (key in sp.all.keys) {
            if (key !in KEPT_ON_RESTORE) editor.remove(key)
        }
        for (key in json.keys()) {
            if (key in EXCLUDED_FROM_BACKUP) continue
            val item = json.optJSONObject(key) ?: continue
            when (item.optString("t")) {
                "b" -> editor.putBoolean(key, item.getBoolean("v"))
                "i" -> editor.putInt(key, item.getInt("v"))
                "l" -> editor.putLong(key, item.getLong("v"))
                "f" -> editor.putFloat(key, item.getDouble("v").toFloat())
                "s" -> editor.putString(key, item.getString("v"))
                "ss" -> {
                    val array = item.getJSONArray("v")
                    editor.putStringSet(key, (0 until array.length()).map { array.getString(it) }.toSet())
                }
            }
        }
        // A restored setup counts as done: nobody wants the welcome pages after restoring.
        editor.putBoolean("setup_done", true)
        editor.apply()
    }

    private companion object {
        const val EMULATOR_PREFIX = "emu_"

        /** Secrets stay on the device: a backup file can end up in a chat or a cloud drive. */
        val KEPT_ON_RESTORE = setOf("steamgriddb_key", "ss_user", "ss_password", "ra_user", "ra_key")
        val EXCLUDED_FROM_BACKUP = KEPT_ON_RESTORE + setOf("art_tried", "hero_tried", "esde_cover_skip")
    }

    /** The emulators the user explicitly picked, by platform id. Platforms left out are "automatic". */
    fun emulatorChoices(): Map<String, String> =
        sp.all.mapNotNull { (key, value) ->
            if (key.startsWith(EMULATOR_PREFIX) && value is String) key.removePrefix(EMULATOR_PREFIX) to value else null
        }.toMap()

    /**
     * Calls [onChange] with the key of every setting that changes, on the main thread. Android
     * keeps only a weak reference to the listener, so the caller keeps the returned one.
     */
    fun listen(onChange: (String?) -> Unit): Any {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key -> onChange(key) }
        sp.registerOnSharedPreferenceChangeListener(listener)
        return listener
    }

    /** The emulator the user explicitly picked for a platform, or null for "automatic". */
    fun emulatorFor(platformId: String): String? = sp.getString("$EMULATOR_PREFIX$platformId", null)

    fun setEmulator(platformId: String, emulatorId: String?) {
        sp.edit().apply {
            if (emulatorId == null) remove("$EMULATOR_PREFIX$platformId") else putString("$EMULATOR_PREFIX$platformId", emulatorId)
        }.apply()
    }
}
