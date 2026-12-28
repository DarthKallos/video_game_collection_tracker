package com.example.cartfolio.lookup

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Looks products up by barcode or name while going easy on the free database: answers are
 * remembered, and requests are spaced out to stay within its short-term limits.
 */
internal class ProductSearch(
    private val cache: LookupCache,
    private val now: () -> Long = System::currentTimeMillis,
    private val fetch: (url: String) -> Web.Response = { Web.get(it) },
) {
    private enum class Kind { BARCODE, NAME }

    // UPCitemdb's short-term limits
    private val pacers = mapOf(
        Kind.BARCODE to Pacer(6, 60_000, now),
        Kind.NAME to Pacer(2, 30_000, now),
    )

    /** [onWait] is told how many seconds are left whenever a short-term limit has to pass first. */
    suspend fun byBarcode(code: String, onWait: (Int) -> Unit = {}): LookupResult =
        find(Kind.BARCODE, code, BarcodeDatabase.lookupUrl(code), 0, onWait)

    /** The first results for a name, along with any more that were loaded for it before. */
    suspend fun byName(query: String, onWait: (Int) -> Unit = {}): LookupResult {
        var result = moreByName(query, 0, onWait)
        while (result.next > 0) {
            val more = saved(Kind.NAME, nameKey(query, result.next), result.next)?.takeIf { it.fresh } ?: break
            result = LookupResult((result.candidates + more.result.candidates).distinct(), next = more.result.next)
        }
        return result
    }

    /** The results that continue from [offset], which is an earlier result's [LookupResult.next]. */
    suspend fun moreByName(query: String, offset: Int, onWait: (Int) -> Unit = {}): LookupResult =
        find(Kind.NAME, nameKey(query, offset), BarcodeDatabase.searchUrl(tidy(query), offset), offset, onWait)

    private fun tidy(query: String) = query.trim().replace(Regex("\\s+"), " ")

    private fun nameKey(query: String, offset: Int) = "${BarcodeDatabase.searchText(tidy(query)).lowercase()}@$offset"

    private suspend fun find(
        kind: Kind, term: String, url: String, offset: Int, onWait: (Int) -> Unit,
    ): LookupResult = withContext(Dispatchers.IO) {
        val saved = saved(kind, term, offset)
        if (saved != null && saved.fresh) return@withContext saved.result
        val answer = ask(kind, url, onWait)
        val body = answer.body
        if (body != null) {
            val found = read(kind, body, offset) ?: return@withContext LookupResult(emptyList(), NOT_RESPONDING)
            cache.put(cacheKey(kind, term), body, empty = found.candidates.isEmpty() && found.next == 0)
            return@withContext found
        }
        // An old answer is better than none
        saved?.result?.takeIf { it.candidates.isNotEmpty() } ?: LookupResult(emptyList(), answer.problem)
    }

    private class Saved(val result: LookupResult, val fresh: Boolean)

    private fun saved(kind: Kind, term: String, offset: Int): Saved? {
        val entry = cache.get(cacheKey(kind, term)) ?: return null
        return read(kind, entry.body, offset)?.let { Saved(it, entry.fresh) }
    }

    private fun cacheKey(kind: Kind, term: String) = "upcitemdb/$kind/$term"

    /** Null when [body] isn't an answer from the database. */
    private fun read(kind: Kind, body: String, offset: Int): LookupResult? {
        if (body == NOTHING) return LookupResult(emptyList())
        val found = BarcodeDatabase.parse(body, onlyGames = kind == Kind.NAME) ?: return null
        return LookupResult(found, next = if (kind == Kind.NAME) BarcodeDatabase.nextOffset(body, offset) else 0)
    }

    /** What the database said: an answer worth remembering, or a problem to tell the user about. */
    private class Answer(val body: String? = null, val problem: String? = null)

    private suspend fun ask(kind: Kind, url: String, onWait: (Int) -> Unit): Answer {
        repeat(MAX_TRIES) { attempt ->
            pacers.getValue(kind).take(onWait)
            val response = fetch(url)
            when {
                response.ok -> return Answer(body = BarcodeDatabase.compact(response.body))
                response.code == 404 -> return Answer(body = NOTHING)
                response.code == 400 -> return Answer()
                response.code == 0 -> return Answer(problem = "Couldn't reach the product database. Check your connection.")
                response.code != 429 -> return Answer(problem = NOT_RESPONDING)
            }
            val wait = waitFor(response)
            if (isDailyLimit(response, wait)) return Answer(problem = dailyLimit(kind, now() + wait))
            // Asking again too early makes the database extend the wait, so allow a little extra
            if (attempt < MAX_TRIES - 1) countDown(wait.coerceIn(1_000, MAX_WAIT_MS) + 1_000, onWait)
        }
        return Answer(problem = "The free product database is busy. Try again in a minute.")
    }

    /** Milliseconds until the limit that was hit is over. */
    private fun waitFor(response: Web.Response): Long =
        response.header("Retry-After")?.toDoubleOrNull()?.let { (it * 1000).toLong() }
            ?: response.header("X-RateLimit-Reset")?.toLongOrNull()?.let { it * 1000 - now() }?.takeIf { it > 0 }
            ?: DEFAULT_WAIT_MS

    private fun isDailyLimit(response: Web.Response, wait: Long): Boolean =
        when (runCatching { JSONObject(response.body).optString("code") }.getOrNull()) {
            "EXCEED_LIMIT" -> true
            "TOO_FAST" -> false
            else -> wait > MAX_WAIT_MS
        }

    private fun dailyLimit(kind: Kind, resetsAt: Long): String {
        val zone = ZoneId.systemDefault()
        val reset = Instant.ofEpochMilli(resetsAt).atZone(zone)
        val today = Instant.ofEpochMilli(now()).atZone(zone).toLocalDate()
        val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(reset)
        val until = if (resetsAt - now() < 2 * MAX_WAIT_MS) "later today or tomorrow" else "${dayName(reset.toLocalDate(), today)} at $time"
        return when (kind) {
            Kind.NAME -> "You've used today's free name searches. They're back $until. Barcodes have their own limit, so scanning may still work."
            Kind.BARCODE -> "You've used today's free barcode lookups. They're back $until. Searching by name has its own limit, so it may still work."
        }
    }

    private fun dayName(day: LocalDate, today: LocalDate) = if (day == today) "today" else "tomorrow"

    companion object {
        private const val MAX_TRIES = 3
        private const val MAX_WAIT_MS = 90_000L
        private const val DEFAULT_WAIT_MS = 30_000L
        private const val NOT_RESPONDING = "The product database isn't responding right now."
        /** Stands for "asked, and it isn't listed". */
        private const val NOTHING = "{}"

        @Volatile private var instance: ProductSearch? = null

        fun get(context: Context): ProductSearch = instance ?: synchronized(this) {
            instance ?: ProductSearch(LookupCache(File(context.applicationContext.cacheDir, "lookups")))
                .also { instance = it }
        }
    }
}
