package io.github.iveldagorval.janus.launch

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.content.FileProvider
import io.github.iveldagorval.janus.BuildConfig
import io.github.iveldagorval.janus.data.Game
import io.github.iveldagorval.janus.data.NATIVE_SYSTEM
import io.github.iveldagorval.janus.esde.CommandDef
import io.github.iveldagorval.janus.esde.EsdeConfig
import io.github.iveldagorval.janus.esde.SystemDef
import java.io.File

class LaunchException(message: String) : Exception(message)

/**
 * Launches games using ES-DE's Android launch-command syntax
 * (%EMULATOR_X% %ACTION%=... %DATA%=%ROMSAF% %EXTRA_key%=value ...).
 */
class Launcher(private val ctx: Context, private val config: EsdeConfig) {
    private val pm = ctx.packageManager
    private val installed = HashMap<String, Boolean>()

    fun clearCache() = synchronized(installed) { installed.clear() }

    fun isInstalled(pkg: String): Boolean = synchronized(installed) {
        installed.getOrPut(pkg) { runCatching { pm.getPackageInfo(pkg, 0); true }.getOrDefault(false) }
    }

    /** First installed package/activity for an emulator key, e.g. RETROARCH -> (com.retroarch.aarch64, ...). */
    fun resolveEmulator(key: String): Pair<String, String?>? =
        config.findRules[key]?.firstNotNullOfOrNull { entry ->
            val pkg = entry.substringBefore('/')
            if (isInstalled(pkg)) pkg to entry.substringAfter('/', "").ifEmpty { null } else null
        }

    fun isAvailable(cmd: CommandDef): Boolean = when {
        cmd.isPlaceholder -> false
        cmd.isAndroidApp -> true
        else -> cmd.emulatorKey?.let { resolveEmulator(it) != null } ?: false
    }

    /** The command Janus will use: the preferred one if its emulator is installed, else the first installed. */
    fun choose(sys: SystemDef, vararg preferred: String?): CommandDef? {
        for (p in preferred) {
            if (p == null) continue
            sys.commands.firstOrNull { it.label == p && isAvailable(it) }?.let { return it }
        }
        return sys.commands.firstOrNull(::isAvailable)
    }

    fun launch(context: Context, game: Game, cmd: CommandDef?, romRoot: File?) {
        val intent = if (game.system == NATIVE_SYSTEM) {
            appIntent(game.path)
        } else {
            buildIntent(game, cmd ?: throw LaunchException("No installed emulator for this system"), romRoot)
        }
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (BuildConfig.DEBUG) {
            val extras = intent.extras?.keySet()?.joinToString { k ->
                @Suppress("DEPRECATION")
                val v = intent.extras?.get(k)
                "$k=${if (v is Array<*>) v.joinToString(",") else v}"
            }
            Log.d("Janus", "Launch ${intent.component} action=${intent.action} data=${intent.data} flags=0x${Integer.toHexString(intent.flags)} extras=[$extras]")
        }
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            throw LaunchException("Couldn't open ${intent.component?.packageName ?: "the emulator"}")
        } catch (e: SecurityException) {
            throw LaunchException("The emulator refused the launch request")
        }
    }

    private fun appIntent(spec: String): Intent {
        val pkg = spec.substringBefore('/').trim()
        val act = spec.substringAfter('/', "").trim()
        if (act.isNotEmpty()) {
            return Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(ComponentName(pkg, if (act.startsWith(".")) pkg + act else act))
        }
        return pm.getLaunchIntentForPackage(pkg)
            ?: pm.getLeanbackLaunchIntentForPackage(pkg)
            ?: throw LaunchException("$pkg isn't installed")
    }

    fun buildIntent(game: Game, cmd: CommandDef, romRoot: File?): Intent {
        val rom = File(game.path)
        val tokens = tokenize(cmd.template)
        var intent = Intent()
        var pkg = ""
        var data: String? = null
        var mime: String? = null
        var usesProvider = false

        tokens.firstOrNull { it.startsWith("%EMULATOR_") }?.let { t ->
            val key = t.removePrefix("%EMULATOR_").removeSuffix("%")
            val (p, act) = resolveEmulator(key) ?: throw LaunchException("Emulator not installed")
            pkg = p
            if (act != null) {
                intent.component = ComponentName(p, if (act.startsWith(".")) p + act else act)
            } else {
                intent.component = pm.getLaunchIntentForPackage(p)?.component
                    ?: throw LaunchException("Couldn't find how to open $p")
            }
        }

        val x = Expander(rom, romRoot, { pkg }, { usesProvider = true; providerUri(rom) }, { safUri(rom, romRoot) })

        for (t in tokens) {
            when (t) {
                "%ACTIVITY_CLEAR_TASK%" -> intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                "%ACTIVITY_CLEAR_TOP%" -> intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                "%ACTIVITY_NO_HISTORY%" -> intent.addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY)
            }
            if (!t.startsWith("%")) continue
            val sep = t.indexOf("%=")
            if (sep < 0) continue
            val key = t.substring(1, sep)
            val raw = t.substring(sep + 2)
            when {
                key == "ACTION" -> intent.action = x.expand(raw)
                key == "CATEGORY" -> intent.addCategory(x.expand(raw))
                key == "MIMETYPE" -> mime = x.expand(raw)
                key == "DATA" -> data = x.expand(raw)
                key == "ANDROIDAPP" -> {
                    intent = appIntent(x.expand(raw))
                    return intent
                }
                key.startsWith("EXTRAARRAY_") -> intent.putExtra(
                    key.removePrefix("EXTRAARRAY_"),
                    x.expand(raw).split(Regex("""(?<!\\),""")).map { it.replace("\\,", ",") }.toTypedArray(),
                )
                key.startsWith("EXTRABOOL_") -> intent.putExtra(
                    key.removePrefix("EXTRABOOL_"),
                    x.expand(raw).lowercase().let { it == "true" || it == "1" },
                )
                key.startsWith("EXTRAINTEGER_") -> x.expand(raw).trim().toIntOrNull()?.let {
                    intent.putExtra(key.removePrefix("EXTRAINTEGER_"), it)
                }
                key.startsWith("EXTRA_") -> intent.putExtra(key.removePrefix("EXTRA_"), collapseSlashes(x.expand(raw)))
            }
        }

        data?.let { d ->
            val uri = Uri.parse(d)
            if (mime != null) intent.setDataAndType(uri, mime) else intent.data = uri
        }
        if (usesProvider) {
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        return intent
    }

    private fun providerUri(file: File): String =
        FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file).toString()

    /**
     * Storage Access Framework document URI. The tree is the game's system folder (ROMs/gc),
     * which is the folder emulators such as Dolphin and DuckStation are granted access to.
     */
    private fun safUri(file: File, romRoot: File?): String {
        val auth = "com.android.externalstorage.documents"
        val treeDir = romRoot?.let { root ->
            val rel = file.absolutePath.removePrefix(root.absolutePath).trimStart('/')
            rel.substringBefore('/').takeIf { it.isNotEmpty() && it != rel }?.let { File(root, it) }
        } ?: file.parentFile ?: file
        val tree = DocumentsContract.buildTreeDocumentUri(auth, docId(treeDir))
        return DocumentsContract.buildDocumentUriUsingTree(tree, docId(file)).toString()
    }

    private fun docId(f: File): String {
        val p = f.absolutePath
        Regex("^/storage/emulated/\\d+/?(.*)$").find(p)?.let { return "primary:" + it.groupValues[1] }
        Regex("^/storage/([^/]+)/?(.*)$").find(p)?.let { return it.groupValues[1] + ":" + it.groupValues[2] }
        return "primary:" + p.trimStart('/')
    }

    private fun collapseSlashes(v: String) = v.replace(Regex("(?<![:/])/{2,}"), "/")

    private class Expander(
        val rom: File,
        val romRoot: File?,
        val pkg: () -> String,
        val provider: () -> String,
        val saf: () -> String,
    ) {
        private val userId = Process.myUserHandle().hashCode()

        fun expand(value: String): String {
            val v = value.trim().removeSurrounding("\"")
            if (v == "%FILEINJECT%") return inject(rom.path)
            val inj = v.indexOf("%INJECT%=")
            if (inj == 0) return inject(expand(v.removePrefix("%INJECT%=")))
            if (inj > 0) return expand(v.substring(0, inj)) + expand(v.substring(inj))

            var out = v
            if ("%ROMPROVIDER%" in out) out = out.replace("%ROMPROVIDER%", provider())
            if ("%ROMSAF%" in out) out = out.replace("%ROMSAF%", saf())
            val rootPath = romRoot?.path ?: rom.parent.orEmpty()
            return out
                .replace("%ROMRAWWIN%", rom.path.replace('/', '\\'))
                .replace("%ROMRAW%", rom.path)
                .replace("%ROMPATHRAW%", rootPath)
                .replace("%ROMPATH%", rootPath)
                .replace("%GAMEDIRRAW%", rom.parent.orEmpty())
                .replace("%ROM%", rom.path)
                .replace("%BASENAME%", rom.name.substringBeforeLast('.'))
                .replace("%ANDROIDPACKAGE%", pkg())
                .replace("%INTERNALDATA%", "/data/user/$userId")
                .replace("%EXTERNALDATA%", "/storage/emulated/$userId")
        }

        /** Reads a small text file's contents (ES-DE's %INJECT%), relative paths resolve next to the game. */
        private fun inject(path: String): String {
            var f = File(path)
            if (!f.isAbsolute) f = File(if (rom.isDirectory) rom else rom.parentFile, path)
            if (f.isDirectory) f = File(f, f.name)
            if (!f.isFile || f.length() > 4096) return ""
            return runCatching { f.readText().trim() }.getOrDefault("")
        }
    }

    companion object {
        fun tokenize(s: String): List<String> {
            val out = ArrayList<String>()
            val sb = StringBuilder()
            var quoted = false
            for (c in s) {
                when {
                    c == '"' -> { quoted = !quoted; sb.append(c) }
                    c.isWhitespace() && !quoted -> if (sb.isNotEmpty()) { out += sb.toString(); sb.clear() }
                    else -> sb.append(c)
                }
            }
            if (sb.isNotEmpty()) out += sb.toString()
            return out
        }
    }
}
