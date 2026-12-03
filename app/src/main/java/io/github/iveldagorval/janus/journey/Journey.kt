package io.github.iveldagorval.janus.journey

import io.github.iveldagorval.janus.Entry
import io.github.iveldagorval.janus.data.JourneyStatus
import io.github.iveldagorval.janus.data.UserData
import io.github.iveldagorval.janus.ra.RaCache

data class SystemProgress(val id: String, val name: String, val total: Int, val explored: Int, val beaten: Int) {
    val fraction get() = if (total == 0) 0f else explored.toFloat() / total
}

data class JourneyStats(
    val total: Int = 0,
    /** Games that are no longer Unplayed. */
    val explored: Int = 0,
    val byStatus: Map<JourneyStatus, Int> = emptyMap(),
    val rated: Int = 0,
    val systems: List<SystemProgress> = emptyList(),
) {
    val fraction get() = if (total == 0) 0f else explored.toFloat() / total
}

data class Milestone(val id: String, val title: String, val current: Int, val target: Int) {
    val earned get() = current >= target
    val fraction get() = (current.toFloat() / target).coerceIn(0f, 1f)
}

object Journey {
    fun stats(entries: List<Entry>, systemName: (String) -> String): JourneyStats {
        val bySystem = entries.groupBy { it.game.system }
        return JourneyStats(
            total = entries.size,
            explored = entries.count { it.status != JourneyStatus.UNPLAYED },
            byStatus = entries.groupingBy { it.status }.eachCount(),
            rated = entries.count { it.state.rating > 0 },
            systems = bySystem.map { (sys, es) ->
                SystemProgress(
                    id = sys,
                    name = systemName(sys),
                    total = es.size,
                    explored = es.count { it.status != JourneyStatus.UNPLAYED },
                    beaten = es.count { it.status == JourneyStatus.BEATEN },
                )
            }.sortedWith(compareByDescending<SystemProgress> { it.fraction }.thenBy { it.name.lowercase() }),
        )
    }

    /**
     * Every milestone that applies to this library, earned or not. Ids are stable so earned dates
     * can be stored; titles are rebuilt each time so they follow system names.
     */
    fun milestones(entries: List<Entry>, user: UserData, systemName: (String) -> String, ra: RaCache? = null): List<Milestone> {
        val out = ArrayList<Milestone>()
        val total = entries.size
        val explored = entries.count { it.status != JourneyStatus.UNPLAYED }
        val beaten = entries.filter { it.status == JourneyStatus.BEATEN }
        val beatenSystems = beaten.map { it.game.system }.distinct().size
        val rated = entries.count { it.state.rating > 0 }
        val systems = entries.groupBy { it.game.system }
        val systemCount = systems.size

        fun ladder(prefix: String, steps: List<Int>, current: Int, cap: Int, title: (Int) -> String) {
            for (n in steps) if (n <= cap) out += Milestone("$prefix-$n", title(n), current, n)
        }

        ladder("tried", listOf(1, 10, 25, 50, 100, 250, 500, 1000), explored, total) { n ->
            if (n == 1) "Tried your first game" else "Tried $n games"
        }
        ladder("beaten", listOf(1, 5, 10, 25, 50, 100), beaten.size, total) { n ->
            if (n == 1) "Beat your first game" else "Beat $n games"
        }
        ladder("beaten-systems", listOf(3, 5, 10), beatenSystems, systemCount) { n -> "Beat a game on $n systems" }
        ladder("rated", listOf(10, 50), rated, total) { n -> "Rated $n games" }
        for ((sys, es) in systems.toSortedMap()) {
            val tried = es.count { it.status != JourneyStatus.UNPLAYED }
            if (es.size >= 10) out += Milestone("tried-sys-$sys-10", "Tried 10 ${systemName(sys)} games", tried, 10)
            if (es.size >= 3) out += Milestone("explored-sys-$sys", "Explored all of ${systemName(sys)}", tried, es.size)
        }
        if (ra != null && ra.progress.isNotEmpty()) {
            val unlocked = ra.progress.values.sumOf { it.numAwarded }
            val mastered = ra.progress.values.count { it.highestAwardKind == "mastered" || it.highestAwardKind == "completed" }
            for (n in listOf(10, 100, 500, 1000, 5000)) out += Milestone("ra-unlocked-$n", "Unlocked $n achievements", unlocked, n)
            for (n in listOf(1, 5, 25)) out += Milestone("ra-mastered-$n", if (n == 1) "Mastered a game" else "Mastered $n games", mastered, n)
        }
        if (user.run.best > 0 || user.milestones.keys.any { it.startsWith("run-") }) {
            for (n in listOf(3, 5, 10)) out += Milestone("run-$n", "Roguelike run of $n", user.run.best, n)
        }
        return out
    }
}
