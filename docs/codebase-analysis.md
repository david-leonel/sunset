# Sunset 0.1.0: how it works, known problems, and plan

This describes the code as it is in version 0.1.0. Nothing has been tested on a device yet. Emulator launch details
were compared against ES-DE's official Android configuration (`es_systems.xml` and `es_find_rules.xml` on the ES-DE
GitLab master branch).

---

## 1. Summary

- Sunset is a native Android **home-screen launcher for handhelds**. It scans ROM folders, shows games in a carousel
  or a Switch-style tile row, and starts them in external emulators. It also manages Android apps, pinned shortcuts,
  artwork from SteamGridDB, animated backgrounds, and backup and restore.
- Stack: **Kotlin + Jetpack Compose + Material 3 + Room**. About 290 KB of Kotlin in 42 files; roughly two thirds of
  it is UI.
- **The language and UI toolkit are the right choice** for an Android launcher (section 6). The emulator launches now
  follow ES-DE's tested commands (5.3) and are data files a player can correct (4.5.1); the state is split into one
  view model per screen over a shared `AppGraph` (4.1). What is still weak: no automated tests, the
  UI re-filtering the whole library on every change, and launches nobody has tried on the Odin yet (5.2).

---

## 2. Tech stack

| Area | What Sunset uses | Version |
|---|---|---|
| Language | Kotlin (JVM target 17), built-in Kotlin support of AGP 9 | 2.5.0 |
| Build | Gradle, Android Gradle Plugin, KSP | Gradle 9.9.4, AGP 9.5.3, KSP 2.3.16 |
| UI | Jetpack Compose, Material 3, Material Icons core | Compose BOM 2026.12.00 |
| State | One `AndroidViewModel` per screen over a shared `AppGraph`, Kotlin `StateFlow` | lifecycle 2.11.1 |
| Background work | WorkManager (`CoroutineWorker`): ROM scans, artwork lookups | 2.12.0 |
| Database | Room (SQLite): games, collections, collection entries, game details, RetroAchievements matches; schemas exported to `app/schemas` | 2.8.5, schema version 7 |
| Settings | `SharedPreferences` (lists stored as JSON strings) behind `SettingsStore`, one `StateFlow<Settings>` | - |
| Emulator and system data | JSON in `assets/systems`, read with kotlinx.serialization, changeable by the player's files | 1.13.0 |
| Networking | `HttpURLConnection` + `org.json` (hand-written client) | - |
| Images | Hand-written `LruCache` caches + `BitmapFactory`; Coil only in the artwork picker | Coil 3.7.0 |
| Android SDK | minSdk 26 (Android 8), targetSdk 37, compileSdk 37.2 | - |
| CI | GitHub Actions (`.github/workflows/build.yml`) builds the debug APK; there are no automated tests | |

All versions are in `gradle/libs.versions.toml`.

---

## 3. File map

```
app/src/main/kotlin/io/github/davidleonel/sunset/
  SunsetApplication.kt     App object: lazy Room database + Prefs, the AppGraph; reads the emulator and system files, sounds
  AppGraph.kt              What the screens and workers share, made once per process: stores, repositories, app-wide flows
  MainActivity.kt          The only real Activity (LAUNCHER + HOME). Maps gamepad A/B to confirm/back
  PinShortcutActivity.kt   Accepts "pin shortcut" requests from other apps while Sunset is the home app

  viewmodel/
    RootViewModel.kt       The window: settings, library, messages, Home presses, launches
    GamesViewModel.kt      The games view (every menu style): library, details, pictures, achievements, edits
    AppsViewModel.kt       The Apps page
    SetupViewModel.kt      The first-run setup
    SettingsViewModel.kt   Settings

  work/
    LibraryWork.kt         WorkManager jobs: ScanWorker (ROM scan) and ArtworkWorker (SteamGridDB), their progress and messages

  data/
    Game.kt, GameDao.kt, AppDatabase.kt   Room entity, queries, database (with its migrations)
    GameCollection.kt, CollectionDao.kt   User collections: tables and queries
    Prefs.kt               Every setting (SharedPreferences), backup export/import of settings
    Settings.kt            Settings (every setting as one value) and SettingsStore (its StateFlow, kept in step with Prefs)
    SettingsActions.kt     What Settings and the setup change: folders, accounts, ES-DE folder, backup, debug info
    LibraryActions.kt      Edits from the games view and the Apps page: titles, favorites, dock, collections, covers
    GameLauncher.kt        Starts a game or app (picks the emulator) and ends its play session
    GameInfoSource.kt      Details, videos, pictures and manuals: ES-DE's first, then ScreenScraper's
    DeviceState.kt         All files access, default home app, installed emulators, as one StateFlow
    Messages.kt            The snackbar messages, from anywhere (workers included)
    Home.kt                The Home view's lists, play stats, "Pick for you" and Sunset's milestones, worked out from the library
    Definitions.kt         Reads assets/systems/*.json and the player's files in /storage/emulated/0/Sunset, merges them
    Platforms.kt           The systems (30 from platforms.json, plus Peanuts Native and Recompa built in): lookups
    Emulators.kt           The emulators (51 from emulators.json), after ES-DE's: package, activity, a Launch (action,
                           categories, data and typed extras) and per-file launches, the files each accepts; forGame, resolve
    EmulatorLauncher.kt    Fills the templates ({safuri}, {provider}, {content}...), shares content:// URIs, builds the Intent
    RomScanner.kt          Walks platform folders; playlists, cue sheets and first discs; cleans file names into titles
    ArcadeNames.kt         Full names of arcade games by MAME short name, read from assets/arcade-names.tsv
    EsDe.kt                ES-DE's game lists and downloaded media, read in place: details, pictures, videos, manuals
    PeanutsNative.kt       Finds Peanuts Native's .nutshell entries (its games, shown under Recomps)
    Recompa.kt             Tells which installed apps are Recompa's ports (installer + its catalog, cached daily)
    LibraryRepository.kt   Diffs scan results against the database (plan), keeping games whose file moved
    AppSync.kt             Keeps installed apps / shortcuts in step with the database; Recompa's ports go to the games view
    SteamGridDb.kt         Minimal SteamGridDB API v2 client
    ArtworkRepository.kt   Automatic and manual cover / hero image download and storage
    Backup.kt              ZIP backup (backup.json + artwork files) and restore
    StorageAccess.kt       "All files access" check, folder-picker URI to real path
    HomeApp.kt             "Is Sunset the default home app?" (the HOME role), and the RoleManager dialog to become it
    SystemStatus.kt        Battery, Wi-Fi, mobile, Bluetooth, airplane, Do not disturb and VPN, read without permission prompts
    SystemControls.kt      What the status panel changes (volume, brightness, Do not disturb) and Android's pages for the rest
    SunsetNotifications.kt Notification listener for the status panel (once the user allows notification access)
    PlayTracker.kt         Play time: times a launch until Sunset is back, in uptime; formatPlayTime
    RaHash.kt              RetroAchievements' file hashes (rcheevos rules) for cartridge systems, DS and arcade; console ids
    RetroAchievements.kt   ra_games table, RetroAchievements web API client, achievements and progress models
    RetroAchievementsRepository.kt  Matching (hash, then name) with weekly console lists, progress with a 30-minute cache
    DebugLog.kt            In-memory log (120 lines) for "Copy debug info"
    MenuStyle.kt, AppTheme.kt, SortOrder.kt, BackgroundOptions.kt, ShortcutIcons.kt, AppInfo.kt   Small enums / helpers
ScreenScraper.kt       ScreenScraper API v2 client: lookup by checksums or name, parsing, error messages
GameDetails.kt         game_details table (description, facts, video URL) and its DAO
GameDetailsRepository.kt  On-demand lookups and video downloads, one request at a time, 1 GB video cache

  ui/
    SunsetRoot.kt          The window: screen switcher, background, launch animation, cold-start curtain, messages
    Routes.kt              GamesRoute, AppsRoute, SetupRoute, SettingsRoute: each reads its view model, feeds its screen
    GamesScreen.kt         Main view: platform pills, carousel, gamepad handling, hint bar, edit dialog wiring
    TilesView.kt           Tile-row layout
    GroupsScreen.kt        Groups menu style: sticky top bar with the view menu, one console at a time with its console menu
    Motion.kt              The motion every page shares: rising in (riseIn, riseInPlace, rising), focusPop, ThemedTitle, revealIn, floatDown, shine
    HomeView.kt            Groups: the Home view (hero, rows, cards, milestone banner, drifting picture) and HomeState
    Dock.kt                Bottom dock (up to 8 apps + Apps + Settings), its dialogs
    AppsScreen.kt          Apps page; its grid and app menu (AppsGrid) are also the Groups style's Android view
    EditGameDialog.kt      Rename, favorite, collections, per-game emulator, artwork, move/uninstall
    CollectionDialogs.kt   Pick a game's collections, name a collection, manage collections (Settings)
    ArtworkPickerDialog.kt Browse SteamGridDB covers
    SettingsScreen.kt      All settings (one long list + dialogs)
    SetupScreen.kt         First-run wizard with live previews
    Background.kt          Drawn backgrounds (gradient, floating shapes, waves) and palettes
    ArtBackdrop.kt         Blurred game-artwork background (CPU blur, cached)
    CoverImage.kt          Cover cache (48 MB) and cover composable
    EntryIcon.kt           App / shortcut icon cache
    LaunchOverlay.kt       "Launching Game..." animation and the cold-start black curtain
    Theme.kt               SunsetTheme: Modern (Material You dynamic colors) or Retro (fixed palette, pixel fonts)
Retro.kt               Pixel-art building blocks: stepped corners, framed panels, pixel icons, buttons
GameBox.kt             Retro 3D game case (front, spine, edge) for the Carousel and Groups styles
RetroTv.kt             Pixel-art TV that plays a game's video (MediaPlayer on a TextureView, muted, looping)
GameInfoOverlay.kt     Groups: everything about one game (case or video, details, library facts), opened by holding it
LaunchAnimation.kt     Retro launch: the case lifts off, a pixel dissolve covers the screen, title and loading bar
SearchOverlay.kt       Groups: the search that drops down from the top bar, and the matching (searchForm, searchGames)
StatusPanel.kt         Groups: HideStatusBar; the status button and the panel that replaces it (StatusPanelState: its D-pad)
Feedback.kt            Menu sounds (made in code: pulse waves for Retro, sine ticks for Modern) and vibration, hooked to every key
Achievements.kt        RetroAchievements in the UI: AchievementsActions, the game info's tab, the bottom info bar's count
CaseArt.kt             The disc / cartridge / card of each console (pixel-drawn or ScreenScraper's), the back of the box
ConsoleIcons.kt        Pixel icons of each console, for Retro's console headings and bottom info bar
ManualViewer.kt        A game's PDF manual over the screen (PdfRenderer), with ManualState for the D-pad
DetailsActions.kt      Hands the details, videos and pictures (ES-DE's, then ScreenScraper's) to the screens
RetroBackground.kt     Retro versions of the drawn backgrounds (dithered sky, pixel waves, pixel desktop)
    AppsIcon.kt, ArtworkActions.kt   Icon vector, action bundle for dialogs

app/src/main/assets/systems/
  emulators.json, platforms.json   The emulators and systems (4.5.1)
```

---

## 4. How it works

### 4.1 Startup and lifecycle

1. `SunsetApplication` reads the emulator and system files (`Definitions.load`, 4.5.1), creates the Room database
   (`sunset.db`), `Prefs` and the `AppGraph` lazily, and starts `Feedback`, which writes its sounds to
   `cacheDir/sfx` once. No launch sends a `file://` URI any more (4.5), so Android's StrictMode default stays in
   place.
2. `MainActivity` is `singleTask` and registered for both `LAUNCHER` and `HOME`, so it can be the device's home
   screen. It renders `SunsetTheme { SunsetRoot() }`.
3. The first time the screens show, `AppGraph.start` refreshes the device state (file permission, default-home
   status, which emulators are installed), reads ES-DE's folder, queues a ROM scan, syncs installed apps and queues
   the artwork lookup. Scans and lookups are WorkManager jobs (4.3.1).
4. Every time the launcher comes back to the foreground (`ON_RESUME`, `AppGraph.onResume`) it repeats those, but only
   rescans ROMs if the last scan is older than 30 seconds, or at once if the player's emulator and system files
   changed. It first ends the play session of the game it started, if any (4.5).
5. `MainActivity` is `singleTask`, so pressing Home while Sunset is the home app calls `onNewIntent` with
   `CATEGORY_HOME`. That increments `AppGraph.homePresses`; `SunsetRoot` goes back to the games view (its Home
   view in the Groups style) on it and
   the games screens close their overlays (menus, search, game info, manual, status panel, dialogs). A count
   rather than an event, so a press that arrives while the screens aren't collecting is still seen.

**Who holds what.** `AppGraph` (made by hand, one per process, owned by the Application) holds the stores
(`SettingsStore`, `DeviceState`, `Messages`), the repositories and the app-wide flows (the library, collections,
RetroAchievements matches, ES-DE's state, the definitions, Home presses). Work that has to finish when a screen goes
runs in its `scope`, which lives as long as the process. Each screen has a thin `AndroidViewModel` (`viewmodel/`)
that exposes the flows it needs and forwards its actions to the graph: `RootViewModel` for the window,
`GamesViewModel`, `AppsViewModel`, `SetupViewModel` and `SettingsViewModel`. The actions are grouped by subject
(`LibraryActions`, `SettingsActions`, `GameLauncher`, `GameInfoSource`), so two screens that do the same thing (the
games view's and the Apps page's app menu) call the same code. `ui/Routes.kt` has one route per screen: it collects
its view model's flows, sets up the Android result launchers (folder picker, backup files, the home role dialog) and
passes plain values to the screen composable, which knows nothing of view models.

**Settings.** `SettingsStore` reads every preference into one immutable `Settings` and exposes it as a
`StateFlow<Settings>`. Changes go through `settings.update { ... }` (the `Prefs` setters), and a
`SharedPreferences` change listener reads them again whatever wrote them, so a restored backup shows at once
without a reload. Adding a setting now takes a `Prefs` property, a `Settings` field and its line in `read()`, then
the screen that shows it. Jetpack DataStore was not used: the backup's export and import are built on
`SharedPreferences`, and the store gives the same single flow.

### 4.2 Data model

Everything shown in the launcher is one row in the Room table `games`:

| Field | Meaning |
|---|---|
| `kind` | `ROM`, `APP` or `SHORTCUT` |
| `title`, `platformId`, `path` | Display name; system id; absolute file path (unique) for ROMs |
| `packageName`, `shortcutId` | For apps and shortcuts |
| `artworkUri`, `heroUri` | `file://` paths to images in the app's private storage, or in ES-DE's media folder (4.6.1) |
| `inGames`, `hidden` | Shown in the games view (true) or on the Apps page; hidden from the Apps page |
| `favorite`, `emulatorId`, `lastPlayed`, `addedAt` | Favorites, per-game emulator, sorting data |
| `playTimeMs`, `playCount` | Play time and the number of timed sessions (4.5), for the game info and "Most played" |

Rows are changed with targeted queries (`setPlacement`, `addPlayTime`, `setTitle`, ...) rather than by writing a
whole `Game` back, because the copy a screen holds may be older than the row (a play session may have ended since).

Two tables hang off a game and go with it (foreign key, cascade): `game_details` (ScreenScraper, 4.6.1) and
`ra_games` (RetroAchievements, 4.6.2). Database versions are listed in `AppDatabase.kt`; version 7 is the current one.

Collections use two more tables: `collections` (id, unique name, created time) and `collection_entries` (collection id,
game id, added time). A game can be in any number of collections. Both foreign keys cascade, so deleting a collection
or a game (for example when its file disappears and the library is rescanned) removes its entries, never other games.
`AppGraph.collections` combines both tables into a list of `CollectionInfo` (name plus game ids).

Settings live in `SharedPreferences` through `Prefs`: ROM folders (JSON list of path + folder-picker URI), API key,
all toggles and enums, dock order (JSON list of ids), per-platform emulator choice (`emu_<platform>`), and the
"artwork already tried" sets.

### 4.3 ROM scanning

`LibraryRepository.syncRoms()` runs `RomScanner.scan()` on each ROM folder:

- It looks one level down for folders whose name matches a platform (`psx`, `ps1`, `gc`, `snes`, ... see
  `platforms.json`, 4.5.1). Unknown folders are ignored.
- Inside each, `gamesIn()` walks up to 3 levels deep and keeps files whose extension belongs to that platform, and
  folders that are one game (`Platform.folderGames`: PS3's `<game>.ps3`), which it doesn't enter.
- A game of several files is listed once: the files an `.m3u` lists are dropped, so are the tracks of a `.cue` or
  `.gdi` (read only in folders that hold other game files), and of `Game (Disc 1)`, `Game (Disc 2)`... with no
  playlist only the lowest disc stays, keeping its path. Paths are compared without case, as Android's storage does.
- `cleanTitle()` strips `(USA)`, `[!]` style tags, underscores and moves trailing articles
  (`"Legend of Zelda, The"` becomes `"The Legend of Zelda"`). Arcade and Neo Geo files get MAME's full name instead
  (`ArcadeNames`, which reads through the 2 MB `assets/arcade-names.tsv` once per scan for the names it needs,
  without keeping it): the part before " / ", without the version and region.
- The result is diffed against the database by path (`LibraryRepository.plan`, a pure function): new files are
  inserted, vanished files are deleted, and existing rows are left alone so edits survive. A row whose title is
  still `cleanTitle` of its old or new file name takes the scanner's title when that differs (how existing arcade
  rows got their names); an edited title stays. A folder that can't be read (SD card removed) returns `null`, and its
  games are kept instead of deleted.
- **Moved games.** Before that, a game gone from its path is matched with a new file of the same platform: first by
  its place inside the system folder (`RomScanner.placeOf`, the same one ES-DE's media use: `psx/RPG/Game.chd`, so
  an SD card under a new volume name matches), then by file name (a file moved into a subfolder). Each step only
  matches when exactly one game and one file share the key; ambiguous ones stay a removal plus an addition.
  `GameDao.setPath` moves the row, so its id, and with it the collections, details, RetroAchievements match, play
  time and covers, stay. No schema change was needed. File hashes were left out: reading every game on each scan
  would be too slow on a handheld. The result counts `moved` next to `added` and `removed`.
It uses `java.io.File` with "All files access" (`MANAGE_EXTERNAL_STORAGE`). This is fast and is what ES-DE and similar
frontends also rely on.

### 4.3.1 Background work

Scans and SteamGridDB lookups run as WorkManager jobs (`work/LibraryWork.kt`), so a scan or a long artwork run
finishes even when Android ends the launcher behind a heavy game; WorkManager starts the process again for it
if needed.

- Each is unique work: `"scan"` (`ScanWorker`) and `"artwork"` (`ArtworkWorker`, only with a network connection).
  An automatic request while one is queued or running is dropped (`KEEP`); one the player asked for, a change of ROM
  folders or of the definitions, a restored backup, a retry of every game or a cover shape change replaces it
  (`REPLACE`).
- The workers take what they need from `AppGraph` (reached through the Application), so they use the same
  repositories as the screens. `ScanWorker` runs `syncRoms`, then ES-DE's pictures, then queues the artwork lookup if
  games were added. `ArtworkWorker` reports its progress (`setProgress`), which `LibraryWork.artworkStatus` turns into
  "Fetching artwork 3/20".
- `LibraryWork.scanning` and `artworkStatus` come from `getWorkInfosForUniqueWorkFlow`. The results ("Library
  updated: 2 added, 1 moved", "Artwork found for 5 of 8 games", errors) are said only for requests made by this
  process (`watched`), so a job that finished while the process was gone doesn't speak up later.
- The 30-second limit between automatic scans is kept in `LibraryWork.lastScan`.

### 4.4 Apps and shortcuts

- `AppSync` lists every app with a launcher icon, inserts new ones as `APP` rows on the Apps page, and deletes rows for
  uninstalled apps and their shortcuts. User edits are never overwritten.
- Pinned shortcuts only reach the default home app. `PinShortcutActivity` accepts the request silently, saves the icon
  as a PNG, and inserts a `SHORTCUT` row. Shortcuts launch through `LauncherApps.startShortcut`.
- Apps and shortcuts can be moved into the games view, hidden, uninstalled (system intent), or put in the dock.

### 4.5 Launching a game

1. The user presses A (or taps the centered card). `SunsetRoot.launchWithAnimation` shows the black circle-reveal
   overlay, waits 300 ms, then calls `GameLauncher.launch` (through `RootViewModel`).
2. Apps and shortcuts are started directly. For ROMs `Emulators.forGame` chooses the emulator in this order, counting
   only emulators that accept the game's file (`Emulator.accepts`: Winlator `.desktop`, GameNative `.steam`...):
   1. the per-game emulator, if installed and valid for the platform,
   2. the user's per-platform choice,
   3. the first installed emulator in the platform's preference list (`emulators` in `platforms.json`).
3. The ROM folder that contains the game is found (longest matching prefix), to get its folder-picker (SAF tree) URI.
4. `EmulatorLauncher.buildIntent` takes the emulator's `Launch` for the file (`launchesFor` picks another one for a
   game folder or a kind of file: aPS3e has three) and fills its templates, working out only those it uses:

   | Placeholder | Value |
   |---|---|
   | `{path}` | `/storage/emulated/0/Roms/psp/Game.iso` |
   | `{safuri}` | `content://` document URI built from the picked folder's tree URI (ES-DE's `%ROMSAF%`) |
   | `{provider}` | `content://io.github.davidleonel.sunset.games/storage/...` from Sunset's `FileProvider` (ES-DE's `%ROMPROVIDER%`; Eden, Panda3DS) |
   | `{name}` | File name without extension |
   | `{content}` | First line of the file: a `.psvita` title id, a `.steam` app id, a PS3 game id |
   | `{store}` | `STEAM`, `EPIC`, `GOG`, `AMAZON` or `CUSTOM_GAME` by extension (GameNative) |
   | `{package}` | The emulator's package |
   | `{core}`, `{config}` | RetroArch core path and config path |

   It sets component (or an older activity name from `oldActivities` when the installed version has that), action
   (or none), categories, data and string, boolean, integer and array extras, and adds `NEW_TASK | CLEAR_TASK`.
   Every `content://` URI in the data or the string extras also goes in the intent's `ClipData`, with
   `FLAG_GRANT_READ_URI_PERMISSION`: the flag only covers data and clip data, and emulators like DuckStation take the
   URI in an extra. Sunset can pass on the tree URI's persistable read grant for documents under it, and grants its own
   provider's URIs. Something missing (no folder permission for a `{safuri}`, an empty id file, a non-number for an
   integer extra) throws `LaunchProblem`, shown as is. Emulators with no known launch method (`opensOnly`) are simply
   opened.
5. On success `lastPlayed` is updated and a play session starts. Failures show a snackbar and go to the debug log.
   The overlay clears when the launcher stops (the game took over) or after 2.5 seconds.
6. **Play time** (`PlayTracker`): the session (game id, `SystemClock.uptimeMillis()`, Android's boot count) is saved
   in its own preferences file, so it survives Android ending the launcher during the game. The next `onResume`
   ends it: the uptime difference is the length, which leaves out deep sleep (a paused game with the screen off).
   A different boot count drops the session, and so does anything under 30 seconds. `GameDao.addPlayTime` adds it
   to the game's row. Apps and shortcuts started from Sunset are timed the same way.

### 4.5.1 Emulator and system definitions

- The 51 emulators and 30 systems are JSON in `assets/systems/emulators.json` and `platforms.json`. `Definitions`
  reads them at start-up (`SunsetApplication.onCreate`, before any lookup, also when WorkManager starts the process
  for a job) and installs them in `Emulators` and `Platforms`, which keep their lookups (`byId`, `byFolder`,
  `forGame`, `resolve`). Peanuts Native and Recompa stay built into `Platforms.BUILT_IN`: their games are found by
  their own code, not by a folder. ScreenScraper's system ids moved into the file (`screenScraperId`).
- The player's `emulators.json` and `platforms.json` in `/storage/emulated/0/Sunset` are merged by `id`, field by
  field (`JsonObject(builtIn + change)`, so a given field replaces that field whole, `launch` included); a new id
  adds an entry. `ignoreUnknownKeys` is off, so a misspelled key makes an entry wrong instead of being ignored. A
  file that isn't valid JSON is left out; a wrong new entry is left out; a built-in entry that a change made wrong
  stays as built in. A system's emulators that nobody defines are dropped from its list. Each problem goes to
  `DefinitionsState.problems`, which `Settings > Emulator and system files` lists (with the files in use) and the
  debug log records.
- `AppGraph.onResume` calls `Definitions.reloadIfChanged`, which compares the files' modification times with the
  last read; if they changed it reads everything again, refreshes the installed emulators and restarts the scan,
  so a new folder name or extension counts at once.
- The JSON shapes are `EmulatorJson` (its package under the key `"package"`), `LaunchJson`, `FileLaunchJson` and
  `PlatformJson`, with the template placeholders of 4.5.

### 4.6 Artwork

- Needs the user's free SteamGridDB API key. The key is checked with a test search before it is saved.
- **Automatic:** for each game in the games view without a cover (and not tried before): search by title, take the
  first result, fetch portrait (600x900 etc.) or square (512/1024) grids, pick the one closest to the wanted aspect
  ratio, download it to `filesDir/artwork/auto_<id>_<timestamp>.<ext>`. 150 ms pause between games; stops at the first
  network or key error.
- **Manual:** the artwork picker (search, choose game, tap a cover) or an image from the device. These are saved with a
  `custom_` prefix and are never replaced automatically.
- Renaming a game clears its automatic cover and hero image so they are looked up again.
- **Hero images** (wide banners) are fetched only while the "Game artwork" background is selected.
- **ES-DE first:** after each scan, and before each SteamGridDB run, `EsDe.fillArtwork` gives games without a cover
  ES-DE's `covers` picture and games without a hero its `fanart` (else `screenshots`), as `file://` URIs into ES-DE's
  folder, nothing copied. Those aren't `auto_` covers, so renames and shape changes keep them, and backups skip them
  (they come back on the next scan). Removing a game's cover adds it to `esde_cover_skip`, so ES-DE's isn't put back.

### 4.6.1 Descriptions and videos (ES-DE, ScreenScraper)

- Shown in the Retro theme's Groups style (and in both themes' game info) when ES-DE's folder has data, or when the
  build has Sunset's developer credentials (`BuildConfig.SS_DEV_ID`, from `local.properties`) and the user entered
  their ScreenScraper account. `GamesRoute` then hands `DetailsActions` to the screens.
- **ES-DE** (`EsDe`, read in place): the folder is `Prefs.esDeFolder` (null: `/storage/emulated/0/ES-DE`; `off`), in
  use when it has `gamelists` or `downloaded_media`. A game's place is its system folder's name and its path inside it
  (the nearest parent whose name is one of the platform's folders). `details` reads
  `gamelists/<system>/gamelist.xml` loosely with regexes (ES-DE's files have two top-level elements, which strict XML
  parsers refuse), keeps the last 4 lists and reads one again when its file changes; entries with nothing to show are
  dropped. Media are found through an index per system and type (`covers`, `backcovers`, `physicalmedia`, `fanart`,
  `screenshots`, `videos`, `manuals`), keyed by the path without extension, listed again when the folder changes or
  after 5 minutes. `GameInfoSource.details` asks ES-DE first (`DetailsResult.source` = `ESDE`, so the notes name
  it), then ScreenScraper; video, back cover, disc and manual likewise, so ES-DE's media work for games ScreenScraper
  found too. `EsDe.media` remembers what it found for `cachedMedia`. Changing the folder drops the pictures taken
  from the old one.
- **On demand:** 700 ms after a game gets the focus, `GameDetailsRepository.details` returns the saved row from
  `game_details`, or looks the game up. The year, genre and players show after the title in the bottom info bar.
  Moving on drops them at once; a running lookup finishes in `AppGraph.scope` and is saved. The description and
  the video are only in the game info: when it opens, `video` returns ES-DE's file, the cached one
  (`cacheDir/videos/<id>.mp4`) or downloads it, and `RetroTv` (Modern: `GameVideo`) plays it in the case's place
  once the player asks for it (R1). Nothing plays in the carousel.
- **Finding the game:** files up to 256 MB are identified by CRC32, MD5, SHA-1 and size (`jeuInfos.php`, which
  ScreenScraper requires for file lookups); otherwise, and when that finds nothing, by name (`jeuRecherche.php` with
  the platform's system id; the best match is then fetched by id). Android apps without a platform are skipped.
- **Stored:** description, first release year, developer, publisher, main genre (English), players, and the URL of
  the normalized video with the credentials removed (they are added again when it is downloaded). Misses are kept
  too and retried after 14 days; a rename deletes the row, so the new name is looked up.
- **Limits:** one request at a time (a free account has one thread). Problems every request would hit (credentials
  rejected, daily quota, API closed) stop lookups until the account changes; passing ones (no network, busy) make
  that game wait a minute. Errors show in the game info. Videos are capped at 1 GB, least recently played first out.
- A game without artwork also gets ScreenScraper's `box-2D` cover (as an automatic `auto_` cover).
- **Box, disc and manual:** the lookup also stores the URLs of `box-2D-back`, `support-2D` and `manuel`.
  `GameDetailsRepository.media` downloads the back cover when the game info opens and the disc when a game has been
  in focus (so the launch animation, which can't wait, finds it with `cachedMedia`), to `cacheDir/media`.
  `manual` returns a PDF the user has first (beside the ROM, or in a `manuals` folder beside it), then ES-DE's,
  else downloads ScreenScraper's to `cacheDir/manuals` (kept only if it
  starts with `%PDF`; 300 MB at most, least recently opened first out). All downloads share one `fetch` that
  checks the content type and size, under the same one-request-at-a-time lock. `CaseActions` hands manuals and
  cached pictures to the screens; manuals the user has work without ScreenScraper.
- The manual viewer renders one page at a time with `PdfRenderer` at the size it is shown (fit the page, or the
  screen's width when zoomed, up to three screens tall), behind a lock since `PdfRenderer` allows one open page.

### 4.6.2 RetroAchievements

- The user's name and web API key (`ra_user`, `ra_key`; kept on restore and left out of backups like the other
  secrets) are checked with `API_GetUserProfile` before they are saved. `RetroAchievementsClient` only reads.
- **Matching** (`RetroAchievementsRepository.match`, once per game): `API_GetGameList` with hashes for the game's
  console, saved to `filesDir/retroachievements/games_<console>.json` and used for a week (the API docs ask for
  aggressive caching). `RaHash` hashes the file as rcheevos does: whole-file MD5 for most cartridge systems, less
  the iNES header (NES), less a 512-byte copier header when the size says there is one (SNES, PC Engine), in
  big-endian byte order (N64), header + ARM9 + ARM7 + icon (DS), the file name without extension (arcade), and the
  entry inside a ZIP. Disc systems, 7-Zip and unlisted hashes fall back to the name: both titles are reduced by
  `normalizeTitle` (no accents, tags, articles or punctuation), hacks (`~Hack~`) lose to the real game and subsets
  never match. The result goes to `ra_games` with `matchedBy` ("hash" / "title"); misses are retried after a week.
  A rename deletes the row unless it was matched by hash.
- **Progress:** `API_GetGameInfoAndUserProgress`, kept in memory for 30 minutes and dropped for a game when its
  play session ends. The counts are also saved in `ra_games`, which `AppGraph.raGames` observes for the
  bottom info bar. Lookups are shared per game and run one at a time in `AppGraph.scope`; a refused key
  blocks them until the account changes, anything else makes that game wait a minute.
- Groups reads a game's progress 1.2 s after it gets the focus; the game info reads it when it opens.
- **Home view:** `summary()` reads the user's points (`API_GetUserProfile`) and the achievements they earned in the
  last 30 days (`API_GetUserRecentAchievements`, newest first, 12 kept) under the same lock, kept for 10 minutes
  and dropped when a play session ends; the last one read stands in when the site can't be reached. The unlocked
  and mastered counts come from `ra_games`.
  `AchievementsActions` is null until the user signs in, which hides the tab and the count.
- Badges and icons come from `media.retroachievements.org` (`BuildConfig.RA_MEDIA_BASE`) through Coil, unfiltered in
  Retro. Debug builds can point `retroachievements.apibase` and `retroachievements.mediabase` at a stand-in server.
- **Game info** (`GameInfoOverlay`, both themes): opened in Groups by a long press or by holding the confirm button.
  The confirm button therefore launches on key up: key down starts a 450 ms timer (`HeldButton`), which opens the
  info if it runs out; key up before that launches. Repeats are ignored, and any other button cancels the hold. The
  overlay's keys (A play, X edit, Y favorite, up / down scroll, left / right turn the case, R1 video, L1 tabs,
  Select manual, B close) are handled in `GroupsScreen`'s key handler. The case shows first; the video (fetched when
  the info opens) only replaces it on request: R1, the "R1 Video" button under the case, or a horizontal swipe over it
  (`detectHorizontalDragGestures`, 48 dp: right shows, left hides). The overlay reports whether there is a video
  (`onHasVideo`), so R1 without one plays the error sound; turning the case hides the video. The case turns with `GameBox3D`'s `back`: seen from
  behind, a case is the same box turned 180 degrees less, so past 90 degrees it draws the back where the front was
  and swaps the spine and the open edge (Modern flips a flat card). The back is ScreenScraper's scan, or
  `BackCover` prints one.
  It asks `DetailsActions` for the details and video itself, so it works in the Modern theme too, where nothing
  is fetched while browsing.
- Testing: debug builds can point `screenscraper.apibase` at a stand-in server reached with `adb reverse`; a debug-only
  network security config allows plain HTTP to localhost.

### 4.7 Screens and navigation

- One Activity. `SunsetRoot` holds a `Screen` enum (`Games`, `Apps`, `Settings`, `Setup`) and cross-fades between
  them, each through its route (4.1), which collects its own view model's flows and passes them to the screen as
  parameters (`SettingsScreen` still takes about 50). Navigation Compose wasn't added: four screens in a `when`
  need no back stack.
- Back never closes the app (it is a home screen); it returns to the games view, and in the Groups style on to its
  Home view.
- **Games view:** platform pills (All, Favorites, each collection with games in the view, each detected system, Apps),
  sort order (recent, A-Z, added), and one of three layouts:
  - *Carousel:* `HorizontalPager`; cards scale and dim with distance from the center.
  - *Tiles:* `LazyRow` of equal tiles with an outline on the selection, plus the dock.
  - *Groups:* its own screen (`GroupsScreen`). One console at a time (`GroupList` with a single `GroupRow`, inside
    `key(view, group.id)` so a new console rises in): a carousel-style `HorizontalPager` (the selected game in the
    middle; with 2+ games it loops over a million virtual pages, starting in the middle, `LOOP_MIN_GAMES` /
    `LOOP_PAGES`), between a top bar and a bottom bar that don't scroll (the bottom info bar, `BottomInfoBar`: the
    console and the selected game's title, or "Android" and the focused app, plus the status button at the right).
    The console showing is picked per view and pill (`pickedGroups`, keyed `"view|pill"`, held by the screen); the
    first one otherwise. Its header (`GroupHeader`) is the console's name as a button, which drops down the console
    menu (titled "Consoles", or "Recomps" in that view), and its sort button; the D-pad reaches them up from the
    games (`headerFocus`, `headerItem`), and down from the top bar lands there too. The carousels' states are held by
    the screen (`pagerFor`), so every console keeps its place while another shows. Each console's sort order is
    saved in `Prefs` (`groupSorts`). Menus (views, consoles, sort order) are drawn inside the screen by one
    `PopupMenu`, which floats down from its button and scrolls to the highlighted entry when it is taller than the
    room below the button. The bar has a view menu (Emulation, Recomps, Android; the view is kept in `SunsetRoot`, not saved)
    and only the Favorites and collection pills. The Android view is the Apps page's `AppsGrid`: its tiles take the
    focus themselves, and `GroupsScreen` only moves it between the grid's top row and the view menu button.
  - *Home (Groups):* the first view of the menu, where Sunset starts (`SunsetRoot.libraryView`), and where the
    Home button and B with nothing open lead (a `BackHandler` declared before the others, so everything else B does
    comes first). `HomeView` draws it; `GroupsScreen` keeps its top bar, search, game info, edit dialog, bottom info
    bar (the greeting, day and time, from `rememberMinuteClock`) and status panel, and hands it the keys:
    `HomeState` holds the section in focus (`HomeSection`: the recent row, the cards, favorites, the newest games;
    empty ones are left out), the place in each, the hero (the last game that had the focus, so the top stays put
    on the cards) and the pick. `current` is the hero, so the details lookup (ES-DE's, ScreenScraper's; in both
    themes here), the RetroAchievements read and the "Game artwork" background follow it. What it shows comes from
    `data/Home.kt` (`homeLists`, pure functions): played entries newest first (apps from the Apps page too, so
    `play` starts those without the launch animation), favorites, the newest ROMs, `playStats`, `pickPool` (never
    started, else not for 30 days) and `milestones`, ten of Sunset's own, computed from the library every time so
    they can't be lost. Those reached since the banner last showed (`Prefs.milestonesSeen`) drop in one after
    the other, once the start-up curtain is gone (`LocalCurtainUp`, provided by `SunsetRoot`). The hero's picture
    (`HomeBackdrop`) is `BackdropCache.pixels` (240 pixels across, unblurred) in Retro, drawn without filtering and
    faded by a Bayer-dithered mask built once per size, or `BackdropCache.render` in Modern with gradient fades;
    it drifts and zooms with the theme's clock (Retro: a step every 500 ms, so the full-screen layer redraws twice
    a second) and changes in an 8-step dither dissolve (Retro) or a cross-fade. Its layer is offscreen only while
    there is a picture. The covers rise in one after the other and pop on focus (springs, read in layers), cards
    count up and fill their bars when they first scroll into view, and trophies and badges glint every few
    seconds (`shine`: one 650 ms sweep, `SrcAtop` on an offscreen layer, nothing in between). The Home view's
    callbacks are remembered once in `GroupsScreen`, so a move recomposes only the two covers whose focus
    changed. The hero's cover (`HeroArt`; an app's icon on a panel) turns in from edge-on for each new hero, in
    15° steps in Retro.
  - *Motion (every page, `Motion.kt`):* `rememberEntrance(key)` notes when a group of items showed (once the start-up
    curtain is gone). `riseIn(entrance, order)` is for covers: Home, Groups and the Carousel style, the middle one
    first (its distance from the middle, read once without observing the pager). `riseInPlace` is for rows and
    tiles: its delay comes from where the item is first placed on screen, so they come in as a wave from the top
    left; the Apps grid (and the Android view), the Tiles row, the dock and the setup cards use it, and Settings,
    Search and the status panel through `rising(entrance) { ... }`, a `LazyListScope` that wraps every item. Items
    composed more than 900 ms after the entrance simply appear, so scrolling never animates. Also `focusPop`, the
    bounce on the item in focus (app icons, dock, setup cards, Home covers), `ThemedTitle` (typed out in Retro: page
    titles, console names, the Carousel's and Tiles' game title), `floatDown` (menus), `revealIn` and `shine`.
    Everything answers a key press or a page opening; only `shine` repeats, and the Animations setting stops it.
  - *Search (Groups):* a button left of Settings opens `SearchOverlay`, which drops down over the current view. It
    looks through every game in the games view plus every app (`SearchEntry` per game, rebuilt when either list
    changes). Titles and console names are folded with `searchForm` (NFD, marks removed, lower case, punctuation to
    spaces); every query word must appear, titles starting with the query rank first, then titles with a word starting
    with the first query word, then A-Z, capped at 60. An empty query lists the last 8 played. The text field has the
    keyboard focus while the D-pad is in it; moving down hands the focus back to the screen's `Box`, and the highlighted
    row (`searchSelected`, -1 for the field) is driven by `GroupsScreen`'s key handler. "Go to" switches the view
    (Recomps for recomps, Android for apps), then `goToGameId` waits for that view's consoles, picks the game's
    console and scrolls its carousel to the game.
  - *Status (Groups):* `HideStatusBar`, called by `SunsetRoot` while the Groups menu style is chosen, hides Android's
    status bar on every screen, Settings and the setup included (`WindowInsetsControllerCompat`,
    `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`, so a swipe from the top still shows it for a moment). It hides it again on
    each `ON_RESUME`, in case another app left it showing, and shows it when another menu style is picked. Its place is taken by the status
    button at the right of the bottom info bar: a battery glyph with a bolt while charging, red at 15% or less.
    The button opens `StatusPanel`, which rises from it (`Modifier.risingFrom`, right edges aligned, no taller than
    the room above the button): the clock and date, then a scrolling list of lines (battery, volume, brightness,
    Wi-Fi, mobile only with telephony, Bluetooth, airplane mode, Do not disturb, VPN while on, Android's settings)
    and the notifications. `StatusPanelState` holds the selected line and takes the keys from `GroupsScreen`:
    left / right set volume (`AudioManager`, no permission) and brightness (`Settings.System`, needs "Modify system
    settings", and turns adaptive brightness off), A toggles Do not disturb (needs "Do Not Disturb access") or opens
    Android's panel or page for the rest, since apps can't switch Wi-Fi, Bluetooth or airplane mode since Android
    10 (`SystemControls`). Without a permission, A opens the page that grants it. `rememberSystemStatus` reads
    `SystemStatusReader` every 15 s, every second while the panel is open, again at once after a change, and never
    while a game covers the launcher. The Wi-Fi network's name (which needs location) isn't shown.
  - *Notifications:* `SunsetNotifications` is a `NotificationListenerService` that only runs once the user turns on
    notification access. It keeps the active, non-ongoing, non-summary notifications in a `StateFlow` (app name
    from the notification's own app info, title, text, time); A sends the notification's content intent (allowed to
    start an activity, since Sunset is in front), X cancels it. Nothing is stored.
- **Edit dialog:** rename, favorite, collections (tick boxes plus "New collection"), per-game emulator, find artwork
  online / pick local image / remove, move back to Apps, uninstall. While a collection's pill is selected, the dialog
  offers "Remove from <collection>" and leaves that collection out of the tick-box list.
- **Settings:** library folders, permission, rescan, collections (create, rename, delete), artwork key, home app, hidden apps, background, display and
  controls, per-platform emulators, emulator status, the emulator and system files in use and their problems (4.5.1),
  backup, setup again, debug info.
- **Home app:** `HomeApp.isDefault` asks `RoleManager.isRoleHeld(ROLE_HOME)` on Android 10 and up (resolving the
  HOME intent said yes while another launcher held the role), and the preferred HOME activity before that. While
  Sunset isn't the home app, the Settings entry starts `RoleManager.createRequestRoleIntent(ROLE_HOME)`, Android's
  "Set Sunset as your default home app?" dialog; once it is, the entry opens `ACTION_HOME_SETTINGS`. Both go through
  `StartActivityForResult`, and the result refreshes the device state, so the entry's text changes at once.
- **Setup wizard:** up to 14 pages with live previews. Choices are saved immediately, so "Skip" keeps them.

### 4.8 Gamepad input

- The games view is one focusable `Box` that handles keys in `onPreviewKeyEvent`: D-pad, A (or B when swapped) to
  launch, X/Y to edit, L1/R1 to change platform, L2/R2 to jump a letter (A-Z sort) or ten games, Start/Menu for
  Settings, Select for Apps, Down/Up between tiles and dock. `GroupsScreen` works the same way, with Up/Down
  between consoles and Up from the first console onto the top bar, where Left/Right move between the view menu,
  Search and Settings (`barItem`, reset to the view menu whenever the D-pad leaves the bar). Down from the last
  console (or the Android view's last row of apps) focuses the status button (`bottomFocus`); there A opens or closes
  the panel (`statusOpen`), up or B goes back, and the other keys are swallowed. Its menu is drawn inside the screen
  rather than as a popup, so the same handler (and the A/B swap) drives it.
- Everywhere else, `MainActivity` turns the confirm button into `DPAD_CENTER` (so Compose clicks the focused item) and
  the back button into a system back press.
- **Sounds and vibration** (`Feedback`): `MainActivity.dispatchKeyEvent` calls `beginKey` before a key reaches the
  screens and `endKey` after; a key that was handled gets its kind's cue (D-pad: move, L / R: page, confirm / X / Y:
  select, back, Start / Select: open). A screen that knows better plays its own cue (`Feedback.play`, a different
  console, the status panel's toggles, the launch jingle) or none (`Feedback.silent`, for keys it swallows) while
  it handles the key, which replaces the default. Only the outer key counts, so the `DPAD_CENTER` that the confirm
  button becomes doesn't sound twice, and held directions are limited to one blip per 45 ms. The sounds are
  synthesized once (44.1 kHz mono: pulse waves of 12.5, 25 and 50% duty for Retro, sines and triangles for Modern,
  each note with a short fade at both ends) into WAV files that a `SoundPool` plays on the media stream
  (`USAGE_GAME`); the launch jingle stops the blip before it. Vibration uses the predefined tick, click and heavy
  click effects (API 29+) or short one-shots.

### 4.9 Backgrounds and visual effects

- `AppBackground` draws on a `Canvas`: soft gradient glows, seven slowly drifting Material-style shapes, or four layered
  sine waves (PSP-like). One 45-second animation loop, can be turned off.
- Palettes: device colors (Material You) or six presets, each with light and dark versions.
- "Game artwork" background: the selected game's image is shrunk and box-blurred **once on the CPU**, cached (12 MB),
  then stretched to the screen. No per-frame GPU blur, which keeps it cheap on a handheld.
- Retro theme (`RetroBackground.kt`): the same styles drawn on a grid of 3 dp pixels. The dithered sky (five colors,
  4x4 Bayer matrix) is computed once per size into a small bitmap and stretched without smoothing. Waves become a
  sunset over the sea (`SunsetScene`): drawn one pixel per cell into a small bitmap with `android.graphics.Canvas`
  and no anti-aliasing, so even the turning rays have hard pixel edges. Sky, sea and the striped sun are drawn once;
  each step copies them and adds the rays (one turn per 45 s), the swaying reflection and the glints. Two bitmaps
  are used in turn, so the one on screen is never the one being drawn. The pixel desktop is stars plus drifting
  windows made of plain rectangles.
  The animation clock (`rememberRetroTick`, `LocalRetroTick`) is a timer, not a frame animation: it wakes up 15
  times a second from the uptime (so motion carries on where it would be), and the background and the swaying
  case read it, so the screen redraws at 15 fps instead of every display frame. On the emulator this took Sunset's
  idle CPU with a case in focus from about 93% of a core to about 30-45%. The timers run through
  `LaunchedWhileStarted` (`repeatOnLifecycle(STARTED)`), so they stop while a game covers the launcher (measured: no
  CPU at all then). The "Animations" setting (`LocalAnimations`) stops the clock and holds the case still.
  A linen texture (`PaperTexture`, a 96 px tile generated once) lies over it. "Game artwork" draws its small blurred
  bitmap without filtering (big pixels).

### 4.9.1 Themes

- `AppTheme` (Modern, Retro) is saved in `Prefs` and applied in `MainActivity` through `SunsetTheme(theme)`.
- Retro (`RetroTheme` in `Theme.kt`) sets a fixed light color scheme in a 70s palette (butter, paper, tomato,
  marigold, mint, teal, deep teal; deep teal instead of black for text, translucent brown for shadows), Pixelify
  Sans and Press Start 2P (bundled in `res/font`, OFL licenses in `assets/licenses`) and `PixelShape` corners.
  `LocalRetro` tells components that draw their own chrome (Groups top bar, console header, bottom bar, pop-up
  menus, `GameCard`, app tiles, hints) to use the pixel versions from `Retro.kt` (`pixelPanel`, `pixelFrame`,
  `hardShadow`, `PixelIcon`, `RetroButton`).
- 3D cases (`GameBox3D`): Compose layers are flat and don't share a 3D space, so a case is the front (a
  `GameCard` with `inCase = true`) plus one side face (the spine on the left, or the case's edge on the right),
  each a layer with `rotationY`. Both turn around the same edge of the front (`transformOrigin`), so they share one
  perspective and their edges meet; `translationX` moves the case back so it seems to turn around its centre. The
  angle comes from the card's signed distance to the middle (`caseAngle`) plus, for the case in focus, a sway
  (`rememberCaseSway`, 10 to 26 degrees). Everything is read in the layer blocks, so turning never recomposes.
- Launch animation (`RetroLaunchOverlay`): the Carousel and Groups styles report the middle case's bounds to a
  shared `LaunchStage` (`onGloballyPositioned`, a plain field so it never recomposes). On launch a copy of the case
  flies from there to the middle (spring, keyframed tilt) and the carousel hides its own case (`LaunchStage.flying`,
  read in a layer). A pixel dissolve (12 dp squares, ordered by distance from the case plus a 4x4 Bayer term) covers
  the screen in deep teal. When the case has landed, its disc slides out of its right side and turns with the
  theme's clock (the case moves left to keep both centred), or a cartridge or game card rises out of its top
  (`mediaShape` per console). It is ScreenScraper's `support-2D` picture if one was downloaded, otherwise
  `GameMediaPiece` draws it in 36-56 cells from the cover: a silver-rimmed disc with the cover as its label and a
  glint, or a cartridge in the console's plastic with notched corners and grip ridges, or a card with contacts. The emulator is started after 650 ms instead of 300 ms, so the flight is seen. When the
  launch ends (the game took over, or it failed) everything runs in reverse; after a real launch that happens when
  Sunset is shown again, so returning from a game drops the case back into the carousel. Modern keeps its circle wipe.
- Focus animation: `focusBrackets` draws four pixel corner brackets outside the focused item. They move in and out
  on `LocalFocusBeat`, one 150 ms timer for the whole theme (a coroutine, not a frame animation), read only while
  drawing, so only the focused item redraws.
- Loaders, after retro loaders on [Uiverse](https://uiverse.io/loaders): `RetroLoader` (blocks marching through a
  track, like the Windows XP boot screen; scanning), `RetroHourglass` plus `RetroTypewriter` (start-up curtain,
  artwork search) and `RetroSegments` (a battery-style bar; the launch overlay).
- Console icons (`ConsoleIcons`): one pixel silhouette per console (a shared one for the recomp apps, a robot for
  Android), drawn at one cell size so they read as a set, in the console headings (3 dp cells) and the bottom info
  bar's tag (2 dp).
- The Modern branch sets its own typography, shapes and `LocalRetro = false`, so a Modern preview inside Retro (the
  setup's theme page) doesn't inherit the pixel look.

### 4.10 Image caching and cold start

- `CoverCache` keeps decoded covers (up to 48 MB, downsampled to about 540 px wide) for the life of the process. It
  deliberately does not drop them under memory pressure, so returning from a game shows covers instantly.
- If Android killed the launcher while a heavy game ran, `BootCurtain` keeps the screen black for up to 1.5 s while the
  first 14 covers load, then fades in.

### 4.11 Backup and restore

- One ZIP: `backup.json` (all settings except the API key, the ScreenScraper and RetroAchievements accounts and the
  "tried" lists, every library row with its play time, and every collection with its game ids) and the artwork
  files. ScreenScraper details and RetroAchievements matches aren't in it; they are looked up again.
- Restore replaces settings, then replaces the library and collections inside a database transaction (entries that
  point at a missing game or collection are skipped), and deletes artwork the backup doesn't use. The restored
  settings show at once through `SettingsStore`'s change listener, and a scan restarts. ZIP entry names are reduced to plain file names, so a crafted ZIP can't write elsewhere.
- Folder permissions can't be backed up (Android ties them to the install), so ROM folders must be picked again after a
  reinstall.

---

## 5. Assessment

### 5.1 What is done well

- Clear, well-commented code.
- Offline-first: covers stored locally, the database is the source of truth.
- Defensive scanning: an unmounted SD card doesn't wipe the library, and a card under a new name or a moved file
  keeps its games.
- Handheld-aware performance: one-time CPU blur, a cover cache that survives memory pressure, the cold-start curtain,
  an option to stop background animation.
- Security basics are right: API key excluded from backups, ZIP path traversal blocked, `allowBackup=false`.
- The launch commands follow ES-DE's tested ones (5.3), with `content://` URIs and per-file read grants.

### 5.2 Problems and risks

**High**

| # | Problem | Why it matters |
|---|---|---|
| H1 | ~~Emulator launch data differs from ES-DE~~ Done: the launches follow ES-DE's (5.3), handing `content://` URIs with a read grant. Still to do: try them with the real emulators on the Odin. On the test emulator, the SAF and FileProvider grants were checked with Android's HTML viewer standing in for an emulator (the grant appears in `dumpsys activity permissions`), and the Winlator there is a stub without `XServerDisplayActivity`. | This decides whether games start at all. |
| H2 | ~~StrictMode VM policy wiped to allow `file://` URIs~~ Done: no launch sends `file://` any more, and the workaround is gone. | |
| H3 | ~~Emulator and platform definitions are Kotlin code~~ Done: JSON in `assets/systems`, changeable by the player's files in `/storage/emulated/0/Sunset` (4.5.1). A "test launch / show intent" screen is still to do. | |

**Medium**

| # | Problem | Why it matters |
|---|---|---|
| M1 | ~~Adding one setting touches about six places~~ Done: one `Settings` value from `SettingsStore` (4.1). A setting is now a `Prefs` property, a `Settings` field and the screen that shows it. | |
| M2 | ~~One ViewModel for the whole app~~ Done: `AppGraph` plus one view model per screen (4.1). The screens still take many parameters (`SettingsScreen` about 50). | |
| M3 | The UI observes the whole table. Every write (each downloaded cover, each launch) re-emits every row, and the UI re-filters and re-sorts during composition. | Fine at a few hundred games, sluggish at several thousand. |
| M4 | ~~A ROM's identity is its absolute path~~ Done: a game gone from its path is matched with a new file by its place in the system folder, then by file name, when the match is unique (4.3). A renamed file, or two moved files with the same name, are still new games. | |
| M5 | ~~Multi-disc games appear several times~~ Done: playlists, cue and gdi tracks and first discs (4.3). Discs of one game in different formats are still listed apart. | |
| M6 | ~~Arcade ROMs keep their short names~~ Done: MAME's full names from ES-DE's list (4.3). | |
| M7 | Artwork matching takes the first SteamGridDB result for the title, with no platform hint. One source only, and it needs an API key. | Wrong covers for common titles ("Tetris", remakes, ports). |
| M8 | "Already tried" lists are `SharedPreferences` string sets that grow forever and are rewritten on every change. | Minor slowness and clutter; belongs in the database. |
| M9 | ~~Scans and artwork downloads run in the ViewModel scope~~ Done: WorkManager jobs (4.3.1). ScreenScraper and RetroAchievements lookups run in `AppGraph.scope`, which lasts as long as the process. | |
| M10 | No automated tests: the unit tests were removed for now, and CI (GitHub Actions) only builds the APK on every push. Also missing: a minified release build. | Regressions go unnoticed until someone tries the app. |

**Low**

| # | Problem |
|---|---|
| L1 | All UI text is hard-coded in Kotlin, so no translations. |
| L2 | ~~No `onNewIntent` handling~~ Done: Home returns to the games view (4.1). |
| L3 | ~~"Set as home app" opens the system settings page~~ Done: Android's `RoleManager` dialog (4.7). |
| L4 | Restore writes settings before the database; if the database step fails, you get new settings with the old library. |
| L5 | The build prints about 40 warnings: deprecated Compose `ListItem` and `Slider` overloads, and unused `runCatching` results. |
| L6 | No LICENSE file. Without one, a public GitHub repository is "all rights reserved" by default. |

### 5.3 Emulator launch commands: Sunset vs ES-DE

ES-DE's placeholders: `%ROM%` is the raw path, `%ROMSAF%` a `content://` SAF URI (Sunset's `{safuri}`),
`%ROMPROVIDER%` a FileProvider URI (`{provider}`), `%INJECT%` a file's content (`{content}`).

Every emulator Sunset shares with ES-DE is now started the way ES-DE starts it: the same activity, action,
categories, data and extras (typed: string, boolean, integer, array), with SAF or FileProvider URIs where ES-DE uses
them. Sunset added ES-DE's entries for 3DS (Azahar, Lime3DS, AzaharPlus, Citra, Mandarine, Panda3DS, RetroArch's
Azahar core), Wii U (Cemu), PS3 (aPS3e in its three forms, ARMSX3, EmuCoreC), Windows (Winlator Glibc, Cmod, PRoot,
WinNative, GameNative, GameHub Lite), Xbox (X1 BOX, Xenra), Xbox 360 (aX360e), Dreamcast (Redream), ARMSX2's
other builds and NetherSX2's Turnip builds. What is left different:

| Emulator | Sunset | ES-DE |
|---|---|---|
| All | `NEW_TASK` + `CLEAR_TASK` always | `CLEAR_TASK` + `CLEAR_TOP` on some; `CLEAR_TASK` already starts a fresh task, so `CLEAR_TOP` adds nothing |
| Yuzu, Yuzu EA, Sudachi | `VIEW`, data = SAF URI (kept from before) | Not listed any more |
| Xendroid Plus | Xendroid's command, on its own package | Not listed |
| GameNative | One entry; `game_source` from the file's extension (`{store}`) | One entry per store |
| GameHub Lite | Sends `steamAppId` and `localGameId` | Also a "Local" entry with `localGameId` only |

Not added: ES-DE's emulators for systems Sunset doesn't have (MAME4droid, the computer systems and many more), the
nightly or fork builds of Dolphin and melonDS, Kenji-NX, Skyline, and RetroArch's 32-bit package.

Sources: <https://gitlab.com/es-de/emulationstation-de/-/blob/master/resources/systems/android/es_systems.xml>,
<https://gitlab.com/es-de/emulationstation-de/-/blob/master/resources/systems/android/es_find_rules.xml>,
<https://gitlab.com/es-de/emulationstation-de/-/blob/master/INSTALL.md> (meaning of each variable).

---

## 6. Is Kotlin + Jetpack Compose the right stack?

| Option | Fit for a handheld launcher | Notes |
|---|---|---|
| **Kotlin + Jetpack Compose** (current) | **Best** | Direct access to everything a launcher needs: `PackageManager`, `LauncherApps`, launch intents, SAF, pinned shortcuts, the HOME role. Google's recommended UI toolkit, Material You built in, small memory footprint (matters when the launcher sits behind a heavy emulator). |
| Flutter | Workable, no gain | Good animation performance, but every Android integration (intents, shortcuts, storage, package list) would still be written in Kotlin behind platform channels. Extra engine memory and APK size. Cross-platform is no benefit because a home launcher is Android-only. |
| React Native / Capacitor (web) | Poor | D-pad focus handling and smooth 60 fps carousels are harder; every native feature needs a plugin. |
| C++ with SDL/OpenGL (ES-DE's approach) or Godot/Unity | Only for desktop parity | Full control of rendering and themes, but you rebuild text input, focus, lists and accessibility yourself. Much more work. |
| Kotlin Multiplatform + Compose Multiplatform | Not needed now | Could later share UI with a desktop build; the launcher parts stay Android-only anyway. |

**Verdict:** keep Kotlin and Jetpack Compose. The problems in section 5 come from the architecture and the emulator
data, and changing the language would fix neither.

---

## 7. Plan

Done in 0.1.0: own package id and name, current toolchain (section 2), Gradle wrapper, Kotlin sources under
`src/main/kotlin`, a fresh database schema.

Done since: user collections (database version 4, Room schema export, migrations from version 1 and from version 3 of early development builds).

Next steps, in priority order (the first two decide whether games launch):

1. ~~**Emulator and system definitions as data.**~~ Done (4.5.1): JSON in the assets, changed by the player's files
   on storage. Still to do: a "test launch / show intent" screen for debugging.
2. ~~**Hand emulators `content://` URIs**~~ Done (4.5), with ES-DE's commands and systems.
3. ~~**One `Settings` value exposed as a single `Flow`**~~ Done (4.1), with `SettingsStore` over the existing
   `SharedPreferences` instead of DataStore, since the backup is built on them.
4. ~~**One ViewModel per screen**~~ Done (4.1): Root, Games, Apps, Setup and Settings over a hand-made `AppGraph`.
   Navigation Compose and Hilt were left out; four screens don't need them.
5. **Database:** migration tests, a separate table for artwork attempts, filtering and sorting in SQL. (Keeping
   games when their path changes is done, 4.3, matched by place and name rather than by file hash.)
6. ~~**Scanner:** multi-disc games, cue tracks, arcade names, ES-DE's `gamelist.xml`~~ Done (4.3, 4.6.1).
7. ~~**Background work through WorkManager**~~ Done for scans and SteamGridDB lookups (4.3.1).
8. **Networking via OkHttp or Ktor + kotlinx.serialization**, and a pluggable scraper interface: SteamGridDB,
   libretro-thumbnails (no API key needed, per platform), ScreenScraper (metadata, hash matching). Pass the platform
   when searching.
9. **One input layer** that maps key codes to actions (Confirm, Back, Menu, Next/Previous page, ...), supports
   remapping, and gives every screen the same focus behavior.
10. **Quality:** partly done: CI (GitHub Actions) builds the APK. The unit tests were removed for now and are not
    being written. Still to do: release signing and R8, UI text in `strings.xml`, clear the build warnings.
11. ~~**Launcher behavior:** `RoleManager` for "set as home"~~ Done (4.7), like `onNewIntent`, so Home returns to the
    games view.

---

## 8. Feature ideas

Done since this list was written: the Home view (a "Continue playing" row, stats, milestones, a game to try),
search (Groups), the game details page (game info), play time, RetroAchievements,
the status panel with quick settings, menu sounds and vibration, manuals, back covers and discs, ES-DE's game lists
and media, multi-disc games, arcade names, 3DS, Wii U, PS3 and Windows games.

**Library**
- A gamepad-friendly on-screen keyboard for search.
- Filters (genre, unplayed, favorites).
- Collections: custom order inside a collection (for example by release), cover art for the collection itself.
- Duplicate merging (the same game in two regions or formats), region preference.
- Import ES-DE's favorites and play counts (its `gamelist.xml` has them; only details and media are read now).

**Metadata**
- Screenshots in the game info.
- RetroAchievements hashing for disc systems (PlayStation, PSP, Saturn, Dreamcast, GameCube), which are matched by
  name for now.

**Launching**
- Per-game RetroArch core, launch profiles, a "test launch" screen.

**Play tracking**
- Optionally Android's usage stats, for play time that also counts games resumed from the recent apps.
- A RetroAchievements profile page (recent unlocks, points).

**Look and feel**
- Theme packs (JSON + images), per-platform colors and backgrounds.
- Background music, screensaver / attract mode.

**Device**
- A layout for HDMI / TV output.

**Data and family**
- Scheduled automatic backups, library sync between devices.
- Kid mode: locked settings, a restricted collection.

---

## 9. Decisions and open questions

Decided:
- Target device: AYN Odin 3 Portal.
- Distribution: GitHub releases (sideloaded), so "All files access" can stay.
- Name: Sunset (for now). Package id `io.github.davidleonel.sunset`.
- Approach: improve the existing code step by step, keeping a working launcher after every step.

Open:
1. Which emulators are installed on the Odin, and which of them start games correctly today?
2. Your top three features from section 8.
3. Which license to publish under (for example MIT, Apache-2.0 or GPL-3.0).
