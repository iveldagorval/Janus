package io.github.iveldagorval.janus.ra

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class RaAuthException : Exception("RetroAchievements didn't accept that username and Web API key")

/** Minimal client for the public RetroAchievements Web API (https://api-docs.retroachievements.org). */
class RaApi(private val user: String, private val key: String) {

    @Serializable
    data class Profile(@SerialName("User") val user: String = "", @SerialName("UserPic") val userPic: String? = null, @SerialName("TotalPoints") val totalPoints: Int = 0)

    @Serializable
    data class CompletionPage(@SerialName("Count") val count: Int = 0, @SerialName("Total") val total: Int = 0, @SerialName("Results") val results: List<Completion> = emptyList())

    @Serializable
    data class Completion(
        @SerialName("GameID") val gameId: Int,
        @SerialName("Title") val title: String = "",
        @SerialName("ImageIcon") val imageIcon: String? = null,
        @SerialName("ConsoleID") val consoleId: Int = 0,
        @SerialName("MaxPossible") val maxPossible: Int = 0,
        @SerialName("NumAwarded") val numAwarded: Int = 0,
        @SerialName("NumAwardedHardcore") val numAwardedHardcore: Int = 0,
        @SerialName("HighestAwardKind") val highestAwardKind: String? = null,
        @SerialName("MostRecentAwardedDate") val mostRecentAwardedDate: String? = null,
    )

    @Serializable
    data class ListedGame(
        @SerialName("ID") val id: Int,
        @SerialName("Title") val title: String = "",
        @SerialName("ConsoleID") val consoleId: Int = 0,
        @SerialName("ImageIcon") val imageIcon: String? = null,
        @SerialName("NumAchievements") val numAchievements: Int = 0,
        @SerialName("Points") val points: Int = 0,
        @SerialName("Hashes") val hashes: List<String> = emptyList(),
    )

    @Serializable
    data class GameProgress(
        @SerialName("ID") val id: Int = 0,
        @SerialName("Title") val title: String = "",
        @SerialName("NumAchievements") val numAchievements: Int = 0,
        @SerialName("Achievements") val achievements: Map<String, Achievement> = emptyMap(),
        @SerialName("NumAwardedToUser") val numAwardedToUser: Int = 0,
        @SerialName("NumAwardedToUserHardcore") val numAwardedToUserHardcore: Int = 0,
        @SerialName("HighestAwardKind") val highestAwardKind: String? = null,
    )

    @Serializable
    data class Achievement(
        @SerialName("ID") val id: Int = 0,
        @SerialName("Title") val title: String = "",
        @SerialName("Description") val description: String = "",
        @SerialName("Points") val points: Int = 0,
        @SerialName("BadgeName") val badgeName: String = "",
        @SerialName("DisplayOrder") val displayOrder: Int = 0,
        @SerialName("DateEarned") val dateEarned: String? = null,
        @SerialName("DateEarnedHardcore") val dateEarnedHardcore: String? = null,
    )

    /** Also validates the credentials: a rejected key or unknown user has no username in the reply. */
    fun profile(): Profile = get<Profile>("API_GetUserProfile.php", "u" to user).also {
        if (it.user.isBlank()) throw RaAuthException()
    }

    /** Every game the user has progress in, across pages of 500. */
    fun completionProgress(): List<Completion> {
        val out = ArrayList<Completion>()
        var offset = 0
        while (true) {
            val page: CompletionPage = get("API_GetUserCompletionProgress.php", "u" to user, "c" to "500", "o" to "$offset")
            out += page.results
            offset += page.results.size
            if (page.results.isEmpty() || offset >= page.total) break
        }
        return out
    }

    /** Games on a system that have achievements, with the ROM hashes RetroAchievements recognises. */
    fun gameList(consoleId: Int): List<ListedGame> =
        get("API_GetGameList.php", "i" to "$consoleId", "f" to "1", "h" to "1")

    fun gameProgress(gameId: Int): GameProgress =
        get("API_GetGameInfoAndUserProgress.php", "g" to "$gameId", "u" to user)

    private inline fun <reified T> get(endpoint: String, vararg params: Pair<String, String>): T {
        val query = (params.toList() + ("y" to key)).joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
        val conn = URL("$BASE$endpoint?$query").openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.setRequestProperty("User-Agent", "Janus")
        try {
            val code = conn.responseCode
            if (code == 401 || code == 403 || code == 422) throw RaAuthException()
            if (code !in 200..299) throw IOException("RetroAchievements returned HTTP $code")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            return json.decodeFromString(body)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val BASE = "https://retroachievements.org/API/"
        const val MEDIA = "https://media.retroachievements.org"
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; isLenient = true }

        fun badgeUrl(badge: String, unlocked: Boolean) = "$MEDIA/Badge/$badge${if (unlocked) "" else "_lock"}.png"
    }
}
