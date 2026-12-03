package io.github.iveldagorval.janus.ra

import io.github.iveldagorval.janus.data.Game
import kotlinx.serialization.Serializable
import java.io.File

/** Saved in no-backup storage so the Web API key never goes to cloud backups. */
@Serializable
data class RaAccount(val user: String, val key: String, val points: Int = 0)

/** Everything fetched from RetroAchievements, plus how library games map onto it. */
@Serializable
data class RaCache(
    val user: String = "",
    val progress: Map<Int, RaApi.Completion> = emptyMap(),
    val progressAt: Long = 0,
    /** Console ID -> games with achievements on that console. */
    val lists: Map<Int, List<RaApi.ListedGame>> = emptyMap(),
    val listsAt: Map<Int, Long> = emptyMap(),
    /** ROM path -> hash, so unchanged files aren't hashed again. */
    val hashes: Map<String, HashEntry> = emptyMap(),
    /** Library game id -> RetroAchievements game id. */
    val matches: Map<String, Int> = emptyMap(),
)

/** What a library game shows: its achievement set and the user's progress in it. */
data class RaInfo(
    val gameId: Int,
    val total: Int,
    val unlocked: Int,
    val unlockedHardcore: Int,
    /** "beaten-softcore", "beaten-hardcore", "completed" or "mastered". */
    val award: String?,
) {
    val beaten get() = award != null
    val mastered get() = award == "mastered" || award == "completed"
    val awardLabel: String? get() = when (award) {
        "mastered" -> "Mastered"
        "completed" -> "Completed"
        "beaten-hardcore" -> "Beaten (hardcore)"
        "beaten-softcore" -> "Beaten"
        else -> null
    }
}

object RaSync {
    private const val LIST_TTL = 7L * 24 * 60 * 60 * 1000

    /**
     * Refreshes progress (and stale per-console game lists) when [fetch] is true, then re-matches
     * the library. Matching alone works offline from the cache.
     */
    fun run(
        account: RaAccount,
        old: RaCache,
        games: List<Game>,
        fetch: Boolean,
        progress: (String) -> Unit,
    ): RaCache {
        var cache = if (old.user.equals(account.user, true)) old else RaCache(user = account.user)
        val consoles = games.mapNotNull { RaConsoles.forSystem(it.system) }.toSet()
        if (fetch) {
            val api = RaApi(account.user, account.key)
            progress("Your progress")
            val prog = api.completionProgress().associateBy { it.gameId }
            cache = cache.copy(progress = prog, progressAt = System.currentTimeMillis())
            val now = System.currentTimeMillis()
            val lists = cache.lists.toMutableMap()
            val listsAt = cache.listsAt.toMutableMap()
            consoles.filter { now - (listsAt[it] ?: 0) > LIST_TTL }.forEachIndexed { i, c ->
                progress("Achievement sets (${i + 1})")
                lists[c] = api.gameList(c)
                listsAt[c] = now
            }
            cache = cache.copy(lists = lists, listsAt = listsAt)
        }
        progress("Matching games")
        return match(cache, games)
    }

    private fun match(cache: RaCache, games: List<Game>): RaCache {
        val hashes = HashMap<String, HashEntry>()
        val matches = HashMap<String, Int>()
        val byHash = HashMap<Int, Map<String, Int>>()
        val byTitle = HashMap<Int, Map<String, Int>>()
        for ((console, list) in cache.lists) {
            byHash[console] = list.flatMap { g -> g.hashes.map { it.lowercase() to g.id } }.toMap()
            byTitle[console] = buildMap { list.forEach { g -> RaMatcher.keys(g.title).forEach { k -> putIfAbsent(k, g.id) } } }
        }
        // Progress entries also carry titles, which helps when a game list hasn't been fetched yet.
        val progressTitles = cache.progress.values.groupBy { it.consoleId }

        for (g in games) {
            val console = RaConsoles.forSystem(g.system) ?: continue
            val f = File(g.path)
            val known = cache.hashes[g.path]
            val entry = if (known != null && known.size == f.length() && known.modified == f.lastModified()) known
            else HashEntry(f.length(), f.lastModified(), RaHash.hash(f, console))
            hashes[g.path] = entry

            val id = entry.md5?.let { byHash[console]?.get(it) }
                ?: RaMatcher.gameKeys(g).firstNotNullOfOrNull { k -> byTitle[console]?.get(k) }
                ?: progressTitles[console]?.firstOrNull { p -> RaMatcher.keys(p.title).any { it in RaMatcher.gameKeys(g) } }?.gameId
            if (id != null) matches[g.id] = id
        }
        return cache.copy(hashes = hashes, matches = matches)
    }

    fun infos(cache: RaCache): Map<String, RaInfo> {
        val listed = cache.lists.values.flatten().associateBy { it.id }
        return cache.matches.mapValues { (_, id) ->
            val p = cache.progress[id]
            RaInfo(
                gameId = id,
                total = p?.maxPossible?.takeIf { it > 0 } ?: listed[id]?.numAchievements ?: 0,
                unlocked = p?.numAwarded ?: 0,
                unlockedHardcore = p?.numAwardedHardcore ?: 0,
                award = p?.highestAwardKind,
            )
        }
    }
}
