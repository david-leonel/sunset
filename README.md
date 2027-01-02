# Sunset

A games launcher for Android handhelds, developed on an AYN Odin 3 Portal. It shows your ROMs and chosen apps in a
carousel, a row of tiles or one console at a time, starts games in external emulators, and can be your home screen.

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
    ESDE["ES-DE's game lists<br/>and media (optional)"] -.->|"covers, descriptions,<br/>videos, manuals"| DB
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

GitHub Actions (`.github/workflows/build.yml`) builds the APK on every push and pull request and keeps it.

Toolchain: Gradle 9.9.4, Android Gradle Plugin 9.5.3, Kotlin 2.5.0, Jetpack Compose (BOM 2026.12.00), Room 2.8.5,
WorkManager 2.12.0. Versions live in `gradle/libs.versions.toml`.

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
  second. Once the case has landed, its disc slides out of its side and spins (a cartridge or game card rises out
  of the top instead), drawn in big pixels with the cover art as its label, or ES-DE's or ScreenScraper's picture
  of the real one. In the game info, left and right turn the case around to show the back of the box. Each console has a
  small pixel icon in its heading and in the bottom info bar.

Every page moves when you open it or move around it: covers rise into place from the middle out, list rows, apps,
dock icons and setup cards come in as a wave from the top left, what is in focus pops up a little, and menus float
down from their buttons. In Retro, titles type out and the motion goes in hard pixel steps. All of it is over in
well under a second.

`Settings > Animations` stops the motion that runs while nothing happens (the moving background and, in Retro, the
swaying case) to save battery. While a game runs, Sunset draws nothing and its timers stop.

## Home

In the Groups menu style Sunset starts on **Home** (the first entry of the view menu), and the Home button
and B with nothing open come back to it. It shows, top to bottom:

- **The game at the top:** the one played last ("Continue"), or the one in focus below: its cover (or the app's
  icon), which turns in whenever the game changes, its title, console, play time, achievements and description,
  over its background picture (ES-DE's fan art, SteamGridDB's hero image or its cover). A plays it, holding A opens its game info, X edits it.
- **Jump back in:** the games and apps started from Sunset, newest first (while nothing was played yet, the newest
  games in the library).
- **Your corner**, four cards:
  - **RetroAchievements:** your points, how many achievements you unlocked in the games Sunset matched, how many
    you mastered, and the badges of your unlocks of the last 30 days. Signed out, A opens Settings.
  - **Milestones:** ten trophies of Sunset's own, in bronze, silver and gold, worked out from your library (start a
    game, play for an hour, play on 3 systems, mark 10 favorites, put 5 games in a collection, 100 games, 50
    sessions, 10 hours, 5 hours in one game, 8 systems) and the next one to go for. A "Trophy unlocked" banner
    drops in the first time Home shows one you reached.
  - **Your play:** play time in all, sessions, games and systems, and bars for the systems you played longest.
  - **Pick for you:** a game you never started (or not for a month). Y shuffles, rolling through your games like
    a slot machine; A plays it.
- **Favorites** and **New in your library.**

The bottom info bar greets you with the day and the time, since the Groups style hides Android's status bar.

Up and down move between these rows (up from the top one reaches the top bar, down from the last one the status
button), left and right along one. The animations: the page slides in, covers rise into place one after the
other and pop up when in focus, the picture drifts slowly and, in Retro, comes and goes in a dithered dissolve,
titles type out, numbers count up, bars fill, and trophies glint now and then. With `Settings > Animations` off,
the picture and the glints hold still. Nothing runs while a game covers Sunset.

## Descriptions and videos (ES-DE, ScreenScraper)

Hold a game to open its game info: its description and facts, and its case. Once the game has a video, a "R1
Video" button shows under the case: R1 (or a tap on it, or a swipe to the right over the case) puts a short gameplay
video in the case's place, played without sound in a pixel-art TV (Retro) or a rounded frame (Modern). R1 again, a
tap on the TV or a swipe to the left brings the case back, and left and right turn it to show the back of the box. In the Retro theme's Groups menu style, a game that stays in focus for a
moment also shows its year, genre and player count after its title in the bottom info bar.

**ES-DE.** If you use [ES-DE](https://es-de.org) and scraped your games there, Sunset reads what ES-DE downloaded,
where it is, without copying it and without an account: `ES-DE/gamelists/<system>/gamelist.xml` for each game's
description, release year, developer, publisher, genre and players, and `ES-DE/downloaded_media/<system>/` for
its cover, back cover, physical media (the disc or cartridge), fan art or screenshot (the "Game artwork"
background), video and manual. `<system>` is the game's system folder (`psx`), and the files are named after the
game's path inside it, as ES-DE names them (`Multidisc/Game.m3u` has `covers/Multidisc/Game.png`). Sunset looks in
the `ES-DE` folder on internal storage; `Settings > Descriptions and videos > ES-DE's game data` picks another
folder or turns this off. ES-DE's data comes first: a game it has details for isn't looked up on ScreenScraper, and
its cover only goes to games without one (a cover you removed doesn't come back).

**ScreenScraper.** The rest come from [ScreenScraper](https://www.screenscraper.fr), like in ES-DE and RetroHrai,
and are fetched on demand: one lookup the first time you stay on a game, and one video download (a few MB) the
first time you open its game info. Both are kept, videos up to 1 GB (the ones played longest ago are deleted first). Games are found by their
file's checksums and size, or by name for large disc images and for recomps. A game without a cover also gets
ScreenScraper's box art. ScreenScraper's scans of the back of the box and of the disc or cartridge are used for the
turning case and the launch, and its manuals (PDF) open from the game info. Without them, Sunset prints a back of
its own (the title, a picture, the description, a barcode) and draws the disc.

## Manuals

In the game info, Select (or the Manual button) opens the game's manual over the whole screen: left and right turn
the pages, A zooms to the page's width (then up and down scroll), B closes. Sunset looks for a PDF you have first,
then ES-DE's, then ScreenScraper's:

- next to the game, with the same name: `ROMs/gba/Metroid Fusion (USA).pdf`
- in a `manuals` folder beside it: `ROMs/gba/manuals/Metroid Fusion (USA).pdf`
- in ES-DE's downloaded media: `ES-DE/downloaded_media/gba/manuals/Metroid Fusion (USA).pdf` (see above)

Downloaded manuals are kept up to 300 MB, the ones opened longest ago deleted first.

## RetroAchievements

Sign in under `Settings > RetroAchievements` with your user name and web API key (on retroachievements.org:
Settings, then Keys). The key stays on the device and isn't in backups; Sunset only reads your progress.

The bottom info bar then shows a trophy and "12/40" for the game in focus, the Home view your points and latest
unlocks, and the game info has an Achievements tab (L1): how many you unlocked (and how many in hardcore), your points, a progress bar, and every achievement
with its badge, what it asks, its points and when you earned it.

Games are found the way RetroAchievements' emulators find them: by a hash of the file (less a copier header for
SNES and PC Engine, in big-endian order for N64, a few parts of the file for the DS, the file's name for arcade),
which RetroAchievements lists for every version it supports. Cartridge systems, the DS and arcade are hashed this
way, also inside ZIP files. Disc systems and 7-Zip archives are found by name instead; the tab then says so, since
achievements only unlock with a version RetroAchievements supports. Each console's list of games is downloaded
once a week (RetroAchievements asks apps to cache it), and your progress in a game is read again after 30 minutes
or after you played it.

## Play time

Sunset times every game and app it starts, from the launch until it is back in front (the game closed, or you
pressed Home). The clock it uses stops while the device sleeps, so a game left paused with the screen off doesn't
count. Sessions shorter than 30 seconds don't count (a game that didn't start), and a restart in the middle loses
that session. The game info shows the total and the number of sessions, and "Most played" is a sort order. Play
time is kept in backups. No permission is needed.

## Sounds and vibration

Moving, picking, going back, opening menus and starting a game each have a sound: square and pulse waves like an
8-bit console's sound chip in the Retro theme, soft ticks in Modern. They are made in code, play on the media
volume, and a short vibration goes with each. `Settings > Sounds & vibration` has a switch for each and the
volume.

You need a free ScreenScraper account: enter it under `Settings > Descriptions and videos`. It stays on the device
and isn't in backups. The build also needs Sunset's ScreenScraper developer credentials, which are kept out of git.
Put them in `local.properties`:

```
screenscraper.devid=...
screenscraper.devpassword=...
```

(or set `SCREENSCRAPER_DEVID` and `SCREENSCRAPER_DEVPASSWORD`). Without them, only ES-DE's descriptions and videos
show.
For testing, debug builds accept `screenscraper.apibase=http://localhost:8080/api2/` to use a stand-in server
through `adb reverse`; release builds always use ScreenScraper.

The Retro fonts are [Pixelify Sans](https://github.com/eifetx/Pixelify-Sans) and
[Press Start 2P](https://fonts.google.com/specimen/Press+Start+2P), both under the SIL Open Font License 1.1. They are
bundled in `app/src/main/res/font`, with their licenses in `app/src/main/assets/licenses`.

The arcade names (`app/src/main/assets/arcade-names.tsv`) are made from ES-DE's `resources/MAME/mamenames.xml`, under
the MIT license (`app/src/main/assets/licenses/ES-DE-MIT.txt`), by `node tools/make-arcade-names.js mamenames.xml`.

To use Sunset as your home screen: `Settings > Default home app` opens Android's "Set Sunset as your default home
app?" dialog. Once it is, the same entry opens Android's home app page, to give the role to another app.

## ROM folder layout

One subfolder per system inside the folder you pick, named as in ES-DE:
`psx`, `ps2`, `ps3`, `psp`, `psvita`, `gc`, `wii`, `wiiu`, `switch`, `nds`, `n3ds`, `n64`, `snes`, `nes`, `gb`,
`gbc`, `gba`, `genesis`, `mastersystem`, `gamegear`, `saturn`, `dreamcast`, `pcengine`, `neogeo`, `arcade`, `xbox`,
`xbox360`, `atari2600`, `windows` (or `steam`). Alternative folder names are listed in
[assets/systems/platforms.json](app/src/main/assets/systems/platforms.json) (see Emulators, below). Games can be up
to three folders down.

You can add several ROM folders, for example one on internal storage and one on the SD card.

Moving games keeps them. If a game's file is gone from its place but turns up somewhere else in the same system
(the SD card shows up under a new name and you add its ROM folder, or you moved the file into a subfolder), the
game keeps its title,
favorite, covers, play time and collections, and the scan says "Library updated: 1 moved". Sunset matches the path
inside the system folder first (`psx/RPG/Game.chd`), then the file name, and only when exactly one game and one file
fit; otherwise the old game is removed and the new file added. Games on a card that is out stay until it is back.

Scans and artwork downloads run through Android's WorkManager, so one that is going on finishes even if Android
closes Sunset while a game runs.

A game made of several files is listed once:

- an `.m3u` playlist stands for the discs it lists (one file name per line, next to it or in a subfolder), which
  aren't listed themselves;
- without a playlist, only the first of `Game (Disc 1)`, `Game (Disc 2)`... is listed (also `Disk`, `CD`, letters
  and `(Disc 1 of 3)`), and you change discs in the emulator;
- the track files a `.cue` or `.gdi` sheet points to aren't listed.

Some systems have files of their own, as in ES-DE:

- PS Vita games are small `.psvita` text files whose first line is the title id (for example `PCSE00120`).
- A PS3 game is a folder named `<game>.ps3` (the game's files, `PS3_GAME` and the rest, inside), an `.iso`, or a
  `<game>.ps3` text file with the id of a game installed in the emulator (`BLUS30443`).
- Windows games are the `.desktop` shortcuts Winlator (and WinNative) export for frontends, or a `.steam` file
  holding the game's Steam app id (`274190`) for GameNative or GameHub Lite. GameNative also takes `.epic`, `.gog`
  and `.amazon` files, and `.pcgame` for its custom games.

Arcade and Neo Geo games, named by their MAME short name (`sf2.zip`), get the game's full name ("Street Fighter II:
The World Warrior") from a list made from ES-DE's MAME names. A name you edited stays.

## Recomps (Peanuts Native, Banana Native, Recompa)

Games that run natively instead of in an emulator are listed in the Groups menu style's **Recomps** view, one entry
per app in its menu. In the other menu styles each app is a system of its own ("Peanuts Native", "Banana Native", "Recompa").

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
| D-pad left / right | Move through the games (Groups: they go round, past the last comes the first) |
| A | Launch the selected game. Groups: launches when you let go; hold it for half a second to open the game info instead |
| X or Y | Edit the selected game (Groups: X edits, Y opens the sort menu) |
| L1 / R1 | Previous / next platform (Groups: Favorites and collections; in the game info, L1 changes tabs and R1 shows the video) |
| L2 / R2 | Previous / next letter (A-Z order), otherwise ten games back / ahead |
| D-pad down / up | Tiles view: move to the dock and back. Groups Home view: move between its rows. Groups (Emulation and Recomps): up from the games reaches the console's name and its sort button (left / right between them, A on the name drops down a menu of all consoles to pick from, A on the sort button the sort orders, B or down back to the games), up again the view menu, and down from the games the status button. In the Android view the D-pad moves through the apps as on the Apps page; up from the top row reaches the view menu and down from the bottom row the status button |
| D-pad left / right on the top bar | Groups: move between the view menu, Search and Settings |
| Select | Apps page |
| Start | Settings |
| B | Back (Groups: with nothing open, to the Home view) |
| Touch | Tap the selected game to launch it, long-press to edit (Groups: long-press opens the game info) |

**Game info (Groups):** hold A on a game, or long-press it, to see everything about it over the games view: its
case, platform, description and facts (ES-DE's or ScreenScraper's), and its place in the library: the emulator it
plays with, when it was last played and added, its play time, its file, size and folder, and its collections. In
there, A plays, X edits, Y favorites, up / down scroll, left / right turn the case to its back, R1 swaps the case for
the game's video in the TV and back (or swipe right over the case, left to bring it back), L1 switches to the
Achievements tab (when signed in to RetroAchievements), Select opens the manual and B closes. The buttons can be
tapped too.

**Search (Groups):** the magnifier left of Settings (or up to the top bar, right, A) drops down a search over every
game on every console and every app, from any view. Matching ignores case, accents and punctuation, and every word
you type must appear in the title or the console's name ("mario gba"). Titles that start with what you typed come
first. With nothing typed it lists the games you played last. Down (or the keyboard's search key) moves into the
results; A plays, X goes to the game (switching to its view and console), up from the first result goes back to the
field and B closes. On the touch screen, tap a result to play it or long-press it to go to it.

**Status (Groups):** the Groups menu style hides Android's status bar on every screen, Settings and the setup
included (swipe down from the top to see it for a moment). The bottom info bar, which shows the console and the game in focus (or the app, in the
Android view), has a battery button at the right instead: it shows a bolt while charging and turns red at 15%. Tap
it, or go down from the games and press A, to open the status panel: the time and date, then a line each
for battery, volume, brightness, Wi-Fi, mobile signal, Bluetooth, airplane mode, Do not disturb, VPN (while it is
on) and Android's settings, then your notifications. Up / down move, left / right set the volume and brightness, A
opens what is selected (Android's own Wi-Fi panel, Bluetooth page and so on, since apps can't switch those), X
clears a notification and B closes. Some lines need a one-time permission from Android's settings, which A on them
opens: brightness ("Modify system settings"), Do not disturb ("Do Not Disturb access") and notifications
("Notification access"). The Wi-Fi network's name isn't shown: it would need the location permission.

**Home:** while Sunset is the home app, the Home button goes back to the games view from anywhere (Settings, the
Apps page) and closes whatever is open; in the Groups style, to its Home view (see Home, above).

If A and B are the wrong way round: `Settings > Swap A and B buttons`.

## Artwork

1. Create a free account at steamgriddb.com and copy the API key from your profile preferences.
2. Paste it in `Settings > Artwork > SteamGridDB API key`. Sunset checks the key, then fetches covers for every game
   in the background.
3. Wrong or missing cover? Edit the game (long-press or X / Y): rename it to the game's real name, use
   **Find artwork online** to pick a cover, or **Choose image from device**. Covers you pick yourself are kept.

Covers are stored in the app's private storage, so they work offline. With the "Game artwork" background, wide hero
images are fetched as well. ES-DE's covers and fan art (see Descriptions and videos) go first and are read from
ES-DE's folder; SteamGridDB is only asked for games still without one.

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

Which emulators Sunset knows, and how it starts each one, is in
[assets/systems/emulators.json](app/src/main/assets/systems/emulators.json). Systems, their folder names, file
extensions and emulators in preference order are in
[assets/systems/platforms.json](app/src/main/assets/systems/platforms.json). `Settings > Emulators` shows which ones
are installed and lets you pick one per system; editing a game lets you pick one for that game.

**Fixing a launch without a new build.** Put a file with the same name in a `Sunset` folder on internal storage
(`/storage/emulated/0/Sunset/emulators.json` or `platforms.json`). It only needs what you change: an entry whose
`id` Sunset knows changes just the fields it has (a `launch` replaces the whole launch, a list the whole list), and an
entry with a new `id` is added. For example:

```json
{
  "emulators": [
    { "id": "winlator", "activity": "com.winlator.XServerDisplayActivity" }
  ]
}
```

```json
{
  "platforms": [
    { "id": "windows", "emulators": ["winlator", "gamenative"] }
  ]
}
```

The files are read again whenever you come back to Sunset after they changed, and the library is scanned again.
`Settings > Emulator and system files` says which files are in use and lists what is wrong in them (an unknown key,
a missing field, an emulator name a system lists but nobody defines). A new entry that is wrong is left out, and a
built-in one your changes made wrong stays as it was built in. The templates a launch can use (`{path}`, `{safuri}`, `{provider}`, `{name}`, `{content}`, `{store}`,
`{package}`, `{core}`, `{config}`) are described in
[docs/codebase-analysis.md](docs/codebase-analysis.md#45-launching-a-game).

The launches follow the ones ES-DE uses on Android, which its team tests on devices. Most emulators are handed the
game as a `content://` link instead of a path, so they don't need access to all files: either through the ROM folder
you picked in Settings (the folder's permission is passed on for that one file), or served by Sunset itself for the
emulators that ask for that (Eden, Panda3DS). If a folder was added before Sunset had its permission, add it again.
Where a system has emulators for different files (Windows: Winlator for `.desktop`, GameNative for `.steam`), each
game goes to one that can start it.

Systems: Nintendo 3DS (Azahar, Lime3DS, AzaharPlus, Citra, Mandarine, Panda3DS, RetroArch), Wii U (Cemu), PS3
(aPS3e, ARMSX3, EmuCoreC), Windows (Winlator and its forks, WinNative, GameNative, GameHub Lite) besides the older
ones.
