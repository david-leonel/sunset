package io.github.davidleonel.sunset.ui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.davidleonel.sunset.data.PeanutsNative
import io.github.davidleonel.sunset.data.Recompa

/**
 * Small pixel pictures of each console, for the Retro theme's console headings and the bottom info
 * bar: the shape a player would know it by (a Game Boy's screen and buttons, a PlayStation's round
 * lid, the Xbox's X). One colour, drawn like the other pixel icons.
 */
object ConsoleIcons {
    private val NES = PixelArt(
        "##############",
        "#............#",
        "#.##########.#",
        "#.##########.#",
        "#............#",
        "#............#",
        "#.##.##...##.#",
        "#............#",
        "##############",
    )
    private val SNES = PixelArt(
        "..##########..",
        ".#..........#.",
        "#...######...#",
        "#............#",
        "#.##......##.#",
        "#............#",
        ".#..........#.",
        "..##########..",
    )
    private val N64 = PixelArt(
        "....######....",
        "..##......##..",
        ".#....##....#.",
        "#....####....#",
        "#............#",
        "#.##..##..##.#",
        ".############.",
    )
    private val GAME_BOY = PixelArt(
        ".########.",
        "#........#",
        "#.######.#",
        "#.#....#.#",
        "#.#....#.#",
        "#.#....#.#",
        "#.######.#",
        "#........#",
        "#.#....#.#",
        "####..#..#",
        "#.#..#...#",
        "#........#",
        ".########.",
    )
    private val GBA = PixelArt(
        ".##############.",
        "#....######....#",
        "#.#..#....#..#.#",
        "###..#....#.#..#",
        "#.#..#....#....#",
        "#....######....#",
        ".##############.",
    )
    private val DS = PixelArt(
        ".##########.",
        "#.########.#",
        "#.#......#.#",
        "#.########.#",
        ".##########.",
        "............",
        ".##########.",
        "#.########.#",
        "#.#......#.#",
        "#.########.#",
        ".##########.",
    )
    private val GAMECUBE = PixelArt(
        "..########..",
        "..#......#..",
        "############",
        "#..######..#",
        "#.#......#.#",
        "#.#......#.#",
        "#.#......#.#",
        "#..######..#",
        "#..........#",
        "############",
    )
    private val WII = PixelArt(
        "..####..",
        ".#....#.",
        ".#.##.#.",
        ".#....#.",
        ".#....#.",
        ".#....#.",
        ".#....#.",
        ".#....#.",
        ".######.",
        "########",
    )
    private val SWITCH = PixelArt(
        ".##.########.##.",
        "#..##......##..#",
        "#.#.#......#.#.#",
        "#..##......##..#",
        "#..##......##.##",
        "#..##......##..#",
        ".##.########.##.",
    )
    private val PLAYSTATION = PixelArt(
        "################",
        "#....######....#",
        "#..##......##..#",
        "#.#..........#.#",
        "#..##......##..#",
        "#....######....#",
        "#.##........##.#",
        "################",
    )
    private val PS2 = PixelArt(
        "################",
        "#..............#",
        "################",
        "#..............#",
        "################",
        "#.##.......#.#.#",
        "################",
    )
    private val PSP = PixelArt(
        ".##############.",
        "#..#........#..#",
        "#.###......#.#.#",
        "#..#........#..#",
        "#...#......#...#",
        ".##############.",
    )
    private val GENESIS = PixelArt(
        "....########....",
        "################",
        "#.....####.....#",
        "#....#....#....#",
        "#....#....#....#",
        "#.....####.....#",
        "#.##...........#",
        "################",
    )
    private val MASTER_SYSTEM = PixelArt(
        "..############..",
        ".#............#.",
        "#..##########..#",
        "#..............#",
        "#.#.#.#....##..#",
        "################",
    )
    private val GAME_GEAR = PixelArt(
        "..############..",
        ".#...######...#.",
        "#.#..#....#..#.#",
        "###..#....#.#.##",
        "#.#..#....#..#.#",
        ".#...######...#.",
        "..############..",
    )
    private val SATURN = PixelArt(
        "################",
        "#....######....#",
        "#..##......##..#",
        "#..#........#..#",
        "#..##......##..#",
        "#....######....#",
        "#..............#",
        "#.##........##.#",
        "################",
    )
    private val DREAMCAST = PixelArt(
        "############",
        "#..######..#",
        "#.#......#.#",
        "#.#.####.#.#",
        "#.#.#..#.#.#",
        "#.#.#.##.#.#",
        "#.#......#.#",
        "#..######..#",
        "#.##....##.#",
        "############",
    )
    private val PC_ENGINE = PixelArt(
        "..##########..",
        "..#........#..",
        "##############",
        "#............#",
        "#.####..####.#",
        "#............#",
        "##############",
    )
    private val NEO_GEO = PixelArt(
        "################",
        "#..............#",
        "#.############.#",
        "#.############.#",
        "#..............#",
        "#.##........##.#",
        "################",
    )
    private val ARCADE = PixelArt(
        ".########.",
        "#.######.#",
        "#.#....#.#",
        "#.#....#.#",
        "#.######.#",
        "#........#",
        "##########",
        "#.#..#.#.#",
        "#........#",
        "#........#",
        "##########",
    )
    private val XBOX = PixelArt(
        "################",
        "#..............#",
        "#.####....####.#",
        "#...###..###...#",
        "#.....####.....#",
        "#...###..###...#",
        "#.####....####.#",
        "#..............#",
        "################",
    )
    private val XBOX_360 = PixelArt(
        "..############..",
        ".#............#.",
        "#..............#",
        "#.......##.....#",
        "#......#..#....#",
        "#.......##.....#",
        "#..............#",
        ".#............#.",
        "..############..",
    )
    private val ATARI_2600 = PixelArt(
        "....########....",
        "...#.#.#.#.#.#..",
        "################",
        "#.#.#........#.#",
        "#.#.#........#.#",
        "################",
        "################",
    )
    /** The 3DS: the DS's clamshell with a wider top screen and the circle pad. */
    private val N3DS = PixelArt(
        ".############.",
        "#.##########.#",
        "#.#........#.#",
        "#.#........#.#",
        "#.##########.#",
        ".############.",
        "..............",
        ".############.",
        "#.#.######...#",
        "###.#....#.#.#",
        "#...######...#",
        ".############.",
    )
    /** The Wii U's GamePad: a screen between two sticks, the D-pad and the buttons. */
    private val WII_U = PixelArt(
        "..############..",
        ".#............#.",
        "#.##.######.##.#",
        "#.##.#....#.##.#",
        "#....#....#....#",
        "#.#..#....#..#.#",
        "###..#....#.#.##",
        "#.#..######..#.#",
        ".#............#.",
        "..############..",
    )
    /** The first PS3: the rounded top and the disc slot. */
    private val PS3 = PixelArt(
        "..############..",
        ".#............#.",
        "#..............#",
        "#.############.#",
        "#..............#",
        "################",
        "#.#..........#.#",
        "################",
    )
    /** Windows: the four panes of its logo. */
    private val WINDOWS = PixelArt(
        "#####.#####",
        "#...#.#...#",
        "#...#.#...#",
        "#####.#####",
        "...........",
        "#####.#####",
        "#...#.#...#",
        "#...#.#...#",
        "#####.#####",
    )
    /** Recomps: a chip, for games built into native code. */
    private val CHIP = PixelArt(
        ".#.#.#.#.",
        "#########",
        "#.......#",
        "#.#####.#",
        "#.#...#.#",
        "#.#####.#",
        "#.......#",
        "#########",
        ".#.#.#.#.",
    )
    private val ANDROID = PixelArt(
        "..#....#..",
        "...####...",
        ".########.",
        "##.####.##",
        "##########",
        "..........",
        "##########",
        "##########",
        "##########",
        ".###..###.",
    )

    /** The picture for a console (a platform id), "android" for the Android view, or null. */
    fun of(platformId: String?): PixelArt? = when (platformId) {
        "nes" -> NES
        "snes" -> SNES
        "n64" -> N64
        "gb", "gbc" -> GAME_BOY
        "gba" -> GBA
        "nds" -> DS
        "n3ds" -> N3DS
        "gc" -> GAMECUBE
        "wii" -> WII
        "wiiu" -> WII_U
        "switch" -> SWITCH
        "psx" -> PLAYSTATION
        "ps2" -> PS2
        "ps3" -> PS3
        "psp", "psvita" -> PSP
        "genesis" -> GENESIS
        "mastersystem" -> MASTER_SYSTEM
        "gamegear" -> GAME_GEAR
        "saturn" -> SATURN
        "dreamcast" -> DREAMCAST
        "pcengine" -> PC_ENGINE
        "neogeo" -> NEO_GEO
        "arcade" -> ARCADE
        "xbox" -> XBOX
        "xbox360" -> XBOX_360
        "atari2600" -> ATARI_2600
        "windows" -> WINDOWS
        PeanutsNative.PLATFORM_ID, "banananative", Recompa.PLATFORM_ID -> CHIP
        "android" -> ANDROID
        "home" -> HOME
        else -> null
    }

    /** Not a console: the Home view's tag in the bottom info bar. */
    private val HOME = PixelArt(
        "......##......",
        "....##..##....",
        "..##......##..",
        "##..........##",
        ".#..........#.",
        ".#...####...#.",
        ".#...#..#...#.",
        ".#...#..#...#.",
        ".############.",
    )
}

/**
 * A console's picture in pixels of [cell], or nothing for an unknown console. Every icon uses the
 * same pixel size, so they look like one set; their sizes follow the consoles' shapes.
 */
@Composable
fun ConsoleIcon(platformId: String?, color: Color, modifier: Modifier = Modifier, cell: Dp = 2.dp) {
    val art = ConsoleIcons.of(platformId) ?: return
    PixelIcon(art, color, modifier.size(width = cell * art.columns, height = cell * art.rowCount))
}
