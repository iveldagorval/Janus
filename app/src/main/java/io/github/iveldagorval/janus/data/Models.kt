package io.github.iveldagorval.janus.data

import kotlinx.serialization.Serializable

/** Pseudo-system id used for installed Android games (not part of ES-DE's system list). */
const val NATIVE_SYSTEM = "android-native"

/** One playable game. Regional variants of the same title are merged into a single entry. */
@Serializable
data class Game(
    val id: String,
    val system: String,
    val title: String,
    /** Absolute path of the file that gets launched, or the package name for native games. */
    val path: String,
    /** All files merged into this entry (only populated when there is more than one). */
    val variants: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val hasSave: Boolean = false,
    val esdePlayCount: Int = 0,
    val esdeLastPlayed: String? = null,
    val cover: String? = null,
    val backdrop: String? = null,
    /** Per-game emulator chosen in ES-DE, if any. */
    val altEmulator: String? = null,
)

@Serializable
data class SystemInfo(val id: String, val name: String, val count: Int)

@Serializable
data class Library(
    val games: List<Game> = emptyList(),
    val systems: List<SystemInfo> = emptyList(),
    /** System-wide emulator chosen in ES-DE (system id -> command label). */
    val esdeEmulators: Map<String, String> = emptyMap(),
    val scannedAt: Long = 0,
)

/** Everything the user has decided or done for a game. Defaults mean "automatic". */
@Serializable
data class GameState(
    val manualPlayed: Boolean? = null,
    val includeOverride: Boolean? = null,
    val never: Boolean = false,
    val snoozedUntil: Long = 0,
    val launches: Int = 0,
    val lastLaunched: Long = 0,
    /** Journey Mode status set by the user; null means derived from played detection. */
    val status: JourneyStatus? = null,
    /** 0 = unrated, otherwise 1..5. */
    val rating: Int = 0,
    val note: String = "",
)

@Serializable
enum class JourneyStatus(val label: String) {
    UNPLAYED("Unplayed"), TRIED("Tried"), PLAYING("Playing"), BEATEN("Beaten"), DROPPED("Dropped"),
}

/** A Journey timeline entry that isn't a roll: a status change, a rating or a milestone. */
@Serializable
data class JourneyEvent(
    val at: Long,
    val kind: Kind,
    val gameId: String? = null,
    val title: String = "",
    val system: String = "",
    val status: JourneyStatus? = null,
    val rating: Int = 0,
    val milestone: String? = null,
) {
    @Serializable
    enum class Kind { STATUS, RATED, MILESTONE }
}

@Serializable
enum class Outcome { OFFERED, PLAYED, REROLLED, SNOOZED, NEVER }

@Serializable
data class RollRecord(
    val gameId: String,
    val title: String,
    val system: String,
    val at: Long,
    val outcome: Outcome,
)

@Serializable
data class UserData(
    val states: Map<String, GameState> = emptyMap(),
    val history: List<RollRecord> = emptyList(),
    val run: RunState = RunState(),
    val events: List<JourneyEvent> = emptyList(),
    /** Earned milestone id -> when it was earned. */
    val milestones: Map<String, Long> = emptyMap(),
)

const val RUN_REROLLS = 2

/** Roguelike mode: the current three-game draw and the run it belongs to. */
@Serializable
data class RunState(
    val draw: List<String> = emptyList(),
    val rerolls: Int = RUN_REROLLS,
    /** Picks played in a row this run. */
    val streak: Int = 0,
    val best: Int = 0,
    /** Game ids picked this run, newest last. */
    val picks: List<String> = emptyList(),
    /** Day (5am to 5am) when rerolls were last refilled. */
    val refillDay: Int = 0,
)

@Serializable
data class Settings(
    val onboarded: Boolean = false,
    val romRoots: List<String> = emptyList(),
    val esdeDir: String? = null,
    val extraSaveDirs: List<String> = emptyList(),
    val region: String = "USA",
    val onlyLaunchable: Boolean = true,
    val emulatorChoice: Map<String, String> = emptyMap(),
    val excludedSystems: Set<String> = emptySet(),
    val rollSystems: Set<String> = emptySet(),
    val nativePackages: Set<String> = emptySet(),
    /** "Start fresh": leave games with saves or play history out of rolls. */
    val skipPlayed: Boolean = false,
    /** Pick one of three, limited rerolls, run streaks. */
    val roguelike: Boolean = false,
    /** Statuses, ratings, notes, milestones and the Journey tab. */
    val journey: Boolean = false,
)

val REGIONS = listOf("USA", "Europe", "Japan", "World")
