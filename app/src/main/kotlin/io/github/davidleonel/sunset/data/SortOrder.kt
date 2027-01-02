package io.github.davidleonel.sunset.data

/** How the games view is ordered. */
enum class SortOrder(val label: String, val description: String) {
    RECENT("Recently played", "What you played last comes first. Games you haven't played are in A-Z order"),
    ALPHABETICAL("A-Z", "By title. L2 / R2 jump to the next or previous letter"),
    ADDED("Recently added", "Newest games first"),
    PLAY_TIME("Most played", "The games you played longest come first. Games you haven't played are in A-Z order"),
}
