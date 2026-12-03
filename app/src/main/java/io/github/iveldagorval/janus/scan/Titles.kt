package io.github.iveldagorval.janus.scan

import java.io.File

/** Filename clean-up, title matching and regional-variant ranking. */
object Titles {
    private val tagGroup = Regex("""\s*[(\[][^)\]]*[)\]]""")
    private val tagInner = Regex("""[(\[]([^)\]]*)[)\]]""")
    private val articleSuffix = Regex("""^(.*?), (The|A|An)(\s+-.*|:.*)?$""", RegexOption.IGNORE_CASE)
    private val discRx = Regex("""(?:disc|disk|cd)\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val badDump = Regex("""^(beta|proto|prototype|demo|sample|kiosk|debug|pre-release|preview)\b.*""", RegexOption.IGNORE_CASE)

    fun baseName(f: File): String {
        val n = f.name
        val dot = n.lastIndexOf('.')
        return if (dot > 0) n.substring(0, dot) else n
    }

    fun extension(f: File): String = f.name.substringAfterLast('.', "").lowercase()

    fun tags(base: String): List<String> =
        tagInner.findAll(base).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.toList()

    /** "Legend of Zelda, The - A Link to the Past (USA) [!]" -> "The Legend of Zelda - A Link to the Past" */
    fun clean(base: String): String {
        var t = tagGroup.replace(base, "").replace('_', ' ').trim()
        articleSuffix.find(t)?.let { m ->
            t = "${m.groupValues[2]} ${m.groupValues[1]}${m.groupValues[3]}"
        }
        return t.replace(Regex("\\s{2,}"), " ").trim().ifEmpty { base }
    }

    /** Key used to merge regional duplicates and multi-disc sets. */
    fun key(base: String): String = clean(base).lowercase()
        .replace("&", "and")
        .replace(Regex("^(the|a|an) "), "")
        .replace(Regex("[^\\p{L}\\p{N}]"), "")

    private fun regionAliases(region: String): Set<String> = when (region) {
        "USA" -> setOf("usa", "us", "u", "america", "north america", "ntsc-u")
        "Europe" -> setOf("europe", "eu", "e", "uk", "pal", "germany", "france", "spain", "italy", "australia")
        "Japan" -> setOf("japan", "jp", "jpn", "j", "ntsc-j")
        "World" -> setOf("world", "w")
        else -> setOf(region.lowercase())
    }

    /** Lower is better. Prefers the user's region, full releases, disc 1 and playlist files. */
    fun variantScore(f: File, primaryRegion: String): Int {
        val tags = tags(baseName(f)).map { it.lowercase() }
        val order = listOf(primaryRegion) + listOf("USA", "World", "Europe", "Japan").filter { it != primaryRegion }
        val parts = tags.flatMap { t -> t.split(',').map { it.trim() } }
        val regionIdx = order.indexOfFirst { r -> regionAliases(r).any { it in parts } }
        var s = if (regionIdx >= 0) regionIdx * 10 else 45
        if (tags.any { badDump.matches(it) }) s += 200
        if (tags.any { it.startsWith("hack") || it == "unl" || it == "pirate" || it == "aftermarket" }) s += 100
        tags.firstNotNullOfOrNull { discRx.find(it) }?.groupValues?.get(1)?.toIntOrNull()?.let { s += (it - 1) * 2 }
        if (tags.any { it == "!" }) s -= 2
        when (extension(f)) {
            "m3u" -> s -= 6
            "chd", "cue", "gdi", "pbp" -> s -= 1
        }
        return s
    }

    private val biosNames = setOf(
        "neogeo", "pgm", "naomi", "naomi2", "awbios", "skns", "cpzn1", "cpzn2", "hng64",
        "isgsm", "decocass", "stvbios", "qsound", "nss", "megaplay", "playch10", "f355bios",
        "hod2bios", "airlbios", "gp32", "konamigx", "taitofx1", "coh1000a", "coh1000c",
    )

    fun isBios(base: String): Boolean {
        val l = base.lowercase()
        return "[bios]" in l || "(bios)" in l || l.startsWith("bios") || l.startsWith("scph") || l in biosNames
    }
}
