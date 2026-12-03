package io.github.iveldagorval.janus.esde

import android.content.Context
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream

/** One way of launching a system's games, e.g. "Snes9x - Current" via RetroArch. */
data class CommandDef(val label: String, val template: String) {
    val emulatorKey: String? = Regex("%EMULATOR_([^%]+)%").find(template)?.groupValues?.get(1)
    val isPlaceholder: Boolean = template.trim().startsWith("PLACEHOLDER")
    val isAndroidApp: Boolean = template.contains("%ANDROIDAPP%")
}

data class SystemDef(
    val name: String,
    val fullName: String,
    val path: String,
    val extensions: Set<String>,
    val commands: List<CommandDef>,
)

/**
 * System and emulator definitions in ES-DE's format. Janus bundles ES-DE's Android
 * configuration (MIT licensed) and layers the user's ES-DE custom_systems files on top,
 * so any device set up for ES-DE works the same way here.
 */
class EsdeConfig(
    val systems: LinkedHashMap<String, SystemDef>,
    /** Emulator key -> ordered list of "package/activity" entries. */
    val findRules: Map<String, List<String>>,
) {
    companion object {
        fun load(ctx: Context, esdeDir: File?): EsdeConfig {
            val systems = LinkedHashMap<String, SystemDef>()
            ctx.assets.open("esde/es_systems.xml").use { s -> parseSystems(s).forEach { systems[it.name] = it } }
            val rules = HashMap<String, List<String>>()
            ctx.assets.open("esde/es_find_rules.xml").use { rules.putAll(parseRules(it)) }

            if (esdeDir != null) {
                val customSystems = File(esdeDir, "custom_systems/es_systems.xml")
                if (customSystems.isFile) runCatching {
                    customSystems.inputStream().use { s -> parseSystems(s).forEach { systems[it.name] = it } }
                }
                val customRules = File(esdeDir, "custom_systems/es_find_rules.xml")
                if (customRules.isFile) runCatching {
                    customRules.inputStream().use { rules.putAll(parseRules(it)) }
                }
            }
            return EsdeConfig(systems, rules)
        }

        private fun parser(input: InputStream): XmlPullParser =
            Xml.newPullParser().apply {
                setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                setInput(input, null)
            }

        fun parseSystems(input: InputStream): List<SystemDef> {
            val p = parser(input)
            val out = ArrayList<SystemDef>()
            var inSystem = false
            var name = ""
            var full = ""
            var path = ""
            var ext = ""
            val cmds = ArrayList<CommandDef>()
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) {
                    when (p.name) {
                        "system" -> {
                            inSystem = true; name = ""; full = ""; path = ""; ext = ""; cmds.clear()
                        }
                        "name" -> if (inSystem) name = p.nextText().trim()
                        "fullname" -> if (inSystem) full = p.nextText().trim()
                        "path" -> if (inSystem) path = p.nextText().trim()
                        "extension" -> if (inSystem) ext = p.nextText()
                        "command" -> if (inSystem) {
                            val label = p.getAttributeValue(null, "label")
                            cmds += CommandDef(label ?: "Default", p.nextText().trim())
                        }
                    }
                } else if (ev == XmlPullParser.END_TAG && p.name == "system") {
                    inSystem = false
                    if (name.isNotEmpty()) {
                        val exts = ext.split(Regex("\\s+")).filter { it.isNotBlank() }
                            .map { it.removePrefix(".").lowercase() }.toSet()
                        out += SystemDef(name, full.ifEmpty { name }, path, exts, cmds.toList())
                    }
                }
                ev = p.next()
            }
            return out
        }

        fun parseRules(input: InputStream): Map<String, List<String>> {
            val p = parser(input)
            val out = HashMap<String, List<String>>()
            var emulator: String? = null
            var inAndroidRule = false
            val entries = ArrayList<String>()
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) {
                    when (p.name) {
                        "emulator" -> {
                            emulator = p.getAttributeValue(null, "name"); entries.clear()
                        }
                        "rule" -> inAndroidRule = p.getAttributeValue(null, "type") == "androidpackage"
                        "entry" -> if (inAndroidRule) entries += p.nextText().trim()
                    }
                } else if (ev == XmlPullParser.END_TAG) {
                    when (p.name) {
                        "rule" -> inAndroidRule = false
                        "emulator" -> {
                            emulator?.let { out[it] = entries.filter { e -> e.isNotEmpty() } }
                            emulator = null
                        }
                    }
                }
                ev = p.next()
            }
            return out
        }
    }
}
