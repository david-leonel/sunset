package io.github.davidleonel.sunset.data

/*
 * What the Home view shows, worked out from the library alone: the games played last, the
 * favorites, the newest games, the play time, a game to try and Sunset's own milestones. Nothing
 * here needs an account or the network (RetroAchievements' trophies come on top, see RaSummary).
 */

private const val HOUR = 60L * 60 * 1000
private const val DAY = 24 * HOUR

/** How hard a milestone is, for its trophy's colour. */
enum class MilestoneTier { BRONZE, SILVER, GOLD }

/**
 * One of Sunset's own milestones: [current] of [target], in play time when [time], otherwise a count.
 * Reached when [current] gets to [target]; it is worked out again from the library every time, so it
 * can't be lost, only reached again.
 */
data class Milestone(
    val id: String,
    val title: String,
    /** What it asks, for example "Play one game for 5 hours". */
    val goal: String,
    val tier: MilestoneTier,
    val current: Long,
    val target: Long,
    val time: Boolean = false,
) {
    val unlocked: Boolean get() = current >= target
    val progress: Float get() = (current.toFloat() / target).coerceIn(0f, 1f)

    /** "3 h 10 min of 5 h", "4 of 8". */
    val progressText: String
        get() {
            val shown = current.coerceAtMost(target)
            return if (time) "${playTimeText(shown)} of ${playTimeText(target)}" else "$shown of $target"
        }
}

/** Like [formatPlayTime], but nothing reads "0 min" and less than a minute "<1 min". */
fun playTimeText(ms: Long): String = when {
    ms <= 0L -> "0 min"
    ms < 60_000L -> "<1 min"
    else -> formatPlayTime(ms)
}

/** Sunset's milestones, easiest first, from every entry in the library and the collections. */
fun milestones(games: List<Game>, collections: List<CollectionInfo>): List<Milestone> {
    val started = games.filter { it.lastPlayed > 0 || it.playCount > 0 }
    val totalMs = games.sumOf { it.playTimeMs }
    val longestMs = games.maxOfOrNull { it.playTimeMs } ?: 0L
    val systems = started.mapNotNull { it.platformId }.toSet().size.toLong()
    val sessions = games.sumOf { it.playCount }.toLong()
    val favorites = games.count { it.favorite }.toLong()
    val roms = games.count { it.kind == GameKind.ROM }.toLong()
    val biggestCollection = (collections.maxOfOrNull { it.gameIds.size } ?: 0).toLong()
    return listOf(
        Milestone("press_start", "Press start", "Start a game from Sunset", MilestoneTier.BRONZE, started.size.toLong(), 1),
        Milestone("warming_up", "Warming up", "Play for an hour in all", MilestoneTier.BRONZE, totalMs, HOUR, time = true),
        Milestone("explorer", "Explorer", "Play games on 3 systems", MilestoneTier.BRONZE, systems, 3),
        Milestone("curator", "Curator", "Mark 10 favorites", MilestoneTier.BRONZE, favorites, 10),
        Milestone("archivist", "Archivist", "Put 5 games in one collection", MilestoneTier.SILVER, biggestCollection, 5),
        Milestone("collector", "Collector", "Have 100 games in the library", MilestoneTier.SILVER, roms, 100),
        Milestone("regular", "Regular", "Play 50 sessions", MilestoneTier.SILVER, sessions, 50),
        Milestone("hooked", "Hooked", "Play for 10 hours in all", MilestoneTier.SILVER, totalMs, 10 * HOUR, time = true),
        Milestone("marathon", "Marathon", "Play one game for 5 hours", MilestoneTier.GOLD, longestMs, 5 * HOUR, time = true),
        Milestone("globetrotter", "Globetrotter", "Play games on 8 systems", MilestoneTier.GOLD, systems, 8),
    )
}

/** The milestone to show as the next one: the closest of those not reached yet, the easier tier first. */
fun nextMilestone(milestones: List<Milestone>): Milestone? =
    milestones.filter { !it.unlocked }.maxWithOrNull(compareBy<Milestone> { -it.tier.ordinal }.thenBy { it.progress })

/** The library in numbers, for the Home view's stats card. */
data class PlayStats(
    val totalMs: Long,
    val sessions: Int,
    /** Entries started from Sunset at least once. */
    val played: Int,
    /** Entries in the games view. */
    val library: Int,
    /** Systems with games in the games view. */
    val systems: Int,
    /** Play time per system (platform id), most first, at most four. */
    val bySystem: List<Pair<String, Long>>,
)

fun playStats(games: List<Game>): PlayStats {
    val inGames = games.filter { it.inGames }
    return PlayStats(
        totalMs = games.sumOf { it.playTimeMs },
        sessions = games.sumOf { it.playCount },
        played = games.count { it.lastPlayed > 0 || it.playCount > 0 },
        library = inGames.size,
        systems = inGames.mapNotNull { it.platformId }.toSet().size,
        bySystem = games.filter { it.playTimeMs > 0 && it.platformId != null }
            .groupBy { it.platformId!! }
            .map { (id, list) -> id to list.sumOf { it.playTimeMs } }
            .sortedByDescending { it.second }
            .take(4),
    )
}

/**
 * The games "Pick for you" chooses from: those never started, or else those not played for a
 * month, or else any game in the games view.
 */
fun pickPool(games: List<Game>, now: Long): List<Game> {
    val inGames = games.filter { it.inGames }
    inGames.filter { it.lastPlayed == 0L }.takeIf { it.isNotEmpty() }?.let { return it }
    inGames.filter { now - it.lastPlayed > 30 * DAY }.takeIf { it.isNotEmpty() }?.let { return it }
    return inGames
}

/** "Good morning" and so on, for the hour of the day (0-23). */
fun greeting(hour: Int): String = when (hour) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    in 18..22 -> "Good evening"
    else -> "Up late"
}

/** The Home view's lists. [recent] holds the newest games instead while nothing was played ([recentIsNew]). */
data class HomeLists(
    val recent: List<Game>,
    val recentIsNew: Boolean,
    val favorites: List<Game>,
    /** The newest games; empty while [recent] already shows them. */
    val added: List<Game>,
    val pickPool: List<Game>,
    val stats: PlayStats,
    val milestones: List<Milestone>,
) {
    /** Any of the games above, by id. */
    fun find(id: Long): Game? =
        recent.firstOrNull { it.id == id } ?: favorites.firstOrNull { it.id == id }
            ?: added.firstOrNull { it.id == id } ?: pickPool.firstOrNull { it.id == id }
}

/**
 * The Home view's lists from the games view ([games]) and the Apps page ([apps]): apps started from
 * Sunset count as played too.
 */
fun homeLists(games: List<Game>, apps: List<Game>, collections: List<CollectionInfo>, now: Long, rowSize: Int = 12): HomeLists {
    val everything = (games + apps).distinctBy { it.id }
    val played = everything.filter { it.lastPlayed > 0 }.sortedByDescending { it.lastPlayed }.take(rowSize)
    val newest = games.filter { it.kind == GameKind.ROM }
        .sortedWith(compareByDescending<Game> { it.addedAt }.thenBy { it.title.lowercase() })
        .take(rowSize)
    val recentIsNew = played.isEmpty()
    return HomeLists(
        recent = if (recentIsNew) newest else played,
        recentIsNew = recentIsNew,
        favorites = games.filter { it.favorite }
            .sortedWith(compareByDescending<Game> { it.lastPlayed }.thenBy { it.title.lowercase() })
            .take(rowSize * 2),
        added = if (recentIsNew) emptyList() else newest,
        pickPool = pickPool(games, now),
        stats = playStats(everything),
        milestones = milestones(everything, collections),
    )
}
