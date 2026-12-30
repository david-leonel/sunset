package io.github.davidleonel.sunset.data

/** How the games view is laid out. */
enum class MenuStyle(val label: String) {
    /** One game always centred, the others slide past it. */
    CAROUSEL("Carousel"),

    /** A row of equally sized tiles with an outline on the selected one, plus an app dock. */
    TILES("Tiles"),
}

/** The dock holds at most this many apps. */
const val MAX_DOCK_APPS = 8
