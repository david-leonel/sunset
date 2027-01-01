# Sunset

A games launcher for Android handhelds, developed on an AYN Odin 3 Portal. It shows your ROMs and chosen apps in a
carousel, a row of tiles or one row per console, starts games in external emulators, and can be your home screen.

How the code is organized, its known problems and the plan for it are in
[docs/codebase-analysis.md](docs/codebase-analysis.md).

## How it works

Every game is a file Sunset finds in your ROM folders. The folder a file sits in decides its console (`gba/`,
`psx/`, ...), and the emulator is picked when you press A.

```mermaid
flowchart LR
    FOLDERS["ROM folders<br/>on your device"] --> SCANNER
    subgraph SUNSET ["Sunset"]
        SCANNER["Scanner"] --> DB[("Library<br/>database")]
        DB --> VIEW["Games view<br/>carousel, tiles or groups"]
        VIEW -->|"press A"| PICK["Pick an<br/>emulator"]
    end
    SGDB["SteamGridDB<br/>(optional)"] -.->|"covers"| DB
    PICK --> EMULATORS["Emulator app<br/>RetroArch, DuckStation, ..."]
```

The full explanation, with diagrams for scanning, keeping the library up to date, showing the tiles and choosing the
emulator, is in [docs/how-games-work.md](docs/how-games-work.md).

## Building

Requirements: JDK 17 or newer and the Android SDK with platform 37.2 (Android Studio installs both).

```
gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Install it with
`adb install -r app/build/outputs/apk/debug/app-debug.apk`, or open the folder in Android Studio and press Run.

Toolchain: Gradle 9.9.4, Android Gradle Plugin 9.5.3, Kotlin 2.5.0, Jetpack Compose (BOM 2026.12.00), Room 2.8.5.
Versions live in `gradle/libs.versions.toml`.

## First run

A short setup asks for the theme, menu style, titles, cover shape, sort order, background and colors (each with a
live preview), then for "All files access", your ROM folders and an optional SteamGridDB key. Choices are saved as
you go, and `Settings > Run setup again` brings it back.

## Themes

`Settings > Theme` switches the whole app between two looks:

- **Modern**: Material You. Colors from your wallpaper, rounded shapes, the system font.
- **Retro**: pixel art in a warm 70s palette: butter yellow paper, tomato, marigold, mint, teal and deep teal,
  with soft edges and translucent shadows instead of black outlines. Pixel fonts, corners cut in pixel steps,
  window-style menus with "- + x" title bars and pixel hearts for favorites. In the Carousel and Groups styles
  every game is a 3D case with a spine (the cover art wrapping round, with the title down it): the cases on
  either side turn to face the middle, and the one in focus is held at an angle and sways slowly. The item in
  focus is marked by pixel corner brackets that move in and out. Launching a game lifts its case off the carousel:
  it springs to the middle of the screen with a tilt while a dithered pixel dissolve in deep teal spreads out from
  it, then waits there, swaying, with the title typed out over a loading bar. Coming back, the case drops back
  into its place as the screen clears. Waits get retro loaders: marching blocks while scanning, an
  hourglass with typed-out text at start-up, and a segment bar while a game launches. The backgrounds become pixel
  art with a faint linen texture: "Dithered sky", "Pixel desktop" (old OS windows drifting past sparkles),
  "Pixel sunset" (the Waves style: a striped sun setting over the sea, its rays turning slowly while its
  reflection sways and glints come and go on the water) and a pixelated "Game artwork". They redraw 15 times a
  second.

## Descriptions and videos (ScreenScraper)

In the Retro theme's Groups menu style, a game that stays in focus for a moment gets its description, its year,
genre and player count (in the box at the bottom, typed out) and a short gameplay video, played without sound in a
pixel-art TV in front of its case. They come from [ScreenScraper](https://www.screenscraper.fr), like in ES-DE and
RetroHrai, and are fetched on demand: the first time you stay on a game, one lookup and one video download (a few
MB). Both are kept, videos up to 1 GB (the ones played longest ago are deleted first). Games are found by their
file's checksums and size, or by name for large disc images and for recomps. A game without a cover also gets
ScreenScraper's box art.

You need a free ScreenScraper account: enter it under `Settings > Descriptions and videos`. It stays on the device
and isn't in backups. The build also needs Sunset's ScreenScraper developer credentials, which are kept out of git.
Put them in `local.properties`:

```
screenscraper.devid=...
screenscraper.devpassword=...
```

(or set `SCREENSCRAPER_DEVID` and `SCREENSCRAPER_DEVPASSWORD`). Without them, descriptions and videos are off.
For testing, debug builds accept `screenscraper.apibase=http://localhost:8080/api2/` to use a stand-in server
through `adb reverse`; release builds always use ScreenScraper.

The Retro fonts are [Pixelify Sans](https://github.com/eifetx/Pixelify-Sans) and
[Press Start 2P](https://fonts.google.com/specimen/Press+Start+2P), both under the SIL Open Font License 1.1. They are
bundled in `app/src/main/res/font`, with their licenses in `app/src/main/assets/licenses`.

To use Sunset as your home screen: Android `Settings > Apps > Default apps > Home app`, then choose Sunset.

## ROM folder layout

One subfolder per system inside the folder you pick, named as in ES-DE:
`psx`, `ps2`, `psp`, `psvita`, `gc`, `wii`, `switch`, `nds`, `n64`, `snes`, `nes`, `gb`, `gbc`, `gba`, `genesis`,
`mastersystem`, `gamegear`, `saturn`, `dreamcast`, `pcengine`, `neogeo`, `arcade`, `xbox`, `xbox360`, `atari2600`.
Alternative folder names are listed in
[data/Platforms.kt](app/src/main/kotlin/io/github/davidleonel/sunset/data/Platforms.kt).

You can add several ROM folders, for example one on internal storage and one on the SD card.

PS Vita games are small `.psvita` text files whose first line is the title id (for example `PCSE00120`), as in ES-DE.

## Recomps (Peanuts Native, Banana Native, Recompa)

Games that run natively instead of in an emulator are listed in the Groups menu style's **Recomps** view, one row per
app. In the other menu styles each app is a system of its own ("Peanuts Native", "Banana Native", "Recompa").

**[Peanuts Native](https://github.com/igawa6/peanuts-native)** builds Switch games you own into native code and plays
them in its own app. Sunset lists every game it has finished building. Set it up once:

1. In Peanuts Native: `Settings > Library > Add folder > Frontend`, and pick a folder inside your ROM folder, for
   example `ROMs/peanutsnative` (any name works, `ROMs/switch` too).
2. Peanuts Native then keeps one small `<game name> [<title ID>].nutshell` file there per built game. Sunset finds
   them on its next scan, and pressing A hands the file back to Peanuts Native, which starts the game (or opens itself
   on that game if it needs something first, such as a rebuild after an update).

**Banana Native** (`moceure/BananaNative`, the Switch 2 app Peanuts Native was forked from) has no such list. Frontends
list its games by their `.nup` files, so put those in `ROMs/banananative`, as its own instructions for ES-DE do.
Pressing A hands the file to Banana Native: a game whose build is ready starts at once, any other opens Banana Native
on that game.

**[Recompa](https://recompa.app)** installs native ports from their authors' GitHub as ordinary Android apps. Sunset
lists every app that Recompa installed and that Recompa's catalog lists as a port, with the catalog's name and cover
(no SteamGridDB key needed). Nothing to set up. Emulators and tools Recompa installs (Winlator, NetherSX2, ...) stay on
the Apps page, and so do ports you installed some other way. To fetch this, Sunset downloads Recompa's public catalog
(about 2 MB) at most once a day, and only while Recompa is installed.

## Controls

| Input | Action |
|---|---|
| D-pad left / right | Move through the games |
| A | Launch the selected game. Groups: launches when you let go; hold it for half a second to open the game info instead |
| X or Y | Edit the selected game (Groups: X edits, Y opens the console's menu to collapse it or change its sort order) |
| L1 / R1 | Previous / next platform (Groups: Favorites and collections) |
| L2 / R2 | Previous / next letter (A-Z order), otherwise ten games back / ahead |
| D-pad down / up | Tiles view: move to the dock and back. Groups: move between consoles; up from the first one reaches the view menu, A opens it. A on a collapsed console opens it again. In the Android view the D-pad moves through the apps as on the Apps page, and up from the top row reaches the view menu |
| D-pad left / right on the top bar | Groups: move between the view menu, Search and Settings |
| Select | Apps page |
| Start | Settings |
| B | Back |
| Touch | Tap the selected game to launch it, long-press to edit (Groups: long-press opens the game info) |

**Game info (Groups):** hold A on a game, or long-press it, to see everything about it over the games view: its
case (or its video), platform, ScreenScraper's description and facts (with an account), and its place in the library:
the emulator it plays with, when it was last played and added, its file, size and folder, and its collections. In
there, A plays, X edits, Y favorites, up / down scroll the description and B closes. The buttons can be tapped too.

**Search (Groups):** the magnifier left of Settings (or up to the top bar, right, A) drops down a search over every
game on every console and every app, from any view. Matching ignores case, accents and punctuation, and every word
you type must appear in the title or the console's name ("mario gba"). Titles that start with what you typed come
first. With nothing typed it lists the games you played last. Down (or the keyboard's search key) moves into the
results; A plays, X goes to the game (switching to its view and console), up from the first result goes back to the
field and B closes. On the touch screen, tap a result to play it or long-press it to go to it.

If A and B are the wrong way round: `Settings > Swap A and B buttons`.

## Artwork

1. Create a free account at steamgriddb.com and copy the API key from your profile preferences.
2. Paste it in `Settings > Artwork > SteamGridDB API key`. Sunset checks the key, then fetches covers for every game
   in the background.
3. Wrong or missing cover? Edit the game (long-press or X / Y): rename it to the game's real name, use
   **Find artwork online** to pick a cover, or **Choose image from device**. Covers you pick yourself are kept.

Covers are stored in the app's private storage, so they work offline. With the "Game artwork" background, wide hero
images are fetched as well.

## Collections

Group any games you like, for example every Metroid game across NES, SNES and GBA.

- **Add a game:** edit it (X / Y or long-press), choose **Add to a collection**, then tick a collection or choose
  **New collection**. A game can be in several collections.
- **Browse:** each collection with games gets its own pill after Favorites. L1 / R1 move through it like a platform.
- **Remove a game:** while a collection's pill is selected, edit the game and choose **Remove from** that collection.
  Its other collections are listed separately. Anywhere else, untick the collection in **Collections**. A collection
  whose last game is removed loses its pill until you add a game again.
- **Manage:** `Settings > Collections` creates, renames and deletes collections. Deleting a collection never deletes
  its games.

Collections are included in backups.

## Apps and shortcuts

Every app with a launcher icon is listed on the Apps page. Long-press (or X / Y) to add an app to the games view, hide
it, put it in the dock or uninstall it. Pinned shortcuts from other apps only arrive while Sunset is the default home
app; they show up on the Apps page.

## Backup

`Settings > Backup` saves the library edits, favorites, dock, settings and artwork into one ZIP file (the API key is
left out). After a reinstall, add your ROM folders again once so emulators can open the games.

## Emulators

Which emulators Sunset knows, and how it starts each one, is defined in
[data/Emulators.kt](app/src/main/kotlin/io/github/davidleonel/sunset/data/Emulators.kt). Systems, folder names
and file extensions are in [data/Platforms.kt](app/src/main/kotlin/io/github/davidleonel/sunset/data/Platforms.kt).
`Settings > Emulators` shows which ones are installed and lets you pick one per system; editing a game lets you pick
one for that game.
