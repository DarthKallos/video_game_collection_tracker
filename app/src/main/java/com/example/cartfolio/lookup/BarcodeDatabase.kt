package com.example.cartfolio.lookup

import org.json.JSONArray
import org.json.JSONObject

/**
 * UPCitemdb, a product database that needs no account. Its free service allows
 * about 100 requests a day, of which 20 can be searches by name.
 */
object BarcodeDatabase {

    private const val BASE = "https://api.upcitemdb.com/prod/trial"

    fun lookupUrl(code: String) = "$BASE/lookup?upc=${Web.enc(code)}"

    /** [offset] is where to continue from, as given by [nextOffset]. */
    fun searchUrl(query: String, offset: Int = 0): String {
        val page = if (offset > 0) "&offset=$offset" else ""
        return "$BASE/search?s=${Web.enc(searchText(query))}&match_mode=0&type=product$page"
    }

    /** Helps the search along: many titles are also films, books or everyday words. */
    internal fun searchText(query: String): String =
        if (Platforms.find(query) != null || mentionsGame(query)) query else "$query video game"

    /** Where the next results start, or 0 when there are no more. */
    fun nextOffset(body: String, current: Int): Int =
        runCatching { JSONObject(body).optInt("offset") }.getOrDefault(0).takeIf { it > current } ?: 0

    private val gameWords = Regex(
        """(?i)\b(?:video ?games?|consoles?|controllers?|gamepad|joy-?cons?|cartridges?|gaming)\b""",
    )

    fun mentionsGame(text: String) = gameWords.containsMatchIn(text)

    /** Drops the shop prices, which are most of the answer and aren't used. */
    fun compact(body: String): String = runCatching {
        val root = JSONObject(body)
        val items = root.getJSONArray("items")
        for (i in 0 until items.length()) items.optJSONObject(i)?.remove("offers")
        root.toString()
    }.getOrDefault(body)

    /** Null when [body] isn't an answer from the database, such as a Wi-Fi sign-in page. */
    fun parse(body: String, onlyGames: Boolean): List<GameCandidate>? {
        val items = runCatching { JSONObject(body).optJSONArray("items") }.getOrNull() ?: return null
        return (0 until items.length()).mapNotNull { i ->
            val o = items.optJSONObject(i) ?: return@mapNotNull null
            val title = o.text("title") ?: return@mapNotNull null
            // A name search also returns films, toys and shirts
            val about = "$title ${o.text("category").orEmpty()}"
            if (onlyGames && Platforms.find(title) == null && !mentionsGame(about)) return@mapNotNull null
            val parsed = TitleParser.parse(title)
            GameCandidate(
                name = parsed.name,
                platform = parsed.platform,
                edition = parsed.edition,
                type = parsed.type,
                publisher = o.text("brand")?.takeIf { !it.equals("unknown", true) && !it.equals("n/a", true) },
                barcode = o.text("upc") ?: o.text("ean"),
                description = o.text("description"),
                images = o.optJSONArray("images").strings().map(Web::https).distinct(),
                source = "UPCitemdb",
            )
        }
    }
}

internal fun JSONObject.text(key: String): String? =
    if (isNull(key)) null else optString(key).trim().takeIf { it.isNotEmpty() }

internal fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList()
    else (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() } }
