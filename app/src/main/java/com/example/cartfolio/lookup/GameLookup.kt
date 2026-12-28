package com.example.cartfolio.lookup

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Finds a game from a barcode, a name, a box or a web page. The built-in list is tried first
 * because it's free, exact and works offline. A general product database covers newer consoles,
 * hardware, and most barcodes.
 */
object GameLookup {

    private suspend fun catalog(context: Context) = withContext(Dispatchers.IO) { GameCatalog.get(context) }

    /** [onWait] is told the seconds left when a database's short-term limit has to pass first. */
    suspend fun byBarcode(context: Context, code: String, onWait: (Int) -> Unit = {}): LookupResult {
        val catalog = catalog(context)
        catalog.byBarcode(code).takeIf { it.isNotEmpty() }?.let { return LookupResult(it) }
        val result = ProductSearch.get(context).byBarcode(code, onWait)
        // Keep the number that was scanned, not the database's version of it
        return result.copy(candidates = withContext(Dispatchers.Default) {
            result.candidates.map { withDetails(catalog, it).copy(barcode = code) }
        })
    }

    suspend fun search(context: Context, query: String, onWait: (Int) -> Unit = {}): LookupResult = withContext(Dispatchers.IO) {
        PageReader.findLink(query)?.let { link ->
            val page = PageReader.read(link)
            return@withContext page.copy(candidates = page.candidates.map { withDetails(catalog(context), it) })
        }
        val known = catalog(context).search(query)
        // Online searches by name are limited each day, so only spend one when it's needed or asked for
        if (known.isEmpty()) return@withContext more(context, query, LookupResult.ASK_SHOPS, onWait)
        LookupResult(
            known.take(MOST),
            if (known.size > MOST) "Showing the first $MOST of ${known.size}. Add another word or the platform to narrow it down." else null,
            LookupResult.ASK_SHOPS,
        )
    }

    /** Looks for known titles in all the text on a box. */
    suspend fun fromBox(context: Context, text: String): List<GameCandidate> =
        catalog(context).let { withContext(Dispatchers.Default) { it.fromBox(text) } }

    /** Continues a [search] from its [LookupResult.next]. Each call uses one of the day's searches. */
    suspend fun more(context: Context, query: String, next: Int, onWait: (Int) -> Unit = {}): LookupResult {
        val shops = ProductSearch.get(context)
        val result = if (next == LookupResult.ASK_SHOPS) shops.byName(query, onWait) else shops.moreByName(query, next, onWait)
        val catalog = catalog(context)
        return result.copy(candidates = withContext(Dispatchers.Default) { result.candidates.map { withDetails(catalog, it) } })
    }

    /** Fills in what a shop doesn't say (developer, genre, cover…) when the built-in list has the same game. */
    internal fun withDetails(catalog: GameCatalog, c: GameCandidate): GameCandidate {
        if (c.type != "Game" || c.platform == null) return c
        val versions = catalog.versions(c.name, c.platform)
        val sold = c.barcode?.let(::soldIn)
        val same = versions.firstOrNull { sold == null || it.region.orEmpty().split(", ").any { r -> r == sold || r == "World" } }
        val known = same ?: versions.firstOrNull() ?: return c
        return c.copy(
            name = known.name,
            // Another region's box, code and date would be wrong for this copy
            region = same?.region?.takeIf { sold != null },
            productCode = same?.productCode?.takeIf { sold != null },
            releaseDate = c.releaseDate ?: same?.releaseDate,
            developer = known.developer,
            publisher = known.publisher ?: c.publisher,
            genre = known.genre,
            franchise = known.franchise,
            images = (same?.images.orEmpty() + c.images).distinct(),
        )
    }

    /** Where a barcode's number was handed out, which is nearly always where the game was sold. */
    internal fun soldIn(barcode: String): String? {
        val code = barcode.filter(Char::isDigit).trimStart('0').padStart(13, '0')
        return when {
            code.length != 13 -> null
            // Sony uses the same numbers in the USA and Europe
            code.startsWith("0711719") -> null
            code.startsWith("45") || code.startsWith("49") -> "Japan"
            code.startsWith("0") || code.startsWith("1") -> "USA"
            code[0] in "345" -> "Europe"
            else -> null
        }
    }

    /** True for text that is only a barcode number (UPC or EAN/JAN). */
    fun isBarcode(text: String): Boolean {
        val t = text.trim()
        val digits = t.count(Char::isDigit)
        return digits in setOf(8, 12, 13, 14) && t.all { it.isDigit() || it == ' ' || it == '-' }
    }

    private const val MOST = 300
}
