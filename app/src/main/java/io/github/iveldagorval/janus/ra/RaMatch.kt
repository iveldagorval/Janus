package io.github.iveldagorval.janus.ra

import io.github.iveldagorval.janus.data.Game
import io.github.iveldagorval.janus.scan.Titles
import kotlinx.serialization.Serializable
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipFile

/** ES-DE system folder -> RetroAchievements console ID (from rcheevos' rc_consoles.h). */
object RaConsoles {
    private val map: Map<String, Int> = buildMap {
        fun m(id: Int, vararg systems: String) = systems.forEach { put(it, id) }
        m(1, "megadrive", "genesis", "megadrivejp")
        m(2, "n64")
        m(3, "snes", "sfc", "snesna", "satellaview", "sufami")
        m(4, "gb")
        m(5, "gba")
        m(6, "gbc")
        m(7, "nes", "famicom")
        m(8, "pcengine", "tg16", "supergrafx")
        m(9, "segacd", "megacd", "megacdjp")
        m(10, "sega32x", "sega32xjp", "sega32xna")
        m(11, "mastersystem", "mark3")
        m(12, "psx")
        m(13, "atarilynx")
        m(14, "ngp", "ngpc")
        m(15, "gamegear")
        m(16, "gc")
        m(17, "atarijaguar")
        m(18, "nds")
        m(19, "wii")
        m(21, "ps2")
        m(23, "odyssey2", "videopac")
        m(24, "pokemini")
        m(25, "atari2600")
        m(26, "dos")
        m(27, "arcade", "mame", "fbneo", "fba", "neogeo", "cps", "cps1", "cps2", "cps3")
        m(28, "virtualboy")
        m(29, "msx", "msx1", "msx2")
        m(33, "sg-1000")
        m(37, "amstradcpc")
        m(38, "apple2")
        m(39, "saturn", "saturnjp")
        m(40, "dreamcast")
        m(41, "psp")
        m(42, "cdimono1")
        m(43, "3do")
        m(44, "colecovision")
        m(45, "intellivision")
        m(46, "vectrex")
        m(47, "pc88")
        m(48, "pc98")
        m(49, "pcfx")
        m(50, "atari5200")
        m(51, "atari7800")
        m(52, "x68000")
        m(53, "wonderswan", "wonderswancolor")
        m(55, "scv")
        m(56, "neogeocd", "neogeocdjp")
        m(57, "channelf")
        m(58, "fmtowns")
        m(59, "zxspectrum")
        m(60, "gameandwatch")
        m(62, "n3ds")
        m(63, "supervision")
        m(64, "x1")
        m(65, "tic80")
        m(66, "to8")
        m(69, "megaduck")
        m(71, "arduboy")
        m(72, "wasm4")
        m(73, "arcadia")
        m(76, "pcenginecd", "tg-cd")
        m(80, "uzebox")
        m(81, "fds")
        m(82, "ps3")
    }

    fun forSystem(system: String): Int? = map[system]
}

/** A ROM file's RetroAchievements hash, remembered by size and modification time. */
@Serializable
data class HashEntry(val size: Long, val modified: Long, val md5: String?)

/**
 * RetroAchievements identifies cartridge games by an MD5 of the ROM, minus any copier header.
 * This covers those systems exactly; disc-based systems use complex hashes, so they fall back
 * to title matching.
 */
object RaHash {
    private const val MAX = 64L * 1024 * 1024

    /** Bytes to skip at the start for systems whose ROMs may carry a header, or null if the system isn't hashed. */
    private fun headerSkip(consoleId: Int, head: ByteArray, size: Long): Int? = when (consoleId) {
        1, 4, 5, 6, 10, 11, 14, 15, 24, 25, 28, 33, 44, 53, 57, 63, 69 -> 0
        7 -> if (head.startsWith("NES\u001A")) 16 else 0
        81 -> if (head.startsWith("FDS\u001A")) 16 else 0
        3 -> if (size % 8192 == 512L) 512 else 0
        8 -> if (size % 131072 == 512L) 512 else 0
        13 -> if (head.startsWith("LYNX\u0000")) 64 else 0
        51 -> if (head.size > 10 && String(head, 1, 9, Charsets.ISO_8859_1) == "ATARI7800") 128 else 0
        else -> null
    }

    private fun ByteArray.startsWith(s: String): Boolean =
        size >= s.length && s.indices.all { this[it] == s[it].code.toByte() }

    fun hash(file: File, consoleId: Int): String? {
        if (!file.isFile || file.length() > MAX) return null
        return runCatching {
            if (file.extension.equals("zip", true)) {
                ZipFile(file).use { zip ->
                    val entries = zip.entries().toList().filter { !it.isDirectory }
                    val entry = entries.singleOrNull() ?: return null
                    if (entry.size > MAX) return null
                    zip.getInputStream(entry).use { md5(it, consoleId, entry.size) }
                }
            } else {
                file.inputStream().buffered().use { md5(it, consoleId, file.length()) }
            }
        }.getOrNull()
    }

    private fun md5(raw: InputStream, consoleId: Int, size: Long): String? {
        // Zip entry streams can't rewind, so peeking at the header needs a buffer.
        val input = if (raw.markSupported()) raw else raw.buffered()
        val head = ByteArray(16)
        input.mark(1024)
        val n = input.read(head)
        input.reset()
        val skip = headerSkip(consoleId, head.copyOf(maxOf(n, 0)), size) ?: return null
        var left = skip.toLong()
        while (left > 0) {
            val k = input.skip(left)
            if (k <= 0) { if (input.read() < 0) return null; left-- } else left -= k
        }
        val md = MessageDigest.getInstance("MD5")
        val buf = ByteArray(64 * 1024)
        while (true) {
            val r = input.read(buf)
            if (r < 0) break
            md.update(buf, 0, r)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}

/** Matches library games to RetroAchievements games: exact hash first, then title. */
object RaMatcher {
    /** Title keys for a RetroAchievements title. "A | B" lists alternative names. Hacks and subsets are skipped. */
    fun keys(raTitle: String): List<String> {
        if (raTitle.startsWith("~") || "[Subset" in raTitle) return emptyList()
        return raTitle.split("|").map { Titles.key(it.trim()) }.filter { it.isNotEmpty() }
    }

    fun gameKeys(g: Game): List<String> = buildList {
        add(Titles.key(g.title))
        add(Titles.key(Titles.baseName(File(g.path))))
        g.variants.forEach { add(Titles.key(Titles.baseName(File(it)))) }
    }.filter { it.isNotEmpty() }.distinct()
}
