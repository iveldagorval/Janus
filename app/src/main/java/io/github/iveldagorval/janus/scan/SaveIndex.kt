package io.github.iveldagorval.janus.scan

import java.io.File

/**
 * Recognises save files and save states and reduces them to the ROM name they belong to,
 * e.g. "Chrono Trigger (USA).state1.png" -> "chrono trigger (usa)".
 */
object SaveIndex {
    private val saveExts = setOf(
        "srm", "sav", "sa1", "dsv", "dss", "mcd", "mcr", "mpk", "eep", "fla", "sra",
        "state", "auto", "rtc", "nv", "ml1", "ml2", "ml3", "ml4", "ml5", "ss0",
    )
    private val numberedState = Regex("""^(state\d+|st\d|ss\d)$""")
    private val slotSuffix = Regex("""_\d+$""")

    private fun isSaveExt(ext: String) = ext in saveExts || numberedState.matches(ext)

    /** Returns the normalised ROM name for a save/state file, or null if [fileName] isn't one. */
    fun normalize(fileName: String): String? {
        var n = fileName.lowercase()
        if (n.endsWith(".png")) n = n.removeSuffix(".png")
        var changed = false
        var wasDss = false
        repeat(2) {
            val dot = n.lastIndexOf('.')
            if (dot > 0) {
                val ext = n.substring(dot + 1)
                if (isSaveExt(ext)) {
                    if (ext == "dss") wasDss = true
                    n = n.substring(0, dot)
                    changed = true
                }
            }
        }
        if (!changed || n.isEmpty()) return null
        if (wasDss) n = slotSuffix.replace(n, "")
        return n
    }

    /** Walks a save folder (a few levels deep, e.g. RetroArch's per-core folders) into [out]. */
    fun indexDir(dir: File, out: MutableSet<String>, depth: Int = 0, budget: IntArray = intArrayOf(200_000)) {
        val children = dir.listFiles() ?: return
        for (f in children) {
            if (budget[0]-- <= 0) return
            val name = f.name
            if (name.startsWith('.')) continue
            val key = normalize(name)
            if (key != null) out += key
            else if (depth < 3 && f.isDirectory) indexDir(f, out, depth + 1, budget)
        }
    }

    /** Common save locations that live outside Android/data (which Android blocks). */
    fun defaultDirs(volumes: List<File>): List<File> {
        val rel = listOf(
            "RetroArch/saves", "RetroArch/states",
            "DraStic/backup", "DraStic/savestates",
            "duckstation/memcards", "duckstation/savestates",
            "saves", "Saves", "states", "Emulation/saves", "Emulation/states",
        )
        return volumes.flatMap { v -> rel.map { File(v, it) } }.filter { it.isDirectory }
            .distinctBy { it.path.lowercase() }
    }
}
