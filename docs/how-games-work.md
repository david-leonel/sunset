# How Sunset finds, shows and launches games

Sunset doesn't download a game list. Every game is a file it found in your ROM folders. The **folder** a file sits in
decides its console, and the **emulator** is only picked at the moment you press A.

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

---

## 1. Finding games

Sunset reads the ROM folders you chose in the first-run setup or in `Settings > Library`. Inside each one it expects
**one folder per system**, named as in ES-DE:

```
ROMs/                                   <- the folder you picked
├── gba/                                -> Game Boy Advance
│   └── Advance Wars (USA).gba          -> "Advance Wars"
├── psx/                                -> PlayStation
│   └── Final Fantasy VII/              (subfolders are fine, up to 3 levels)
│       └── Final Fantasy VII (USA) (Disc 1).cue
├── ps2/                                -> PlayStation 2
│   └── God of War.iso
├── my stuff/                           x not a system name: skipped
└── notes.txt                           x not inside a system folder: skipped
```

The scanner (`data/RomScanner.kt`) only enters folders named after a known system (`gba`, `psx`, `ps2`, `gc`, ...).
Inside them it skips hidden files (names starting with a dot) and files whose extension doesn't belong to that system.
A folder can be a game too: on PS3, a folder named `<game>.ps3` is listed as one game and not looked into. Then the
files that are part of another game are left out:

```mermaid
flowchart LR
    A["Folder inside your<br/>ROM folder"] --> B{"System<br/>name?"}
    B -->|no| X1["Skipped"]
    B -->|yes| C["Each file in it,<br/>up to 3 levels deep"]
    C --> D{"Hidden?"}
    D -->|yes| X2["Skipped"]
    D -->|no| E{"Allowed<br/>extension?"}
    E -->|no| X3["Skipped"]
    E -->|yes| F{"Part of another<br/>game?"}
    F -->|"listed by an .m3u, a track<br/>of a .cue or .gdi, or a<br/>disc after the first"| X4["Skipped"]
    F -->|no| G["Game: system from the folder,<br/>title from the file name"]
```

- An `.m3u` playlist stands for the discs it lists; they aren't listed themselves.
- The tracks a `.cue` or `.gdi` sheet points to aren't listed. Sheets are only read in folders that also hold other
  game files, since a folder of `.cue` files with `.bin` tracks has nothing to hide.
- Without a playlist, `Game (Disc 1)`, `Game (Disc 2)`... (also `Disk`, `CD`, letters, `(Disc 1 of 3)`) are listed
  once, as the first disc, so the game keeps that file's path and everything saved with it.

Folder names are matched ignoring upper and lower case, and most systems accept several names. The full list is in
`assets/systems/platforms.json`, which a `platforms.json` of your own can change (section 5). Some examples:

| System | Folder names | File extensions |
|---|---|---|
| Game Boy Advance | `gba` | `gba zip 7z` |
| PlayStation | `psx ps1 psone playstation` | `cue chd iso pbp m3u` |
| PlayStation 2 | `ps2` | `iso chd cso gz m3u` |
| PlayStation 3 | `ps3` | `iso ps3` (and `.ps3` folders) |
| Nintendo GameCube | `gc gamecube` | `iso gcm rvz ciso gcz wia tgc m3u` |
| Nintendo Switch | `switch nsw` | `nsp xci nro` |
| Nintendo 3DS | `n3ds 3ds` | `3ds 3dsx app axf cci cxi elf z3dsx zcci zcxi zip 7z` |
| Windows | `windows steam` | `desktop steam epic gog amazon pcgame` |

### Titles

The title comes from the file name: the extension and anything in `( )` or `[ ]` are removed, underscores become
spaces, and an article at the end moves to the front.

| File name | Title |
|---|---|
| `Advance Wars (USA).gba` | Advance Wars |
| `Legend of Zelda, The (USA).sfc` | The Legend of Zelda |
| `Super_Mario_Bros_[!].nes` | Super Mario Bros |
| `Final Fantasy VII (USA) (Disc 1).cue` | Final Fantasy VII |
| `arcade/sf2.zip` | Street Fighter II: The World Warrior |

Arcade and Neo Geo files are named after MAME's short names, so their title is the game's full name from
`assets/arcade-names.tsv` (made from ES-DE's MAME names), without the version and region in brackets and only the
first of the names it was sold under. A set the list doesn't know keeps its file name.

You can rename any game later from its edit menu (X or long-press). Your title is kept on every future scan. A title
nobody edited (still the one made from the file name) follows the scanner when it changes, which is how arcade games
already in the library got their full names.

### When a scan runs

- When Sunset starts.
- When you return to it, if the last scan is more than 30 seconds old.
- When you return to it after changing your own `emulators.json` or `platforms.json` (section 5).
- When you add or remove a ROM folder, or restore a backup.
- When you press `Settings > Rescan library`.

Scans run through Android's WorkManager (`work/LibraryWork.kt`, `ScanWorker`), as one unique job: an automatic scan
asked for while one runs is dropped, and one you asked for (or a change of folders) restarts it. So a scan finishes
even if Android closes Sunset while a game runs; the next time Sunset is in front it shows the result. The artwork
lookup (`ArtworkWorker`) works the same way and waits for a network connection.

---

## 2. Keeping the library up to date

A scan doesn't rebuild the library. It compares what's on storage with the database, **by file path**, and looks
for games that moved (`LibraryRepository.plan`):

```mermaid
flowchart TD
    SCAN["Files found on storage"] --> CMP{"Same path in<br/>the database?"}
    CMP -->|"in both"| KEEP["Kept, with your title, favorite,<br/>cover and collections"]
    CMP -->|"only on storage"| MOVED{"A game gone from its path<br/>with the same system and the<br/>same place or file name?"}
    MOVED -->|"exactly one"| MOVE["That game moves to the new path<br/>and keeps everything"]
    MOVED -->|"none, or several"| ADD["Added as a new game"]
    CMP -->|"only in the database,<br/>not moved"| GONE{"Folder<br/>readable?"}
    GONE -->|yes| DEL["Removed from the library<br/>and from its collections"]
    GONE -->|"no, e.g. SD card out"| WAIT["Kept until the folder<br/>can be read again"]
```

A game counts as moved when its file is gone and a new file fits it:

1. the same system and the same path inside the system folder: `/storage/AAAA-1111/ROMs/psx/RPG/Game.chd` and
   `/storage/BBBB-2222/ROMs/psx/RPG/Game.chd` (an SD card under a new name, once you add its ROM folder);
2. otherwise the same system and the same file name: `psx/Game.chd` moved to `psx/RPG/Game.chd`.

Each step only matches when exactly one game and one file fit, so two `Game.chd` in different folders are never
guessed. A moved game keeps its row (`GameDao.setPath`): title, favorite, covers, play time, collections,
descriptions and achievements stay. The scan's message counts them ("Library updated: 1 moved").

---

## 3. How it knows the console

The **folder decides the console**; the extension only filters which files count. The same kind of file can belong
to different systems:

| File | System |
|---|---|
| `ROMs/psp/Game.iso` | PlayStation Portable |
| `ROMs/ps2/Game.iso` | PlayStation 2 |
| `ROMs/gc/Game.iso` | Nintendo GameCube |

Each game is saved with that system's id (`platformId`, for example `gba`). The grey line on a tile ("Game Boy
Advance") is that system's name.

**One exception: Peanuts Native.** Its games aren't files you put somewhere. Peanuts Native keeps its library to
itself, but can keep one entry file per game that is ready to play in a folder you pick (its `Settings > Library >
Add folder > Frontend`), which is how frontends list its games. `data/PeanutsNative.kt` looks for those entries in each
ROM folder and in every folder one level down, whatever the folder is called:

- An entry is named `<game name> [<title ID>].nutshell` and holds two lines, `Peanuts Native <app id>` and the title
  ID. Only files whose first line starts that way count, so a stray `.nutshell` file isn't listed.
- Entries become games of the "Peanuts Native" system (`platformId` `peanuts`), marked as a recomp in
  `data/Platforms.kt`. The Groups menu style shows recomps under Recomps instead of Emulation.
- Launching hands the entry's path to Peanuts Native's launch alias for frontends
  (`dev.nxnative.android.peanuts/.Launch`, extra `game`), as in its own ES-DE and Daijisho instructions.
- Peanuts Native adds an entry when a build finishes and removes it when the game leaves its library, so the next
  scan adds or removes the game in Sunset too.

The format and the launch are documented in Peanuts Native's `peanuts-docs/players/LAUNCHERS.md`.

**Banana Native** (Switch 2, the app Peanuts Native was forked from) has no entry files: frontends list its `.nup` game
files, so it is an ordinary system with the folder `banananative` and the extension `.nup`. Launching uses the same
alias as Peanuts Native (`dev.bananative.android/.Launch`, extra `game`). It starts a game whose build is ready and
opens Banana Native on any other. Its contract is in its `android/FRONTENDS.md`; the original repository
(`moceure/BananaNative`) is gone, copies such as `Raphix91/BananaNative` keep it.

**Recompa** ports aren't files at all: Recompa installs each port as its own Android app. They are found among the
installed apps (`data/AppSync.kt`, `data/Recompa.kt`):

- An app counts when Android recorded Recompa (`io.github.kalasyan.recompa`) as its installer and Recompa's catalog
  (`https://recompa.app/index.json`) lists its package as a port. Emulators and tools that Recompa also installs aren't
  ports in the catalog, so they stay on the Apps page.
- Such an app is saved with `platformId` `recompa` and goes to the games view, titled with the catalog's name. It
  launches like any app, and its cover is the catalog's (`ArtworkRepository.applyCatalogCovers`).
- The catalog is downloaded only while Recompa is installed, at most once a day (with its ETag, so an unchanged one
  isn't downloaded again). It is read as a stream and only package, name and cover are kept, in
  `files/recompa-catalog.json`.

---

## 4. From the database to the tiles

All games are rows in one database table. The app watches that table, so any change (a scan, a rename, a downloaded
cover) shows up on screen right away.

```mermaid
flowchart TD
    DB[("Database<br/>games table")] -->|"every change"| ROOT["GamesRoute:<br/>keep games-view entries"]
    ROOT --> STYLE{"Menu<br/>style"}
    STYLE -->|"Carousel or Tiles"| FILTER["GamesScreen:<br/>filter by the selected pill,<br/>then sort"]
    STYLE -->|Groups| GROUPS["GroupsScreen:<br/>filter by the selected pill,<br/>one sorted row per console"]
    FILTER -->|Tiles| TILES["TileRow"]
    FILTER -->|Carousel| CAROUSEL["Carousel"]
    TILES --> CARD["One GameCard per game"]
    CAROUSEL --> CARD
    GROUPS --> CARD
    CARD --> COVER{"Cover?"}
    COVER -->|yes| IMG["Cover image"]
    COVER -->|no| TEXT["System name<br/>and title as text"]
```

- **Games view entries:** every ROM, plus any Android apps you moved into the games view.
- **Pills**, in this order: All, Favorites (if any), your collections that have games, one pill per system that has
  games, and Apps (if any apps are in the games view). L1 / R1 move between them.
- **Sort order** (`Settings > Sort order`): recently played, A-Z, or recently added.
- **Tiles** (`ui/TilesView.kt`) show as many equal tiles as fit, with an outline on the selected one. **Carousel**
  keeps the selected game in the middle.
- **Groups** (`ui/GroupsScreen.kt`) shows one console at a time, filling the screen. Its name, at the top left, is a
  button: A on it (up from the games to reach it) or a tap drops down a menu of every console, A-Z by name, with apps
  in the games view as a last "Apps" console, and picking one shows it instead. The console you pick stays picked for
  each view and pill until you open Settings or the Apps page. The console is a carousel with the selected game in the middle at full size,
  the rest smaller and faded. It loops as soon as it has two games (past the last game comes the first again), so
  there are games on both sides of the first one. A bar along the bottom, fixed like the top one, shows the console's
  name and the selected game's title. Each console has its own sort order (the button next to its name, or Y);
  consoles you haven't changed use `Settings > Sort order`. It is saved (`group_sorts` in `data/Prefs.kt`).
  Its top bar stays in place and starts with a view menu
  (Home, Emulation, Recomps, Android), followed by the Favorites and collection pills of that view. Home, where
  Sunset starts, shows the games played last, favorites and the newest games in rows, with cards for
  RetroAchievements, milestones, play time and a game to try (`ui/HomeView.kt`, `data/Home.kt`). Android shows the same
  grid and app menu as the Apps page (`AppsGrid` in `ui/AppsScreen.kt`).
  Recomps shows Peanuts Native's and Banana Native's games and Recompa's ports (section 3), one app at a time, picked
  from the same kind of menu (titled "Recomps"), with the same carousel and sorting.
  There are no platform pills, because the console menu already lists every console.
- **Covers** come from SteamGridDB once you enter an API key in `Settings > Artwork`. Sunset searches by title, saves
  the image on the device (`data/ArtworkRepository.kt`) and keeps it in memory (`ui/CoverImage.kt`), so covers work
  offline. Without a cover, a tile shows the system name and the title as text.

---

## 5. Choosing the emulator

The emulator isn't stored with the game. It's decided each time you press A (`GameLauncher.launch`):

```mermaid
flowchart TD
    A["You press A"] --> B{"ROM?"}
    B -->|"no: app or shortcut"| APP["Open the app"]
    B -->|yes| C{"1. Chosen<br/>for this game?"}
    C -->|yes| USE["Use that emulator"]
    C -->|no| D{"2. Chosen<br/>for this system?"}
    D -->|yes| USE
    D -->|no| E{"3. One from the<br/>list installed?"}
    E -->|yes| FIRST["Use the first<br/>installed one"]
    E -->|no| ERR["Message:<br/>No emulator installed"]
    USE --> BUILD["Build the launch request<br/>EmulatorLauncher.kt"]
    FIRST --> BUILD
    BUILD --> OPEN["Android opens the<br/>emulator with the game"]
```

1. **Chosen for this game:** edit the game, then **Emulator**. It's only used while it's installed and suits the game's
   system.
2. **Chosen for this system:** `Settings > Emulators`, then the system.
3. **The system's preference list** (`emulators` in `assets/systems/platforms.json`): the first one that's installed
   wins. For PlayStation: DuckStation, then RetroArch (64-bit), then RetroArch.

Some emulators only start some of their system's files (`Emulator.accepts`). On Windows, Winlator takes the
`.desktop` shortcuts and GameNative the `.steam` files, so each step above only counts emulators that can start the
game's file: a `.steam` game goes to GameNative even when Winlator is chosen for Windows.

More details:


- **Installed emulators** are found by asking Android's package manager for each emulator's package name, when Sunset
  starts and every time you come back to it. RetroArch only counts for systems that have a RetroArch core listed.
- **Settings only lets you choose installed emulators.** If you uninstall a chosen one later, launching shows an
  error until you pick another.
- **How each emulator is started** (which app screen to open and how the game file is handed over) is defined in
  `assets/systems/emulators.json`, following ES-DE's commands. Most emulators get a `content://` link to the file: through the
  ROM folder's permission (`{safuri}`), or from Sunset's own file provider (`{provider}`, for Eden and Panda3DS).
  Android lets the emulator read that one file; links that travel in extras are added to the intent's clip data so
  the permission covers them too. A game whose ROM folder has no permission can't be started in those emulators, and
  Sunset says to add the folder again.

### Changing the emulators and systems yourself

The emulators and systems are data files in the app (`assets/systems/emulators.json` and `platforms.json`), read
when Sunset starts by `data/Definitions.kt`. Files with the same names in `/storage/emulated/0/Sunset/` change them,
so a launch can be fixed without a new build:

- An entry is matched by its `id`. One Sunset knows changes only the fields it gives, and each replaces that field
  whole: a `launch` the whole launch, a list (`emulators`, `extensions`) the whole list. One with a new `id` is
  added (a new emulator, or a new system with its folders).
- Keys are checked: a misspelled one (`"actvity"`) makes the entry wrong. A wrong new entry is left out; a built-in
  entry your changes made wrong stays as built in. A system that lists an emulator nobody defines keeps the others.
  `Settings > Emulator and system files` shows which files are used and every problem.
- The files are read again when you come back to Sunset after they changed (their modification time), and the
  library is scanned again, so new folder names or extensions count at once.
- Peanuts Native and Recompa aren't in the files: their games are found by their own code (section 3).

An emulator entry has `id`, `name`, `package`, `activity` (empty: Sunset only opens the emulator), `launch`
(`action`, `categories`, `data`, `extras`, `boolExtras`, `intExtras`, `arrayExtras`, filled in with the templates
`{path}`, `{safuri}`, `{provider}`...), and optionally `launchesFor`, `accepts`, `oldActivities` and `needsCore`. A
system has `id`, `name`, `folders`, `extensions`, `emulators` (in preference order) and optionally `retroArchCore`,
`screenScraperId`, `recomp` and `folderGames`. The built-in files show every field in use.

### What happens when you press A

```mermaid
sequenceDiagram
    actor You
    participant Games as Games view
    participant Launcher as GameLauncher
    participant Android
    participant Emu as Emulator
    You->>Games: Press A
    Note over Games: Launch animation, 0.3 s
    Games->>Launcher: launch(game)
    Note over Launcher: Pick the emulator
    Launcher->>Android: Start the emulator with the game file
    Android->>Emu: Open
    Note over Launcher: Save "last played" for sorting
    Emu-->>You: The game runs
```

If the emulator can't be started, Sunset shows a message, the launch animation fades out after about 2.5 seconds, and
the details go to `Settings > About > Copy debug info`.

---

## 6. Limits

- **A misnamed folder hides its games.** Because the folder decides the console, a folder called `playstation1` (not
  in the list) is skipped instead of being guessed.
- **A moved game is only found when the match is certain** (section 2). Renaming a game's file, moving it to another
  system's folder, or moving two files with the same name at once makes them new games, and the old entries lose
  their edits, favorites, covers and collections. Files aren't compared by content, which would mean reading every
  game.
- **Discs of one game in different formats** (`Disc 1.cue` and `Disc 2.chd`) are still listed apart, since only
  files with the same extension are taken for one game.
- **Articles only move when they end the title.** `Legend of Zelda, The - Ocarina of Time` stays as it is.
- **The launches follow ES-DE's tested commands, but Sunset itself has only tried a few on a device** (see
  [codebase-analysis.md](codebase-analysis.md), section 5.3).

---

## Where the code lives

| Step | File |
|---|---|
| Systems, folder names, extensions, preference lists | `assets/systems/platforms.json`, `data/Platforms.kt` |
| Emulators and how each is started | `assets/systems/emulators.json`, `data/Emulators.kt` |
| Reading those files and the player's changes | `data/Definitions.kt` |
| Scanning folders, multi-disc games and cleaning titles | `data/RomScanner.kt` |
| Arcade games' full names | `data/ArcadeNames.kt`, `assets/arcade-names.tsv`, `tools/make-arcade-names.js` |
| ES-DE's game lists and media | `data/EsDe.kt` |
| Finding Peanuts Native's games | `data/PeanutsNative.kt` |
| Finding Recompa's ports among the installed apps | `data/Recompa.kt`, `data/AppSync.kt` |
| Comparing scans with the database, moved games | `data/LibraryRepository.kt` (`plan`) |
| Scans and artwork lookups in the background | `work/LibraryWork.kt` |
| The games table | `data/Game.kt`, `data/GameDao.kt` |
| Filtering, pills and sorting | `ui/GamesScreen.kt` |
| Tiles | `ui/TilesView.kt` |
| Groups (one console at a time, console and view menus) | `ui/GroupsScreen.kt` |
| Covers | `data/ArtworkRepository.kt`, `ui/CoverImage.kt` |
| Choosing the emulator | `data/GameLauncher.kt` (`launch`), `data/Emulators.kt` (`forGame`, `resolve`) |
| Building the launch request | `data/EmulatorLauncher.kt` |

Kotlin paths are under `app/src/main/kotlin/io/github/davidleonel/sunset/`, `assets/` under `app/src/main/`.
