package io.github.iveldagorval.janus.data

import android.content.Context
import android.os.Environment
import android.os.storage.StorageManager
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** Tiny JSON file store. Writes go to a temp file first so a crash never leaves a half-written file. */
class Store(val dir: File) {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        coerceInputValues = true
    }

    inline fun <reified T> read(name: String): T? = try {
        val f = File(dir, name)
        if (f.isFile) json.decodeFromString<T>(f.readText()) else null
    } catch (e: Exception) {
        null
    }

    inline fun <reified T> write(name: String, value: T) {
        val target = File(dir, name)
        val tmp = File(dir, "$name.tmp")
        tmp.writeText(json.encodeToString(value))
        if (!tmp.renameTo(target)) {
            target.delete()
            tmp.renameTo(target)
        }
    }
}

/** Internal storage plus any SD cards / USB drives that are mounted. */
fun storageVolumes(ctx: Context): List<File> {
    val sm = ctx.getSystemService(StorageManager::class.java)
    val dirs = sm?.storageVolumes?.mapNotNull { it.directory }.orEmpty()
    return (listOf(Environment.getExternalStorageDirectory()) + dirs).distinctBy { it.path }
}
