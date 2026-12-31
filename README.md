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

A short setup asks for the menu style, titles, cover shape, sort order, background and colors (each with a live
preview), then for "All files access", your ROM folders and an optional SteamGridDB key. Choices are saved as you
go, and `Settings > Run setup again` brings it back.

To use Sunset as your home screen: Android `Settings > Apps > Default apps > Home app`, then choose Sunset.

## ROM folder layout

One subfolder per system inside the folder you pick, named as in ES-DE:
`psx`, `ps2`, `psp`, `psvita`, `gc`, `wii`, `switch`, `nds`, `n64`, `snes`, `nes`, `gb`, `gbc`, `gba`, `genesis`,
`mastersystem`, `gamegear`, `saturn`, `dreamcast`, `pcengine`, `neogeo`, `arcade`, `xbox`, `xbox360`, `atari2600`.
Alternative folder names are listed in
[data/Platforms.kt](app/src/main/kotlin/io/github/davidleonel/sunset/data/Platforms.kt).

You can add several ROM folders, for example one on internal storage and one on the SD card.

PS Vita games are small `.psvita` text files whose first line is the title id (for example `PCSE00120`), as in ES-DE.

## Controls

| Input | Action |
|---|---|
| D-pad left / right | Move through the games |
| A | Launch the selected game |
| X or Y | Edit the selected game (Groups: X edits, Y opens the console's menu to collapse it or change its sort order) |
| L1 / R1 | Previous / next platform (Groups: Favorites and collections) |
| L2 / R2 | Previous / next letter (A-Z order), otherwise ten games back / ahead |
| D-pad down / up | Tiles view: move to the dock and back. Groups: move between consoles; up from the first one reaches the view menu, A opens it. A on a collapsed console opens it again |
| Select | Apps page |
| Start | Settings |
| B | Back |
| Touch | Tap the selected game to launch it, long-press to edit |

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
