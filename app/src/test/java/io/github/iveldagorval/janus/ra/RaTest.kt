package io.github.iveldagorval.janus.ra

import io.github.iveldagorval.janus.data.Game
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Offline checks against the sample responses in the RetroAchievements API docs. */
class RaTest {
    @get:Rule val tmp = TemporaryFolder()

    private val json = RaApi.json

    @Test fun parsesProfile() {
        val p = json.decodeFromString<RaApi.Profile>(
            """{"User":"MaxMilyin","ULID":"00003EMFWR7XB8SDPEHB3K56ZQ","UserPic":"/UserPic/MaxMilyin.png","MemberSince":"2016-01-02 00:43:04","LastGameID":19504,"TotalPoints":399597,"Untracked":0,"ID":16446}""",
        )
        assertEquals("MaxMilyin", p.user)
        assertEquals(399597, p.totalPoints)
    }

    @Test fun errorBodyParsesAsBlankProfile() {
        // Whatever error shape the API uses, a reply without "User" must not look like a valid account.
        val p = json.decodeFromString<RaApi.Profile>("""{"message":"Unauthenticated.","errors":{}}""")
        assertTrue(p.user.isBlank())
    }

    @Test fun parsesCompletionProgress() {
        val page = json.decodeFromString<RaApi.CompletionPage>(
            """{"Count":100,"Total":1287,"Results":[{"GameID":20246,"Title":"~Hack~ Knuckles the Echidna in Sonic the Hedgehog","ImageIcon":"/Images/074560.png","ConsoleID":1,"ConsoleName":"Mega Drive / Genesis","MaxPossible":0,"NumAwarded":0,"NumAwardedHardcore":0,"MostRecentAwardedDate":"2023-10-27T02:52:34+00:00","HighestAwardKind":"beaten-hardcore","HighestAwardDate":"2023-10-27T02:52:34+00:00"}]}""",
        )
        assertEquals(1287, page.total)
        assertEquals("beaten-hardcore", page.results.single().highestAwardKind)
    }

    @Test fun parsesNullAwardKind() {
        val c = json.decodeFromString<RaApi.Completion>("""{"GameID":1,"Title":"X","ConsoleID":4,"MaxPossible":10,"NumAwarded":3,"NumAwardedHardcore":0,"HighestAwardKind":null}""")
        assertNull(c.highestAwardKind)
    }

    @Test fun parsesGameList() {
        val list = json.decodeFromString<List<RaApi.ListedGame>>(
            """[{"Title":"Advanced Busterhawk: Gley Lancer","ID":3684,"ConsoleID":1,"ConsoleName":"Mega Drive","ImageIcon":"/Images/020895.png","NumAchievements":44,"NumLeaderboards":33,"Points":595,"DateModified":"2022-11-20 03:44:12","ForumTopicID":1936,"Hashes":["8bd4a97783cda077c342173df0a9b51e","a13ab653a20fb383337fab1e52ddb0df"]}]""",
        )
        assertEquals(44, list.single().numAchievements)
        assertEquals(2, list.single().hashes.size)
    }

    @Test fun parsesGameProgress() {
        val g = json.decodeFromString<RaApi.GameProgress>(
            """{"ID":1,"Title":"Sonic the Hedgehog","ConsoleID":1,"Flags":null,"NumAchievements":23,"Achievements":{"9":{"ID":9,"NumAwarded":24273,"NumAwardedHardcore":10831,"Title":"That Was Easy","Description":"Complete the first act in Green Hill Zone","Points":3,"TrueRatio":3,"Author":"Scott","BadgeName":"250336","DisplayOrder":1,"MemAddr":"x","type":"progression","DateEarnedHardcore":"2016-03-12 17:47:29","DateEarned":"2016-03-12 17:47:29"}},"NumAwardedToUser":23,"NumAwardedToUserHardcore":23,"UserCompletion":"100.00%","HighestAwardKind":"mastered","HighestAwardDate":"2024-04-23T21:28:49+00:00"}""",
        )
        assertEquals("That Was Easy", g.achievements.getValue("9").title)
        assertEquals("mastered", g.highestAwardKind)
        assertEquals("https://media.retroachievements.org/Badge/250336_lock.png", RaApi.badgeUrl("250336", false))
    }

    private fun md5(b: ByteArray) = MessageDigest.getInstance("MD5").digest(b).joinToString("") { "%02x".format(it) }

    private fun rom(name: String, bytes: ByteArray) = tmp.newFile(name).apply { writeBytes(bytes) }

    @Test fun nesHashSkipsInesHeader() {
        val body = ByteArray(32768) { (it * 7).toByte() }
        val f = rom("game.nes", "NES\u001A".toByteArray(Charsets.ISO_8859_1) + ByteArray(12) + body)
        assertEquals(md5(body), RaHash.hash(f, 7))
    }

    @Test fun snesHashSkipsCopierHeader() {
        val body = ByteArray(8192 * 4) { (it * 3).toByte() }
        assertEquals(md5(body), RaHash.hash(rom("a.smc", ByteArray(512) + body), 3))
        assertEquals(md5(body), RaHash.hash(rom("b.sfc", body), 3))
    }

    @Test fun plainHashAndZip() {
        val body = ByteArray(5000) { it.toByte() }
        assertEquals(md5(body), RaHash.hash(rom("g.gb", body), 4))
        val zip = tmp.newFile("g.zip")
        ZipOutputStream(zip.outputStream()).use { z -> z.putNextEntry(ZipEntry("g.gb")); z.write(body); z.closeEntry() }
        assertEquals(md5(body), RaHash.hash(zip, 4))
    }

    @Test fun discSystemsAreNotHashed() {
        assertNull(RaHash.hash(rom("d.iso", ByteArray(100)), 21))
    }

    @Test fun titleKeys() {
        val wind = Game("gc/ww", "gc", "The Legend of Zelda : The Wind Waker", "/x/Legend of Zelda, The - The Wind Waker (USA, Canada).rvz")
        assertTrue(RaMatcher.keys("Legend of Zelda, The: The Wind Waker").any { it in RaMatcher.gameKeys(wind) })
        val blue = Game("gb/pb", "gb", "Pokemon - Blue Version", "/x/Pokemon - Blue Version (USA, Europe) (SGB Enhanced).gb")
        assertTrue(RaMatcher.keys("Pokemon Red Version | Pokemon Blue Version").any { it in RaMatcher.gameKeys(blue) })
        assertTrue(RaMatcher.keys("~Hack~ Something").isEmpty())
        assertTrue(RaMatcher.keys("Sonic the Hedgehog [Subset - Bonus]").isEmpty())
    }

    @Test fun offlineSyncMatchesByHashThenTitle() {
        val body = ByteArray(4096) { (it % 251).toByte() }
        val gbFile = rom("Totally Different Name (USA).gb", body)
        val gb = Game("gb/x", "gb", "Totally Different Name", gbFile.path)
        val gc = Game("gc/ww", "gc", "The Legend of Zelda : The Wind Waker", tmp.newFile("Legend of Zelda, The - The Wind Waker (USA).rvz").path)
        val ps2 = Game("ps2/none", "ps2", "Some Unknown Game", tmp.newFile("unknown.iso").path)
        val cache = RaCache(
            user = "someone",
            lists = mapOf(
                4 to listOf(RaApi.ListedGame(id = 100, title = "Real RA Title", consoleId = 4, numAchievements = 30, hashes = listOf(md5(body).uppercase()))),
                16 to listOf(RaApi.ListedGame(id = 200, title = "Legend of Zelda, The: The Wind Waker", consoleId = 16, numAchievements = 60)),
            ),
            progress = mapOf(200 to RaApi.Completion(gameId = 200, title = "Legend of Zelda, The: The Wind Waker", consoleId = 16, maxPossible = 60, numAwarded = 60, numAwardedHardcore = 12, highestAwardKind = "mastered")),
        )
        val result = RaSync.run(RaAccount("someone", "k"), cache, listOf(gb, gc, ps2), fetch = false) {}
        assertEquals(mapOf("gb/x" to 100, "gc/ww" to 200), result.matches)
        assertTrue(result.hashes.getValue(gbFile.path).md5 != null)

        val infos = RaSync.infos(result)
        assertEquals(RaInfo(100, 30, 0, 0, null), infos["gb/x"])
        val ww = infos.getValue("gc/ww")
        assertTrue(ww.beaten && ww.mastered)
        assertEquals("Mastered", ww.awardLabel)
    }

    @Test fun cacheIsDroppedForADifferentUser() {
        val old = RaCache(user = "alice", matches = mapOf("a" to 1))
        val r = RaSync.run(RaAccount("bob", "k"), old, emptyList(), fetch = false) {}
        assertEquals("bob", r.user)
        assertTrue(r.matches.isEmpty())
    }
}
