package io.github.davidleonel.sunset.data

/** What is drawn behind the games carousel and the Apps page. */
enum class BackgroundStyle(val label: String) {
    NONE("None"),
    GRADIENT("Gradient"),
    SHAPES("Floating shapes"),
    WAVES("Waves"),
    /** The selected game's artwork, blurred and dimmed. */
    ARTWORK("Game artwork"),
}

/** Where the background colours come from. DEVICE follows the wallpaper (Material You). */
enum class BackgroundPalette(val label: String) {
    DEVICE("Device colors (Material You)"),
    OCEAN("Ocean"),
    SUNSET("Sunset"),
    FOREST("Forest"),
    LAVENDER("Lavender"),
    AMBER("Amber"),
    GRAPHITE("Graphite"),
}
