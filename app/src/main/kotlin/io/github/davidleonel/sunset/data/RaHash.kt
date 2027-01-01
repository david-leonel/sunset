package io.github.davidleonel.sunset.data

import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.zip.ZipFile

/**
 * RetroAchievements' id for a file: an MD5, worked out the way their emulators do it (rcheevos), so
 * it matches the hashes RetroAchievements lists for each game. See
 * https://docs.retroachievements.org/developer-docs/game-identification.html
 *
 * Only cartridge systems, the DS and arcade are done here: their hash is the file (less a copier
 * header, or in the N64's byte order) or a few parts of it. Disc systems hash the boot files inside
 * the disc image, which would mean reading ISO, CHD and the like; those games are found by name
 * instead (see [RetroAchievementsRepository]).
 */
object RaHash {
    /** RetroAchievements' number for each platform Sunset knows (null: none, or no achievements there). */
    fun consoleId(platformId: String?): Int? = when (platformId) {
        "genesis" -> 1
        "n64" -> 2
        "snes" -> 3
        "gb" -> 4
        "gba" -> 5
        "gbc" -> 6
        "nes" -> 7
        "pcengine" -> 8
        "mastersystem" -> 11
        "psx" -> 12
        "gamegear" -> 15
        "gc" -> 16
        "nds" -> 18
        "wii" -> 19
        "ps2" -> 21
        "atari2600" -> 25
        "arcade", "neogeo" -> 27
        "saturn" -> 39
        "dreamcast" -> 40
        "psp" -> 41
        else -> null
    }

    /** Whether Sunset can hash this platform's files (otherwise its games are matched by name). */
    fun hashes(platformId: String?): Boolean = platformId in HASHED

    private val HASHED = setOf("genesis", "n64", "snes", "gb", "gba", "gbc", "nes", "pcengine", "mastersystem", "gamegear", "nds", "atari2600", "arcade", "neogeo")

    /** Cartridges are small; anything bigger than this isn't one, and isn't read. */
    private const val MAX_ROM_BYTES = 64L * 1024 * 1024

    /** The hash of [file] for [platformId], or null if it can't be worked out. */
    fun hash(file: File, platformId: String?): String? {
        if (!hashes(platformId) || !file.isFile) return null
        // Arcade: the file's name, not its contents (case matters).
        if (platformId == "arcade" || platformId == "neogeo") return md5(file.nameWithoutExtension.toByteArray())
        // 7-Zip archives can't be opened without a library; those games are matched by name.
        if (file.name.endsWith(".7z", ignoreCase = true)) return null
        if (platformId == "nds" && !file.name.endsWith(".zip", ignoreCase = true)) return RandomAccessFile(file, "r").use { nds(it) }
        if (file.name.endsWith(".zip", ignoreCase = true)) {
            ZipFile(file).use { zip ->
                // The ROM inside: the first file with the platform's own extension, else the first file.
                val extensions = Platforms.byId(platformId)?.extensions.orEmpty() - setOf("zip", "7z")
                val entries = zip.entries().toList().filter { !it.isDirectory }
                val entry = entries.firstOrNull { it.name.substringAfterLast('.').lowercase() in extensions } ?: entries.firstOrNull() ?: return null
                if (entry.size > MAX_ROM_BYTES) return null
                val bytes = zip.getInputStream(entry).use { it.readLimited(MAX_ROM_BYTES) } ?: return null
                return contents(bytes, platformId)
            }
        }
        if (file.length() > MAX_ROM_BYTES) return null
        return contents(file.readBytes(), platformId)
    }

    /** The hash of a whole cartridge image, by the system's rules. */
    private fun contents(rom: ByteArray, platformId: String?): String? = when (platformId) {
        // An iNES header ("NES" and 0x1A) isn't part of the game.
        "nes" -> if (rom.startsWith(byteArrayOf(0x4E, 0x45, 0x53, 0x1A))) md5(rom, 16) else md5(rom)
        // A copier header: 512 bytes more than a multiple of 8 KB.
        "snes" -> if (rom.size % 8192 == 512) md5(rom, 512) else md5(rom)
        // The same for the PC Engine, with 128 KB.
        "pcengine" -> if (rom.size % 131072 == 512) md5(rom, 512) else md5(rom)
        "n64" -> md5(bigEndianN64(rom))
        "nds" -> nds(ByteArrayAccess(rom))
        else -> md5(rom)
    }

    /**
     * N64 images come in three byte orders; the hash is always of the big-endian one (.z64). A .v64
     * has every pair of bytes swapped, a .n64 every group of four reversed.
     */
    private fun bigEndianN64(rom: ByteArray): ByteArray {
        if (rom.size < 4) return rom
        val first = rom[0].toInt() and 0xFF
        return when (first) {
            0x37 -> ByteArray(rom.size) { i -> rom[i xor 1] }
            0x40 -> ByteArray(rom.size) { i -> rom[(i and 3.inv()) + 3 - (i and 3)] }
            else -> rom
        }
    }

    /** Something to read a DS image from, whether a file or bytes from a ZIP. */
    private interface Access {
        val length: Long
        fun read(at: Long, count: Int): ByteArray?
    }

    private class ByteArrayAccess(private val bytes: ByteArray) : Access {
        override val length get() = bytes.size.toLong()
        override fun read(at: Long, count: Int): ByteArray? =
            if (at < 0 || count < 0 || at + count > bytes.size) null else bytes.copyOfRange(at.toInt(), at.toInt() + count)
    }

    private fun nds(file: RandomAccessFile): String? = nds(object : Access {
        override val length get() = file.length()
        override fun read(at: Long, count: Int): ByteArray? {
            if (at < 0 || count < 0 || at + count > file.length()) return null
            val out = ByteArray(count)
            file.seek(at)
            file.readFully(out)
            return out
        }
    })

    /**
     * The DS: the 0x160-byte header, the ARM9 and ARM7 boot code it points at, and the 0xA00 bytes of
     * icon and title, one after the other.
     */
    private fun nds(rom: Access): String? {
        val header = rom.read(0, 0x160) ?: return null
        fun u32(at: Int) = (header[at].toLong() and 0xFF) or ((header[at + 1].toLong() and 0xFF) shl 8) or
            ((header[at + 2].toLong() and 0xFF) shl 16) or ((header[at + 3].toLong() and 0xFF) shl 24)
        val arm9At = u32(0x20)
        val arm9Size = u32(0x2C)
        val arm7At = u32(0x30)
        val arm7Size = u32(0x3C)
        val iconAt = u32(0x68)
        // rcheevos gives up on boot code this big; so does this.
        if (arm9Size + arm7Size > 16L * 1024 * 1024) return null
        val digest = MessageDigest.getInstance("MD5")
        digest.update(header)
        digest.update(rom.read(arm9At, arm9Size.toInt()) ?: return null)
        digest.update(rom.read(arm7At, arm7Size.toInt()) ?: return null)
        // Some homebrew has no icon; rcheevos then hashes without it.
        if (iconAt != 0L) rom.read(iconAt, 0xA00)?.let { digest.update(it) }
        return digest.digest().toHex()
    }

    private fun md5(bytes: ByteArray, skip: Int = 0): String {
        val digest = MessageDigest.getInstance("MD5")
        digest.update(bytes, skip, bytes.size - skip)
        return digest.digest().toHex()
    }

    private fun ByteArray.startsWith(prefix: ByteArray) = size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun InputStream.readLimited(limit: Long): ByteArray? {
        val bytes = readBytes()
        return if (bytes.size > limit) null else bytes
    }
}
