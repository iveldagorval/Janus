package io.github.iveldagorval.janus

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.iveldagorval.janus.data.Game
import io.github.iveldagorval.janus.data.GameState
import io.github.iveldagorval.janus.data.JourneyEvent
import io.github.iveldagorval.janus.data.JourneyStatus
import io.github.iveldagorval.janus.data.Library
import io.github.iveldagorval.janus.data.NATIVE_SYSTEM
import io.github.iveldagorval.janus.data.Outcome
import io.github.iveldagorval.janus.data.RUN_REROLLS
import io.github.iveldagorval.janus.data.RollRecord
import io.github.iveldagorval.janus.data.RunState
import io.github.iveldagorval.janus.data.Settings
import io.github.iveldagorval.janus.data.Store
import io.github.iveldagorval.janus.data.UserData
import io.github.iveldagorval.janus.data.storageVolumes
import io.github.iveldagorval.janus.esde.CommandDef
import io.github.iveldagorval.janus.esde.Esde
import io.github.iveldagorval.janus.esde.EsdeConfig
import io.github.iveldagorval.janus.launch.LaunchException
import io.github.iveldagorval.janus.launch.Launcher
import io.github.iveldagorval.janus.scan.Scanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.iveldagorval.janus.journey.Journey
import io.github.iveldagorval.janus.ra.RaAccount
import io.github.iveldagorval.janus.ra.RaApi
import io.github.iveldagorval.janus.ra.RaAuthException
import io.github.iveldagorval.janus.ra.RaCache
import io.github.iveldagorval.janus.ra.RaInfo
import io.github.iveldagorval.janus.ra.RaSync
import io.github.iveldagorval.janus.journey.JourneyStats
import io.github.iveldagorval.janus.journey.Milestone
import java.io.File
import java.util.Calendar

/** A game plus everything derived from the user's choices. */
data class Entry(
    val game: Game,
    val state: GameState,
    val played: Boolean,
    val autoPlayed: Boolean,
    val included: Boolean,
    val launchable: Boolean,
    /** Journey status: what the user set, or Tried/Unplayed from played detection. */
    val status: JourneyStatus,
    /** RetroAchievements set and progress, when connected and matched. */
    val ra: RaInfo? = null,
)

/** RetroAchievements sync state for the UI. [label] is non-null while syncing. */
data class RaUi(val label: String? = null, val error: String? = null)

data class RollUi(
    val currentId: String? = null,
    val rolling: Boolean = false,
    val tickerTitle: String = "",
    val tickerSystem: String = "",
    val reason: String = "",
)

/** Roguelike shuffle animation: placeholder entries cycling in each card slot. */
data class DrawUi(val shuffling: Boolean = false, val ticker: List<Entry> = emptyList())

data class ScanUi(val label: String, val fraction: Float)

data class Stats(
    val loaded: Boolean = false,
    val total: Int = 0,
    val played: Int = 0,
    val pool: Int = 0,
    val poolBySystem: Map<String, Int> = emptyMap(),
)

/** One line of the post-scan overview. [emulator] is null when nothing installed can launch the system. */
data class SystemSummary(val id: String, val name: String, val games: Int, val played: Int, val inPool: Int, val emulator: String?)

data class AppChoice(val pkg: String, val label: String, val isGame: Boolean)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx: Application = app
    private val store = Store(app.filesDir)
    private val privateStore = Store(app.noBackupFilesDir)

    val settings = MutableStateFlow(store.read<Settings>("settings.json") ?: Settings())
    val library = MutableStateFlow(Library())
    val user = MutableStateFlow(UserData())
    private val loaded = MutableStateFlow(false)
    val config = MutableStateFlow<EsdeConfig?>(null)
    val plans = MutableStateFlow<Map<String, CommandDef?>>(emptyMap())
    val roll = MutableStateFlow(RollUi())
    val drawUi = MutableStateFlow(DrawUi())
    val scan = MutableStateFlow<ScanUi?>(null)
    val events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val esdeFound = MutableStateFlow<String?>(null)

    private var launcher: Launcher? = null
    private var scanJob: Job? = null
    private var saveJob: Job? = null
    private val recent = ArrayDeque<String>()
    private var lastSystem: String? = null

    val raAccount = MutableStateFlow(privateStore.read<RaAccount>("ra_account.json"))
    val raCache = MutableStateFlow(RaCache())
    val raUi = MutableStateFlow(RaUi())
    private var raJob: Job? = null
    private val raInfos: StateFlow<Map<String, RaInfo>> = combine(raCache, raAccount) { c, a ->
        if (a == null) emptyMap() else RaSync.infos(c)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val entries: StateFlow<List<Entry>> = combine(library, user, settings, plans, raInfos) { l, u, s, p, ra ->
        buildEntries(l, u, s, p, ra)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val byId: StateFlow<Map<String, Entry>> = entries.map { list -> list.associateBy { it.game.id } }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val stats: StateFlow<Stats> = combine(entries, loaded, settings) { list, isLoaded, s ->
        val now = System.currentTimeMillis()
        val pool = list.filter { eligible(it, s, now) }
        Stats(
            loaded = isLoaded,
            total = list.size,
            played = list.count { it.played },
            pool = pool.size,
            poolBySystem = list.filter { eligible(it, s.copy(rollSystems = emptySet()), now) }
                .groupingBy { it.game.system }.eachCount(),
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, Stats())

    val overview: StateFlow<List<SystemSummary>> = combine(entries, plans) { list, p ->
        list.groupBy { it.game.system }.map { (sys, es) ->
            SystemSummary(
                id = sys,
                name = systemName(sys),
                games = es.size,
                played = es.count { it.played },
                inPool = es.count { it.included },
                emulator = if (sys == NATIVE_SYSTEM) "Android" else p[sys]?.label?.removeSuffix(" (Standalone)"),
            )
        }.sortedWith(compareBy<SystemSummary> { it.emulator == null }.thenBy { it.name.lowercase() })
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val journeyStats: StateFlow<JourneyStats> = entries.map { Journey.stats(it, ::systemName) }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, JourneyStats())

    val milestones: StateFlow<List<Milestone>> = combine(entries, user, raCache, raAccount) { list, u, c, a -> Journey.milestones(list, u, ::systemName, if (a == null) null else c) }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val systemNames: StateFlow<Map<String, String>> = library.map { l ->
        l.systems.associate { it.id to it.name }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    init {
        watchMilestones()
        viewModelScope.launch {
            val (lib, ud) = withContext(Dispatchers.IO) {
                (store.read<Library>("library.json") ?: Library()) to (store.read<UserData>("user.json") ?: UserData())
            }
            library.value = lib
            user.value = ud
            if (raAccount.value != null) raCache.value = withContext(Dispatchers.IO) { store.read<RaCache>("ra.json") ?: RaCache() }
            reloadConfig()
            loaded.value = true
            if (settings.value.onboarded && hasStorageAccess()) rescan(silent = true)
            // Refresh achievements at most hourly on start.
            if (raAccount.value != null && System.currentTimeMillis() - raCache.value.progressAt > 60 * 60_000) syncRa(quiet = true)
        }
    }

    // ---------------------------------------------------------------- environment

    fun hasStorageAccess(): Boolean = Environment.isExternalStorageManager()

    fun volumes(): List<File> = storageVolumes(ctx)

    private fun esdeDir(): File? =
        settings.value.esdeDir?.let(::File)?.takeIf { it.isDirectory } ?: Esde.detect(volumes())

    private suspend fun reloadConfig() {
        val dir = withContext(Dispatchers.IO) { if (hasStorageAccess()) esdeDir() else null }
        esdeFound.value = dir?.path
        val cfg = withContext(Dispatchers.IO) { EsdeConfig.load(ctx, dir) }
        config.value = cfg
        launcher = Launcher(ctx, cfg)
        refreshPlans()
    }

    private suspend fun refreshPlans() {
        val cfg = config.value ?: return
        val l = launcher ?: return
        val lib = library.value
        val s = settings.value
        plans.value = withContext(Dispatchers.IO) {
            lib.systems.filter { it.id != NATIVE_SYSTEM }.associate { info ->
                val sys = cfg.systems[info.id]
                info.id to sys?.let { l.choose(it, s.emulatorChoice[info.id], lib.esdeEmulators[info.id]) }
            }
        }
    }

    fun onResume() {
        viewModelScope.launch {
            launcher?.clearCache()
            if (esdeFound.value == null && hasStorageAccess()) reloadConfig() else refreshPlans()
        }
    }

    /** Folders that look like a ROM library: ES-DE's setting first, then common names on each drive. */
    fun suggestRomRoots(): List<File> {
        val out = ArrayList<File>()
        esdeDir()?.let { Esde(it).romDirectory() }?.let { out += it }
        for (v in volumes()) for (n in listOf("ROMs", "Roms", "roms", "Games", "Emulation/roms")) out += File(v, n)
        return out.filter { it.isDirectory }.distinctBy { it.path.lowercase() }
    }

    fun systemFolderCount(dir: File): Int {
        val cfg = config.value ?: return 0
        val names = dir.list()?.map { it.lowercase() }?.toSet() ?: return 0
        return cfg.systems.keys.count { it in names && (File(dir, it).list()?.isNotEmpty() == true) }
    }

    // ---------------------------------------------------------------- entries & pool

    private fun buildEntries(l: Library, u: UserData, s: Settings, p: Map<String, CommandDef?>, ra: Map<String, RaInfo>): List<Entry> =
        l.games.map { g ->
            val st = u.states[g.id] ?: GameState()
            val r = ra[g.id]
            val auto = g.hasSave || g.esdePlayCount > 0 || g.esdeLastPlayed != null || st.launches > 0 || (r?.unlocked ?: 0) > 0
            val played = when (st.status) {
                null -> st.manualPlayed ?: auto
                JourneyStatus.UNPLAYED -> false
                else -> true
            }
            val status = st.status ?: when {
                // A beaten or mastered award on RetroAchievements counts as beaten, unless the user says otherwise.
                r?.beaten == true && st.manualPlayed != false -> JourneyStatus.BEATEN
                played -> JourneyStatus.TRIED
                else -> JourneyStatus.UNPLAYED
            }
            val included = !st.never && g.system !in s.excludedSystems && (st.includeOverride ?: autoIncluded(played, s))
            Entry(g, st, played, auto, included, g.system == NATIVE_SYSTEM || p[g.system] != null, status, r)
        }

    fun autoIncluded(played: Boolean, s: Settings = settings.value) = !s.skipPlayed || !played

    private fun eligible(e: Entry, s: Settings, now: Long) =
        e.included && e.state.snoozedUntil <= now &&
            (!s.onlyLaunchable || e.launchable) &&
            (s.rollSystems.isEmpty() || e.game.system in s.rollSystems)

    fun systemName(id: String): String = systemNames.value[id]
        ?: config.value?.systems?.get(id)?.fullName
        ?: if (id == NATIVE_SYSTEM) "Android" else id

    fun emulatorLabel(e: Entry): String? = when {
        e.game.system == NATIVE_SYSTEM -> "Android app"
        else -> commandFor(e.game)?.label
    }

    private fun commandFor(g: Game): CommandDef? {
        val sys = config.value?.systems?.get(g.system) ?: return null
        val l = launcher ?: return null
        return g.altEmulator?.let { alt -> sys.commands.firstOrNull { it.label == alt && l.isAvailable(it) } }
            ?: plans.value[g.system]
    }

    // ---------------------------------------------------------------- rolling

    fun roll() {
        if (roll.value.rolling) return
        viewModelScope.launch {
            val s = settings.value
            val now = System.currentTimeMillis()
            val pool = withContext(Dispatchers.Default) { entries.value.filter { eligible(it, s, now) } }
            if (pool.isEmpty()) {
                roll.value = RollUi()
                return@launch
            }
            val bySystem = pool.groupBy { it.game.system }
            val pick = pickFrom(bySystem)
            val steps = 12
            for (i in 0 until steps) {
                val t = pool.random()
                roll.value = roll.value.copy(rolling = true, tickerTitle = t.game.title, tickerSystem = t.game.system)
                delay(28L + (i * i * 1.1).toLong())
            }
            roll.value = RollUi(currentId = pick.game.id, reason = reasonFor(pick, bySystem, pool.size))
            recent.addLast(pick.game.id)
            while (recent.size > 40) recent.removeFirst()
            lastSystem = pick.game.system
            record(pick.game, Outcome.OFFERED)
        }
    }

    /** System-balanced: pick a system at random, then a game within it. */
    private fun pickFrom(bySystem: Map<String, List<Entry>>): Entry {
        val current = roll.value.currentId
        var systems = bySystem.keys.toList()
        if (systems.size > 2) systems = systems.filter { it != lastSystem }
        val withChoices = systems.filter { s -> bySystem.getValue(s).any { it.game.id != current } }
        val sys = withChoices.ifEmpty { systems }.random()
        val candidates = bySystem.getValue(sys)
        val fresh = candidates.filter { it.game.id !in recent && it.game.id != current }
        return fresh.ifEmpty { candidates.filter { it.game.id != current }.ifEmpty { candidates } }.random()
    }

    private fun reasonFor(e: Entry, bySystem: Map<String, List<Entry>>, poolSize: Int): String {
        val name = systemName(e.game.system)
        val inSystem = bySystem[e.game.system].orEmpty()
        return if (!e.played) {
            val unplayed = inSystem.count { !it.played }
            "One of $unplayed unplayed $name ${if (unplayed == 1) "game" else "games"} · ${"%,d".format(poolSize)} in your pool"
        } else {
            "You've played this before · ${"%,d".format(poolSize)} in your pool"
        }
    }

    fun reroll() {
        if (roll.value.rolling) return
        roll.value.currentId?.let { resolve(it, Outcome.REROLLED, onlyIfOffered = true) }
        roll()
    }

    fun snoozeCurrent() {
        val id = roll.value.currentId ?: return
        val cal = Calendar.getInstance().apply {
            if (get(Calendar.HOUR_OF_DAY) >= 5) add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 5); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
        }
        updateState(id) { it.copy(snoozedUntil = cal.timeInMillis) }
        resolve(id, Outcome.SNOOZED)
        roll()
    }

    fun neverCurrent() {
        val id = roll.value.currentId ?: return
        updateState(id) { it.copy(never = true) }
        resolve(id, Outcome.NEVER)
        roll()
    }

    fun playCurrent(context: Context) {
        if (roll.value.rolling) return
        roll.value.currentId?.let { play(context, it) }
    }

    fun play(context: Context, id: String): Boolean {
        val e = byId.value[id] ?: return false
        val l = launcher ?: return false
        val romRoot = settings.value.romRoots.firstOrNull { e.game.path.startsWith(it) }?.let(::File)
        try {
            l.launch(context, e.game, commandFor(e.game), romRoot)
            updateState(id) { it.copy(launches = it.launches + 1, lastLaunched = System.currentTimeMillis()) }
            resolve(id, Outcome.PLAYED)
            return true
        } catch (ex: LaunchException) {
            val why = if (e.launchable) ex.message ?: "Couldn't launch" else
                "No installed emulator for ${systemName(e.game.system)}. Pick one in Settings › Emulators."
            events.tryEmit(why)
        } catch (ex: Exception) {
            events.tryEmit("Couldn't launch: ${ex.message ?: ex.javaClass.simpleName}")
        }
        return false
    }

    // ---------------------------------------------------------------- roguelike runs

    private fun updateRun(f: (RunState) -> RunState) {
        user.update { it.copy(run = f(it.run)) }
        saveUserSoon()
    }

    /** Days counted from 5am to 5am, so a late-night session belongs to the day it started. */
    private fun today(): Int {
        val c = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, -5) }
        return c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR)
    }

    /** Makes sure there's a valid three-game draw, and refills rerolls once a day. */
    fun ensureDraw() {
        if (drawUi.value.shuffling) return
        val run = user.value.run
        val day = today()
        if (run.refillDay != day) updateRun { it.copy(rerolls = RUN_REROLLS, refillDay = day) }
        val s = settings.value
        val now = System.currentTimeMillis()
        val ids = byId.value
        val valid = run.draw.isNotEmpty() &&
            run.draw.all { id -> ids[id]?.let { eligible(it, s, now) } == true } &&
            // A short draw (tiny pool) is redrawn once the pool can fill all three slots.
            (run.draw.size >= 3 || run.draw.size >= stats.value.pool)
        if (!valid) newDraw(exclude = emptySet(), animate = run.draw.isEmpty())
    }

    /** Three games from three different systems where the pool allows it. */
    private fun drawThree(pool: List<Entry>, exclude: Set<String>): List<Entry> {
        val avoid = exclude + recent
        val bySystem = pool.groupBy { it.game.system }
        val out = ArrayList<Entry>(3)
        for (sys in bySystem.keys.shuffled()) {
            if (out.size == 3) break
            val games = bySystem.getValue(sys)
            out += games.filter { it.game.id !in avoid }.ifEmpty { games.filter { it.game.id !in exclude } }.randomOrNull() ?: continue
        }
        if (out.size < 3) {
            val rest = pool.filter { e -> e.game.id !in exclude && out.none { it.game.id == e.game.id } }.shuffled()
            out += rest.take(3 - out.size)
        }
        if (out.size < 3) out += pool.filter { e -> out.none { it.game.id == e.game.id } }.shuffled().take(3 - out.size)
        return out.shuffled()
    }

    private fun newDraw(exclude: Set<String>, animate: Boolean = true, after: (RunState) -> RunState = { it }) {
        viewModelScope.launch {
            val s = settings.value
            val now = System.currentTimeMillis()
            val pool = withContext(Dispatchers.Default) { entries.value.filter { eligible(it, s, now) } }
            if (pool.isEmpty()) {
                updateRun { after(it).copy(draw = emptyList()) }
                return@launch
            }
            val draw = drawThree(pool, exclude)
            if (animate) {
                for (i in 0 until 10) {
                    drawUi.value = DrawUi(true, List(draw.size) { pool.random() })
                    delay(40L + i * i * 2L)
                }
            }
            draw.forEach { recent.addLast(it.game.id) }
            while (recent.size > 40) recent.removeFirst()
            updateRun { after(it).copy(draw = draw.map { e -> e.game.id }) }
            drawUi.value = DrawUi()
        }
    }

    fun runReroll() {
        val run = user.value.run
        if (drawUi.value.shuffling) return
        if (run.rerolls <= 0) {
            events.tryEmit(if (run.streak > 0) "No rerolls left. Pick one, or end the run." else "No rerolls left. Pick one, or skip the draw.")
            return
        }
        newDraw(exclude = run.draw.toSet()) { it.copy(rerolls = it.rerolls - 1) }
    }

    /** Plays a card from the draw. A successful launch extends the run and refills rerolls. */
    fun runPick(context: Context, id: String) {
        if (drawUi.value.shuffling || id !in user.value.run.draw) return
        if (!play(context, id)) return
        updateRun { r ->
            val streak = r.streak + 1
            r.copy(streak = streak, best = maxOf(r.best, streak), rerolls = RUN_REROLLS, picks = (r.picks + id).takeLast(50))
        }
        newDraw(exclude = setOf(id), animate = false)
    }

    /** Gives up on the current draw: the run ends and a fresh one starts. */
    fun endRun() {
        if (drawUi.value.shuffling) return
        val ended = user.value.run.streak
        newDraw(exclude = user.value.run.draw.toSet()) { it.copy(streak = 0, picks = emptyList()) }
        events.tryEmit(if (ended > 0) "Run over at $ended. A new run begins." else "New draw. Your run starts with your next pick.")
    }

    // ---------------------------------------------------------------- user state

    private fun updateState(id: String, f: (GameState) -> GameState) {
        user.update { u ->
            val next = f(u.states[id] ?: GameState())
            val states = if (next == GameState()) u.states - id else u.states + (id to next)
            u.copy(states = states)
        }
        saveUserSoon()
    }

    private fun record(g: Game, o: Outcome) {
        user.update { u ->
            u.copy(history = (listOf(RollRecord(g.id, g.title, g.system, System.currentTimeMillis(), o)) + u.history).take(500))
        }
        saveUserSoon()
    }

    /** Turns the latest "offered" record for a game into its outcome, or adds a new record. */
    private fun resolve(id: String, o: Outcome, onlyIfOffered: Boolean = false) {
        val idx = user.value.history.indexOfFirst { it.gameId == id }
        if (idx >= 0 && user.value.history[idx].outcome == Outcome.OFFERED) {
            user.update { u ->
                u.copy(history = u.history.toMutableList().also { it[idx] = it[idx].copy(outcome = o, at = System.currentTimeMillis()) })
            }
            saveUserSoon()
        } else if (!onlyIfOffered) {
            byId.value[id]?.game?.let { record(it, o) }
        }
    }

    fun setManualPlayed(id: String, v: Boolean?) = updateState(id) { it.copy(manualPlayed = v, status = null) }

    // ---------------------------------------------------------------- retroachievements

    /** Checks the username and Web API key against RetroAchievements, saves them, then syncs. */
    suspend fun connectRa(user: String, key: String): String? {
        val u = user.trim()
        val k = key.trim()
        if (u.isEmpty() || k.isEmpty()) return "Enter both your username and Web API key."
        return try {
            val profile = withContext(Dispatchers.IO) { RaApi(u, k).profile() }
            val account = RaAccount(profile.user.ifEmpty { u }, k, profile.totalPoints)
            withContext(Dispatchers.IO) { privateStore.write("ra_account.json", account) }
            raAccount.value = account
            raCache.value = RaCache()
            syncRa()
            null
        } catch (e: RaAuthException) {
            e.message
        } catch (e: Exception) {
            "Couldn't reach RetroAchievements. Check your connection and try again."
        }
    }

    fun disconnectRa() {
        raJob?.cancel()
        raAccount.value = null
        raCache.value = RaCache()
        raUi.value = RaUi()
        viewModelScope.launch(Dispatchers.IO) {
            File(ctx.noBackupFilesDir, "ra_account.json").delete()
            File(ctx.filesDir, "ra.json").delete()
        }
    }

    /** Downloads progress and achievement sets ([fetch]) and matches them to the library. */
    fun syncRa(fetch: Boolean = true, quiet: Boolean = false) {
        val account = raAccount.value ?: return
        if (raJob?.isActive == true) return
        raJob = viewModelScope.launch {
            raUi.value = RaUi(label = "Starting")
            try {
                val games = library.value.games
                val result = withContext(Dispatchers.IO) {
                    RaSync.run(account, raCache.value, games, fetch) { raUi.value = RaUi(label = it) }
                        .also { store.write("ra.json", it) }
                }
                raCache.value = result
                raUi.value = RaUi()
                if (fetch && !quiet) {
                    val matched = result.matches.size
                    events.tryEmit("RetroAchievements synced · $matched ${if (matched == 1) "game" else "games"} matched")
                }
            } catch (e: RaAuthException) {
                raUi.value = RaUi(error = "Your Web API key was rejected. Disconnect and connect again.")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                raUi.value = RaUi(error = "Sync failed: ${e.message ?: "no connection"}")
                if (!quiet) events.tryEmit("RetroAchievements sync failed. Check your connection.")
            }
        }
    }

    /** Full achievement list for one game, fetched when its details open. */
    suspend fun raGameProgress(raGameId: Int): RaApi.GameProgress? {
        val a = raAccount.value ?: return null
        return withContext(Dispatchers.IO) { runCatching { RaApi(a.user, a.key).gameProgress(raGameId) }.getOrNull() }
    }

    // ---------------------------------------------------------------- journey

    /** Picking the status the user already set clears it, going back to automatic. */
    fun setStatus(id: String, status: JourneyStatus) {
        val e = byId.value[id] ?: return
        if (e.state.status == status) {
            updateState(id) { it.copy(status = null) }
            dropRecentEvent(id, JourneyEvent.Kind.STATUS)
            return
        }
        updateState(id) { it.copy(status = status) }
        logEvent(JourneyEvent(System.currentTimeMillis(), JourneyEvent.Kind.STATUS, id, e.game.title, e.game.system, status = status))
    }

    /** Picking the current rating again clears it. */
    fun setRating(id: String, stars: Int) {
        val e = byId.value[id] ?: return
        val next = if (e.state.rating == stars) 0 else stars.coerceIn(0, 5)
        updateState(id) { it.copy(rating = next) }
        if (next == 0) dropRecentEvent(id, JourneyEvent.Kind.RATED)
        if (next > 0) logEvent(JourneyEvent(System.currentTimeMillis(), JourneyEvent.Kind.RATED, id, e.game.title, e.game.system, rating = next))
    }

    fun setNote(id: String, note: String) = updateState(id) { it.copy(note = note.take(500)) }

    /** Adds a timeline event. Quick successive changes to the same game collapse into one entry. */
    private fun logEvent(ev: JourneyEvent) {
        if (ev.gameId != null) dropRecentEvent(ev.gameId, ev.kind, ev.at)
        user.update { u -> u.copy(events = (listOf(ev) + u.events).take(1000)) }
        saveUserSoon()
    }

    /** Removes this game's events of [kind] from the last few minutes (undo or a quick change of mind). */
    private fun dropRecentEvent(gameId: String, kind: JourneyEvent.Kind, now: Long = System.currentTimeMillis()) {
        user.update { u ->
            u.copy(events = u.events.filterNot { it.gameId == gameId && it.kind == kind && now - it.at < 5 * 60_000 })
        }
        saveUserSoon()
    }

    /**
     * Records newly earned milestones while Journey Mode is on. Milestones already earned when the
     * mode is turned on (or when the app starts) are stored quietly so there's no flood of messages.
     */
    private fun watchMilestones() {
        viewModelScope.launch {
            var primed = false
            combine(milestones, settings, stats) { m, s, st -> Triple(m, s.journey, st.loaded) }.collect { (list, on, isLoaded) ->
                if (!on || !isLoaded || list.isEmpty()) { primed = false; return@collect }
                val have = user.value.milestones
                // Undone milestones (e.g. a status changed back) are forgotten so they can be earned again.
                val lost = list.filter { !it.earned && it.id in have }
                if (lost.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    val titles = lost.map { it.title }.toSet()
                    user.update { u ->
                        u.copy(
                            milestones = u.milestones - lost.map { it.id }.toSet(),
                            events = u.events.filterNot { it.kind == JourneyEvent.Kind.MILESTONE && it.milestone in titles && now - it.at < 5 * 60_000 },
                        )
                    }
                    saveUserSoon()
                }
                val fresh = list.filter { it.earned && it.id !in have }
                if (fresh.isEmpty()) { primed = true; return@collect }
                val now = System.currentTimeMillis()
                user.update { u -> u.copy(milestones = u.milestones + fresh.associate { it.id to now }) }
                if (primed) {
                    fresh.forEach { m -> logEvent(JourneyEvent(now, JourneyEvent.Kind.MILESTONE, milestone = m.title)) }
                    events.tryEmit(if (fresh.size == 1) "Milestone: ${fresh[0].title}" else "${fresh.size} milestones earned")
                }
                saveUserSoon()
                primed = true
            }
        }
    }

    fun setInclude(id: String, v: Boolean?) = updateState(id) { it.copy(includeOverride = v) }

    fun setNever(id: String, v: Boolean) = updateState(id) { it.copy(never = v, snoozedUntil = 0) }

    private fun saveUserSoon() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(400)
            store.write("user.json", user.value)
        }
    }

    // ---------------------------------------------------------------- settings

    fun updateSettings(rescanAfter: Boolean = false, f: (Settings) -> Settings) {
        val next = f(settings.value)
        if (next == settings.value) return
        val esdeChanged = next.esdeDir != settings.value.esdeDir
        settings.value = next
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.write("settings.json", next) }
            if (esdeChanged) reloadConfig() else refreshPlans()
            if (rescanAfter) rescan()
        }
    }

    fun setSystemExcluded(id: String, excluded: Boolean) = updateSettings {
        it.copy(excludedSystems = if (excluded) it.excludedSystems + id else it.excludedSystems - id)
    }

    fun setEmulator(system: String, label: String?) = updateSettings {
        it.copy(emulatorChoice = if (label == null) it.emulatorChoice - system else it.emulatorChoice + (system to label))
    }

    fun commandsFor(system: String): List<Pair<CommandDef, Boolean>> {
        val sys = config.value?.systems?.get(system) ?: return emptyList()
        val l = launcher ?: return emptyList()
        return sys.commands.map { it to l.isAvailable(it) }
    }

    fun rescan(silent: Boolean = false) {
        if (scanJob?.isActive == true) return
        scanJob = viewModelScope.launch {
            if (config.value == null || esdeFound.value == null) reloadConfig()
            val cfg = config.value ?: return@launch
            if (!silent) scan.value = ScanUi("Starting", 0f)
            try {
                val lib = withContext(Dispatchers.IO) {
                    val dir = esdeDir()
                    Scanner(ctx, cfg, dir?.let(::Esde), volumes()).scan(settings.value) { label, f ->
                        if (!silent) scan.value = ScanUi(label, f)
                    }
                }
                library.value = lib
                refreshPlans()
                if (raAccount.value != null && raJob?.isActive != true) syncRa(fetch = false, quiet = true)
                withContext(Dispatchers.IO) { store.write("library.json", lib) }
                if (!silent && settings.value.onboarded) {
                    events.tryEmit("Scan complete · ${"%,d".format(lib.games.size)} games across ${lib.systems.size} systems")
                }
            } catch (e: Exception) {
                events.tryEmit("Scan failed: ${e.message}")
            } finally {
                scan.value = null
            }
        }
    }

    suspend fun loadApps(): List<AppChoice> = withContext(Dispatchers.IO) {
        val pm = ctx.packageManager
        val emulators = config.value?.findRules?.values?.flatten()?.map { it.substringBefore('/') }?.toSet().orEmpty()
        val frontends = setOf("org.es_de.frontend", "com.magneticchen.daijishou", "com.swordfish.lemuroid")
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != ctx.packageName && it.packageName !in emulators && it.packageName !in frontends }
            .map { ai ->
                @Suppress("DEPRECATION")
                val game = ai.category == ApplicationInfo.CATEGORY_GAME || (ai.flags and ApplicationInfo.FLAG_IS_GAME) != 0
                Triple(ai, game, (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0)
            }
            .filter { (_, game, system) -> game || !system }
            .map { (ai, game, _) -> AppChoice(ai.packageName, pm.getApplicationLabel(ai).toString(), game) }
            .sortedWith(compareByDescending<AppChoice> { it.isGame }.thenBy { it.label.lowercase() })
    }

    fun finishOnboarding() = updateSettings { it.copy(onboarded = true) }
}
