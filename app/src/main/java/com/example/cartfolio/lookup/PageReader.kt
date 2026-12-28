package com.example.cartfolio.lookup

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.URL

/**
 * Reads the details of a game from a web page the user shared or pasted, such as
 * a shop listing or a game database entry. Pages describe themselves for link
 * previews (og: tags) and for search engines (schema.org Product data); this uses both.
 */
object PageReader {

    private val link = Regex("""https?://[^\s<>"]+""")

    /** The first web address in some shared text, or null. */
    fun findLink(text: String): String? = link.find(text)?.value?.trimEnd('.', ',', ')', ']', '!', '?')

    fun read(url: String): LookupResult {
        val response = Web.get(Web.https(url), accept = "text/html,application/xhtml+xml")
        if (!response.ok) {
            return LookupResult(
                emptyList(),
                if (response.code == 0) "Couldn't open that page. Check your connection."
                else "That site doesn't let apps read its pages. Search by name, or tap Manual to fill it in.",
            )
        }
        val found = parse(response.body, url)
        return LookupResult(
            listOfNotNull(found),
            if (found == null) "Couldn't find game details on that page. Tap Manual to fill it in." else null,
        )
    }

    fun parse(html: String, url: String): GameCandidate? {
        val meta = metaTags(html)
        val product = jsonLd(html).firstOrNull { it.isType("Product") }
        val rawTitle = product?.text("name")
            ?: meta["og:title"] ?: meta["twitter:title"]
            ?: Regex("""(?is)<title[^>]*>(.*?)</title>""").find(html)?.groupValues?.get(1)
            ?: return null
        val name = cleanTitle(unescape(rawTitle), meta["og:site_name"]).ifEmpty { return null }

        val brand = product?.opt("brand").let { b ->
            when (b) {
                is JSONObject -> b.text("name")
                is String -> b.takeIf { it.isNotBlank() }
                else -> null
            }
        }?.let(::unescape)
        val parsed = TitleParser.parse(name)
        val barcode = product?.let { p ->
            listOf("gtin13", "gtin12", "gtin", "gtin14", "gtin8").firstNotNullOfOrNull { p.text(it) }
        }?.filter(Char::isDigit)?.takeIf { it.length in 8..14 }

        return GameCandidate(
            name = parsed.name,
            platform = parsed.platform,
            edition = parsed.edition,
            type = parsed.type,
            publisher = brand,
            barcode = barcode,
            releaseDate = product?.text("releaseDate")?.take(10),
            description = (product?.text("description") ?: meta["og:description"] ?: meta["description"])
                ?.let { unescape(it.replace(Regex("""<[^>]+>"""), " ")).replace(Regex("""\s+"""), " ").trim() }
                ?.takeIf { it.isNotEmpty() }?.take(1_500),
            infoUrl = url,
            images = (images(product?.opt("image")) + listOfNotNull(meta["og:image"], meta["twitter:image"]))
                .mapNotNull { absolute(unescape(it), url) }.distinct(),
            source = runCatching { URL(url).host.removePrefix("www.") }.getOrDefault("web page"),
        )
    }

    // ---- reading the page -----------------------------------------------------

    private val metaTag = Regex("""(?is)<meta\s[^>]*>""")
    private val attribute = Regex("""(?is)([\w:-]+)\s*=\s*(?:"([^"]*)"|'([^']*)')""")

    private fun metaTags(html: String): Map<String, String> {
        val found = LinkedHashMap<String, String>()
        metaTag.findAll(html).forEach { tag ->
            val attrs = attribute.findAll(tag.value).associate { m ->
                m.groupValues[1].lowercase() to m.groupValues[2].ifEmpty { m.groupValues[3] }
            }
            val key = (attrs["property"] ?: attrs["name"])?.lowercase()
            val content = attrs["content"]?.let(::unescape)?.trim()
            if (key != null && !content.isNullOrEmpty()) found.putIfAbsent(key, content)
        }
        return found
    }

    private val ldScript = Regex("""(?is)<script[^>]*application/ld\+json[^>]*>(.*?)</script>""")

    /** Every object in the page's structured data, including nested lists and @graph. */
    private fun jsonLd(html: String): List<JSONObject> = ldScript.findAll(html).flatMap { m ->
        val value = runCatching { JSONTokener(m.groupValues[1].trim()).nextValue() }.getOrNull()
        flatten(value).asSequence()
    }.toList()

    private fun flatten(value: Any?): List<JSONObject> = when (value) {
        is JSONArray -> (0 until value.length()).flatMap { flatten(value.opt(it)) }
        is JSONObject -> listOf(value) + flatten(value.opt("@graph")) + flatten(value.opt("mainEntity"))
        else -> emptyList()
    }

    private fun JSONObject.isType(type: String): Boolean = when (val t = opt("@type")) {
        is JSONArray -> t.strings().any { it.equals(type, true) }
        is String -> t.equals(type, true)
        else -> false
    }

    private fun images(value: Any?): List<String> = when (value) {
        is String -> listOf(value)
        is JSONArray -> (0 until value.length()).flatMap { images(value.opt(it)) }
        is JSONObject -> listOfNotNull(value.text("url") ?: value.text("contentUrl"))
        else -> emptyList()
    }

    private fun absolute(image: String, page: String): String? =
        runCatching { Web.https(URL(URL(page), image.trim()).toString()) }.getOrNull()
            ?.takeIf { it.startsWith("https://") }

    /** Drops the shop's name from the end: "Celeste | GameShop" -> "Celeste". */
    private fun cleanTitle(title: String, site: String?): String {
        val t = title.replace(Regex("""\s+"""), " ").trim()
        val parts = t.split(Regex("""\s+[|–—]\s+|\s+-\s+(?=[^-]*$)"""))
        val last = parts.last()
        val isSite = !site.isNullOrBlank() && last.contains(site, true) ||
            last.contains(Regex("""(?i)\.(com|net|org|jp|co\.uk)\b"""))
        return if (parts.size > 1 && isSite) t.dropLast(last.length).trimEnd(' ', '|', '-', '–', '—') else t
    }

    private val entity = Regex("""&(#x?[0-9a-fA-F]+|\w+);""")
    private val named = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
        "ndash" to "–", "mdash" to "—", "rsquo" to "’", "lsquo" to "‘", "reg" to "®", "trade" to "™", "eacute" to "é",
    )

    internal fun unescape(s: String): String = entity.replace(s) { m ->
        val body = m.groupValues[1]
        val code = when {
            body.startsWith("#x", true) -> body.drop(2).toIntOrNull(16)
            body.startsWith("#") -> body.drop(1).toIntOrNull()
            else -> null
        }
        when {
            code != null && Character.isValidCodePoint(code) -> String(Character.toChars(code))
            else -> named[body.lowercase()] ?: m.value
        }
    }
}
