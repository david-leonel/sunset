package io.github.davidleonel.sunset.data

import java.io.File

/**
 * Games built by Peanuts Native (github.com/igawa6/peanuts-native), which turns Switch games into
 * native Android code and plays them inside its own app.
 *
 * Peanuts Native keeps its library to itself, but it can keep one small entry file per game that is
 * ready to play in a folder you pick (in Peanuts Native: Settings > Library > Add folder > Frontend).
 * That is how frontends list its games, and how Sunset does too: put that folder inside one of
 * Sunset's ROM folders and every built game shows up on the next scan. An entry appears once a build
 * is finished and goes away when the game is removed from Peanuts Native.
 *
 * An entry is named `<game name> [<title ID>].nutshell`, for example
 * `Pokémon Legends Z-A [0100F43008C44000].nutshell`, and holds two lines: `Peanuts Native <app id>`
 * and the title ID. Peanuts Native starts it when handed the file's path (see [Emulators]).
 * Banana Native, which Peanuts Native was forked from, has no such entries: its games are listed by
 * their .nup files instead (see [Platforms]).
 * Format and launch contract: peanuts-docs/players/LAUNCHERS.md in that repository.
 */
object PeanutsNative {
    const val PLATFORM_ID = "peanuts"
    const val EXTENSION = "nutshell"

    /** How an entry's first line starts; then comes the id of the app that wrote it. */
    private const val MARK = "Peanuts Native "

    /** Peanuts Native writes entries of a few dozen bytes. Anything much bigger isn't one. */
    private const val MAX_BYTES = 512L

    /** The entries directly inside [folder] (Peanuts Native never writes into subfolders). */
    fun entriesIn(folder: File): List<ScannedRom> =
        folder.listFiles().orEmpty()
            .filter { it.isFile && !it.name.startsWith(".") && it.extension.equals(EXTENSION, ignoreCase = true) && isEntry(it) }
            .map { ScannedRom(it.absolutePath, PLATFORM_ID, RomScanner.cleanTitle(it.name)) }

    /** Whether [file] was written by Peanuts Native, so a stray file with the same extension isn't listed. */
    private fun isEntry(file: File): Boolean =
        file.length() <= MAX_BYTES && runCatching {
            file.bufferedReader().use { it.readLine() }?.trim()?.startsWith(MARK) == true
        }.getOrDefault(false)
}
