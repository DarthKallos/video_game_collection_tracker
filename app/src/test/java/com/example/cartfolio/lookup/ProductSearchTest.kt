package com.example.cartfolio.lookup

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProductSearchTest {

    @get:Rule val folder = TemporaryFolder()

    private val day = 24 * 60 * 60 * 1000L
    private var time = 1_800_000_000_000L
    private val asked = mutableListOf<String>()
    private var answer: (String) -> Web.Response = { found }

    private val found = Web.Response(200, """{"code":"OK","items":[{"title":"Rem Quest - Nintendo Switch","upc":"889698473941",
        "images":["https://x.test/a.jpg"],"offers":[{"merchant":"SomeShop"}]}]}""")
    private val nothing = Web.Response(200, """{"code":"OK","total":0,"items":[]}""")
    private val dailyLimit = Web.Response(429, """{"code":"EXCEED_LIMIT"}""", mapOf("retry-after" to "38230.427"))
    private val tooFast = Web.Response(429, """{"code":"TOO_FAST"}""", mapOf("Retry-After" to "0.5"))
    private fun cache(max: Int = 300, bytes: Long = 5_000_000) = LookupCache(folder.root, max, bytes) { time }
    private fun search() = ProductSearch(cache(), { time }) { url -> asked += url; answer(url) }

    @Test fun repeatsAreFreeEvenAfterARestart() = runBlocking {
        val first = search().byName("Rem  Quest")
        assertEquals(first, search().byName("rem quest "))
        assertEquals(1, asked.size)
        assertEquals(listOf("https://x.test/a.jpg"), first.candidates.single().images)
        assertFalse(folder.root.listFiles()!!.single().readText().contains("SomeShop"))
    }

    private fun page(name: String, next: Int) =
        Web.Response(200, """{"code":"OK","total":3,"offset":$next,"items":[{"title":"$name video game","upc":"$name"}]}""")

    @Test fun loadsPageByPageAndRemembersThem() = runBlocking {
        answer = { if ("offset=20" in it) page("c", 0) else if ("offset=10" in it) page("b", 20) else page("a", 10) }
        val s = search()
        val first = s.byName("rem")
        assertEquals(10, first.next)
        assertEquals(20, s.moreByName("rem", 10).next)
        // Searching again brings back both without asking, and carries on from there
        val again = search().byName("Rem")
        assertEquals(listOf("a", "b"), again.candidates.map { it.name })
        assertEquals(20, again.next)
        assertEquals(2, asked.size)
        assertEquals(0, search().moreByName("rem", 20).next)
    }

    @Test fun limitWhileLoadingMore() = runBlocking {
        answer = { if ("offset=" in it) dailyLimit else page("a", 10) }
        val s = search()
        s.byName("rem")
        assertNotNull(s.moreByName("rem", 10).problem)
        // The first results are still there, and so is the way to continue
        assertEquals(10, s.byName("rem").next)
    }

    @Test fun missesAreAskedAgainSooner() = runBlocking {
        answer = { nothing }
        val s = search()
        s.byBarcode("1"); s.byBarcode("1")
        assertEquals(1, asked.size)
        time += 4 * day
        s.byBarcode("1")
        assertEquals(2, asked.size)
    }

    @Test fun oldAnswersAreRefreshedOrReusedWhenLimited() = runBlocking {
        val s = search()
        s.byName("rem")
        time += 61 * day
        answer = { dailyLimit }
        val again = s.byName("rem")
        assertEquals(2, asked.size)
        assertEquals(1, again.candidates.size)
        assertNull(again.problem)
    }

    @Test fun problemsAreNotRemembered() = runBlocking {
        val s = search()
        for (bad in listOf(dailyLimit, Web.Response(0, ""), Web.Response(500, ""), Web.Response(200, "<html>Sign in</html>"))) {
            answer = { bad }
            assertNotNull(s.byBarcode("1").problem)
        }
        answer = { found }
        assertEquals(1, s.byBarcode("1").candidates.size)
    }

    @Test fun saysWhichDailyLimitWasHit() = runBlocking {
        answer = { dailyLimit }
        assertTrue(search().byName("rem").problem!!.startsWith("You've used today's free name searches."))
        assertTrue(search().byBarcode("1").problem!!.startsWith("You've used today's free barcode lookups."))
        assertEquals(2, asked.size)
    }

    @Test fun waitsOutAShortLimit() = runBlocking {
        answer = { if (asked.size == 1) tooFast else found }
        val waits = mutableListOf<Int>()
        assertEquals(1, search().byBarcode("1", waits::add).candidates.size)
        assertEquals(2, waits.first())
        assertEquals(2, asked.size)
    }

    @Test fun spacesOutRequests() = runBlocking {
        val pacer = Pacer(2, 400)
        val waits = mutableListOf<Int>()
        val start = System.currentTimeMillis()
        repeat(2) { pacer.take(waits::add) }
        assertTrue(waits.isEmpty())
        pacer.take(waits::add)
        assertTrue(System.currentTimeMillis() - start >= 400)
        assertFalse(waits.isEmpty())
    }

    @Test fun cacheClearsTheLeastRecentlyUsed() {
        val c = cache(max = 3)
        for (k in listOf("a", "b", "c")) { c.put(k, k, false); time += 5000 }
        c.get("a"); time += 5000
        c.put("d", "d", false)
        assertNull(c.get("b"))
        assertEquals("a", c.get("a")!!.body)
        assertEquals(3, folder.root.listFiles()!!.size)
    }

    @Test fun cacheStaysUnderItsSize() {
        val c = cache(bytes = 2_000)
        repeat(20) { c.put("k$it", "x".repeat(500), false); time += 5000 }
        assertTrue(folder.root.listFiles()!!.sumOf { it.length() } <= 2_000)
        assertNotNull(c.get("k19"))
    }
}
