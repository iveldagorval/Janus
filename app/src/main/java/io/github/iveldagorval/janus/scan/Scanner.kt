package io.github.iveldagorval.janus.scan

import android.content.Context
import io.github.iveldagorval.janus.data.Game
import io.github.iveldagorval.janus.data.Library
import io.github.iveldagorval.janus.data.NATIVE_SYSTEM
import io.github.iveldagorval.janus.data.Settings
import io.github.iveldagorval.janus.data.SystemInfo
import io.github.iveldagorval.janus.esde.Esde
import io.github.iveldagorval.janus.esde.EsdeConfig
import io.github.iveldagorval.janus.esde.Gamelist
import io.github.iveldagorval.janus.esde.SystemDef
import java.io.File

/** Builds the game library from ROM folders, save folders, ES-DE data and installed apps. */
class Scanner(
    private val ctx: Context,
    private val config: EsdeConfig,
    private val esde: Esde?,
    private val volumes: List<File>,
) {
    private val skipDirs = setOf(
        "media", "images", "videos", "manuals", "downloaded_media", "snap", "snaps", "boxart",
        "screenshots", "covers", "titles", "bios", "saves", "states", "imgs",
    )
    companion object {
        /** ES-DE systems for launching ordinary apps and emulators themselves, not games. */
        val NON_GAME_SYSTEMS = setOf("androidapps", "emulators")
    }

    private val imageExts = setOf("png", "jpg", "jpeg", "webp")
    private val coverTypes = listOf("covers", "3dboxes", "miximages")
    private val backdropTypes = listOf("screenshots", "fanart", "titlescreens")

    private class Found(val sys: SystemDef, val dir: File, val files: List<File>)

    fun scan(settings: Settings, progress: (label: String, fraction: Float) -> Unit): Library {
        val roots = settings.romRoots.map(::File).filter { it.isDirectory }
        val saveNames = HashSet<String>(4096)

        // 1. Find system folders (ROMs/snes, ROMs/psx, ...) using ES-DE's folder names.
        val sysDirs = ArrayList<Pair<SystemDef, File>>()
        for (sys in config.systems.values) {
            if (sys.name in NON_GAME_SYSTEMS) continue
            if (sys.path.startsWith("%ROMPATH%")) {
                val rel = sys.path.removePrefix("%ROMPATH%").trimStart('/', '\\')
                for (r in roots) File(r, rel).takeIf { it.isDirectory }?.let { sysDirs += sys to it }
            } else {
                File(sys.path).takeIf { it.isDirectory }?.let { sysDirs += sys to it }
            }
        }

        // 2. Walk each system folder for game files; note any save files found alongside ROMs.
        val found = ArrayList<Found>()
        sysDirs.forEachIndexed { i, (sys, dir) ->
            progress(sys.fullName, 0.05f + 0.7f * i / sysDirs.size.coerceAtLeast(1))
            val files = ArrayList<File>()
            walk(dir, sys.extensions, 0, files, saveNames)
            if (files.isNotEmpty()) found += Found(sys, dir, files)
        }

        // 3. Index save folders.
        progress("Save files", 0.8f)
        val saveDirs = SaveIndex.defaultDirs(volumes) +
            settings.extraSaveDirs.map(::File).filter { it.isDirectory }
        saveDirs.forEach { SaveIndex.indexDir(it, saveNames) }

        // 4. Build games.
        progress("Organizing library", 0.9f)
        val games = LinkedHashMap<String, Game>()
        val esdeEmulators = HashMap<String, String>()
        val mediaRoot = esde?.mediaDirectory()
        val gamelists = HashMap<String, Gamelist>()

        for (f in found) {
            val sys = f.sys
            val gl = gamelists.getOrPut(sys.name) { esde?.gamelist(sys.name) ?: Gamelist.EMPTY }
            gl.alternativeEmulator?.let { esdeEmulators[sys.name] = it }

            val hidden = referencedFiles(f.files)
            val groups = LinkedHashMap<String, MutableList<File>>()
            for (file in f.files) {
                if (file.path.lowercase() in hidden) continue
                val base = Titles.baseName(file)
                if (Titles.isBios(base)) continue
                val rel = file.relativeTo(f.dir).path
                if (gl.entries[rel.lowercase()]?.hidden == true) continue
                val key = Titles.key(base).ifEmpty { base.lowercase() }
                groups.getOrPut(key) { ArrayList(2) } += file
            }

            val covers = mediaRoot?.let { m -> coverTypes.map { indexMedia(File(m, "${sys.name}/$it")) } }.orEmpty()
            val backdrops = mediaRoot?.let { m -> backdropTypes.map { indexMedia(File(m, "${sys.name}/$it")) } }.orEmpty()

            for ((key, variants) in groups) {
                val id = "${sys.name}/$key"
                if (id in games) continue
                val best = variants.minBy { Titles.variantScore(it, settings.region) }
                val rels = variants.map { it.relativeTo(f.dir).path }
                val bestRel = best.relativeTo(f.dir).path
                val bestEntry = gl.entries[bestRel.lowercase()]
                val allEntries = rels.mapNotNull { gl.entries[it.lowercase()] }
                val base = Titles.baseName(best)
                val mediaKeys = (listOf(bestRel) + rels).map { it.substringBeforeLast('.').lowercase() }

                games[id] = Game(
                    id = id,
                    system = sys.name,
                    title = bestEntry?.name?.takeIf { it.isNotBlank() } ?: Titles.clean(base),
                    path = best.path,
                    variants = if (variants.size > 1) variants.map { it.path } else emptyList(),
                    tags = Titles.tags(base),
                    hasSave = variants.any { Titles.baseName(it).lowercase() in saveNames },
                    esdePlayCount = allEntries.maxOfOrNull { it.playCount } ?: 0,
                    esdeLastPlayed = allEntries.mapNotNull { it.lastPlayed }.maxOrNull(),
                    cover = lookup(covers, mediaKeys),
                    backdrop = lookup(backdrops, mediaKeys),
                    altEmulator = bestEntry?.altEmulator,
                )
            }
        }

        // 5. Installed Android games the user picked.
        val pm = ctx.packageManager
        val appSystemPackages = games.values
            .filter { it.system == "androidgames" }
            .mapNotNull { runCatching { File(it.path).readText().trim().substringBefore('/') }.getOrNull() }
            .toSet()
        for (pkg in settings.nativePackages) {
            if (pkg in appSystemPackages) continue
            val ai = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: continue
            val id = "$NATIVE_SYSTEM/$pkg"
            games[id] = Game(id = id, system = NATIVE_SYSTEM, title = pm.getApplicationLabel(ai).toString(), path = pkg)
        }

        val counts = games.values.groupingBy { it.system }.eachCount()
        val systems = config.systems.values.filter { (counts[it.name] ?: 0) > 0 }
            .map { SystemInfo(it.name, it.fullName, counts[it.name] ?: 0) }
            .toMutableList()
        counts[NATIVE_SYSTEM]?.let { systems += SystemInfo(NATIVE_SYSTEM, "Android", it) }

        progress("Done", 1f)
        return Library(
            games = games.values.sortedWith(compareBy({ it.system }, { it.title.lowercase() })),
            systems = systems,
            esdeEmulators = esdeEmulators,
            scannedAt = System.currentTimeMillis(),
        )
    }

    private fun walk(dir: File, exts: Set<String>, depth: Int, out: MutableList<File>, saves: MutableSet<String>) {
        val children = dir.listFiles() ?: return
        for (f in children) {
            val name = f.name
            if (name.startsWith('.')) continue
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext.isNotEmpty() && ext in exts) {
                // Includes ES-DE's "directories interpreted as files" (e.g. a folder named Game.ps3).
                out += f
                continue
            }
            val saveKey = SaveIndex.normalize(name)
            if (saveKey != null) {
                saves += saveKey
            } else if (depth < 4 && name.lowercase() !in skipDirs && f.isDirectory) {
                walk(f, exts, depth + 1, out, saves)
            }
        }
    }

    /** Files listed inside .m3u/.cue/.gdi/.ccd sheets, which shouldn't appear as separate games. */
    private fun referencedFiles(files: List<File>): Set<String> {
        val hidden = HashSet<String>()
        val cueFile = Regex("""FILE\s+"?([^"\r\n]+?)"?\s+(BINARY|MOTOROLA|WAVE|MP3|AIFF)""", RegexOption.IGNORE_CASE)
        val gdiLine = Regex("""^\s*\d+\s+\d+\s+\d+\s+\d+\s+(?:"([^"]+)"|(\S+))""")
        for (f in files) {
            val ext = Titles.extension(f)
            if (ext !in setOf("m3u", "cue", "gdi", "ccd")) continue
            val parent = f.parentFile ?: continue
            if (ext == "ccd") {
                val base = Titles.baseName(f)
                listOf("img", "sub").forEach { hidden += File(parent, "$base.$it").path.lowercase() }
                continue
            }
            if (!f.isFile || f.length() > 256_000) continue
            val text = runCatching { f.readText() }.getOrNull() ?: continue
            when (ext) {
                "m3u" -> text.lineSequence().map { it.trim() }
                    .filter { it.isNotEmpty() && !it.startsWith("#") }
                    .forEach { hidden += (if (it.startsWith("/")) File(it) else File(parent, it)).path.lowercase() }
                "cue" -> cueFile.findAll(text).forEach { hidden += File(parent, it.groupValues[1].trim()).path.lowercase() }
                "gdi" -> text.lineSequence().drop(1).forEach { line ->
                    gdiLine.find(line)?.let { m ->
                        hidden += File(parent, m.groupValues[1].ifEmpty { m.groupValues[2] }).path.lowercase()
                    }
                }
            }
        }
        return hidden
    }

    /** Maps "subfolder/game name" (lowercase, no extension) to an image path. */
    private fun indexMedia(root: File): Map<String, String> {
        if (!root.isDirectory) return emptyMap()
        val m = HashMap<String, String>()
        fun walk(d: File, prefix: String, depth: Int) {
            val children = d.listFiles() ?: return
            for (f in children) {
                val n = f.name
                val ext = n.substringAfterLast('.', "").lowercase()
                if (ext in imageExts) m[(prefix + n.substringBeforeLast('.')).lowercase()] = f.path
                else if (depth < 3 && f.isDirectory) walk(f, "$prefix$n/", depth + 1)
            }
        }
        walk(root, "", 0)
        return m
    }

    private fun lookup(indexes: List<Map<String, String>>, keys: List<String>): String? =
        indexes.firstNotNullOfOrNull { idx -> keys.firstNotNullOfOrNull { idx[it] } }
}
