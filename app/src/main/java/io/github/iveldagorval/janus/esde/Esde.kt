package io.github.iveldagorval.janus.esde

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File

data class GamelistEntry(
    val name: String?,
    val playCount: Int,
    val lastPlayed: String?,
    val altEmulator: String?,
    val hidden: Boolean,
)

/** An ES-DE gamelist.xml: entries keyed by lowercase path relative to the system folder. */
class Gamelist(val entries: Map<String, GamelistEntry>, val alternativeEmulator: String?) {
    companion object {
        val EMPTY = Gamelist(emptyMap(), null)
    }
}

/** Read-only view of an ES-DE application data folder (usually /storage/emulated/0/ES-DE). */
class Esde(val dir: File) {
    private val settingsText: String? by lazy {
        runCatching { File(dir, "settings/es_settings.xml").takeIf { it.isFile }?.readText() }.getOrNull()
    }

    private fun setting(name: String): String? = settingsText?.let {
        Regex("""<string name="$name" value="([^"]*)"""").find(it)?.groupValues?.get(1)
    }?.takeIf { it.isNotBlank() }

    /** The ROMs folder the user picked in ES-DE's onboarding, if it's an absolute path. */
    fun romDirectory(): File? = setting("ROMDirectory")?.takeIf { it.startsWith("/") }?.let(::File)

    fun mediaDirectory(): File =
        setting("MediaDirectory")?.takeIf { it.startsWith("/") }?.let(::File)
            ?: File(dir, "downloaded_media")

    fun gamelist(system: String): Gamelist = parseGamelist(File(dir, "gamelists/$system/gamelist.xml"))

    companion object {
        fun detect(volumes: List<File>): File? = volumes.map { File(it, "ES-DE") }
            .firstOrNull { File(it, "gamelists").isDirectory || File(it, "settings").isDirectory }

        fun parseGamelist(f: File): Gamelist {
            if (!f.isFile) return Gamelist.EMPTY
            val map = HashMap<String, GamelistEntry>()
            var alt: String? = null
            try {
                f.inputStream().buffered().use { input ->
                    val p = Xml.newPullParser()
                    p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                    p.setInput(input, null)
                    var inGame = false
                    var inAlt = false
                    var path: String? = null
                    var name: String? = null
                    var playCount = 0
                    var lastPlayed: String? = null
                    var altEmu: String? = null
                    var hidden = false
                    var ev = p.eventType
                    while (ev != XmlPullParser.END_DOCUMENT) {
                        if (ev == XmlPullParser.START_TAG) {
                            when (p.name) {
                                "game" -> {
                                    inGame = true; path = null; name = null; playCount = 0
                                    lastPlayed = null; altEmu = null; hidden = false
                                }
                                "alternativeEmulator" -> inAlt = true
                                "label" -> if (inAlt) alt = p.nextText().trim().ifEmpty { null }
                                "path" -> if (inGame) path = p.nextText().trim()
                                "name" -> if (inGame) name = p.nextText().trim()
                                "playcount" -> if (inGame) playCount = p.nextText().trim().toIntOrNull() ?: 0
                                "lastplayed" -> if (inGame) lastPlayed = p.nextText().trim().ifEmpty { null }
                                "altemulator" -> if (inGame) altEmu = p.nextText().trim().ifEmpty { null }
                                "hidden" -> if (inGame) hidden = p.nextText().trim() == "true"
                            }
                        } else if (ev == XmlPullParser.END_TAG) {
                            when (p.name) {
                                "game" -> {
                                    inGame = false
                                    path?.let { map[normalizeRel(it)] = GamelistEntry(name, playCount, lastPlayed, altEmu, hidden) }
                                }
                                "alternativeEmulator" -> inAlt = false
                            }
                        }
                        ev = p.next()
                    }
                }
            } catch (_: Exception) {
                // A malformed gamelist shouldn't break scanning; use whatever was read.
            }
            return Gamelist(map, alt)
        }

        fun normalizeRel(p: String): String = p.removePrefix("./").lowercase()
    }
}
