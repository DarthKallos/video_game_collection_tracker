package com.example.cartfolio.lookup

import android.content.Context
import java.util.Locale

/**
 * About 77,000 games for older and recent consoles, stored in the app so searching works offline
 * and has no limit. Made by tools/build_catalog.py from the libretro database (see the README).
 * Newer consoles, such as the PlayStation 5, aren't in it.
 */
class GameCatalog(lines: Sequence<String>, country: String = Locale.getDefault().country) {

    private class System(val name: String, val repo: String, val branch: String) {
        val words = Platforms.words(name)
    }

    /** One line of the file. Only the [key] is prepared up front; the rest is read when it's shown. */
    private class Entry(val system: System, val line: String) {
        /** The title's words with a space around each: " super metroid " */
        val key = titleKey(line.substringBefore('\t'))
        val columns get() = line.split('\t')
        val title get() = line.substringBefore('\t')
        val region get() = columns.getOrElse(1) { "" }
        val edition get() = columns.getOrElse(2) { "" }
        val cover get() = columns.getOrElse(10) { "" }
    }

    private val entries: List<Entry>
    private val byBarcode = HashMap<String, MutableList<Entry>>()
    private val byCode = HashMap<String, MutableList<Entry>>()
    private val home = homeRegions(country)

    init {
        val list = ArrayList<Entry>(80_000)
        var system = System("", "", "")
        for (line in lines) {
            if (line.startsWith("##")) {
                val (name, repo, branch) = (line.drop(2) + "\t\t").split('\t')
                system = System(name, repo, branch)
                continue
            }
            if (line.isEmpty()) continue
            val e = Entry(system, line)
            list += e
            val columns = e.columns
            columns.getOrNull(8)?.takeIf { it.isNotEmpty() }?.let { byCode.getOrPut(plainCode(it)) { ArrayList(1) } += e }
            columns.getOrNull(9)?.takeIf { it.isNotEmpty() }?.split(';')
                ?.forEach { byBarcode.getOrPut(it.trimStart('0')) { ArrayList(1) } += e }
        }
        entries = list
    }

    val size get() = entries.size

    fun byBarcode(code: String): List<GameCandidate> =
        byBarcode[code.trimStart('0')].orEmpty().sortedBy(::regionRank).map { it.toCandidate().copy(barcode = code) }

    /**
     * Games whose title has every word of the query, best match first. Words can also name the
     * platform ("zelda n64"), and the last part of a word can be left off ("metr").
     * A product code from the box or disc ("SLUS-00594") works too.
     */
    fun search(query: String): List<GameCandidate> {
        byCode[plainCode(query)]?.takeIf { query.any { it.isDigit() || it == '-' } }?.let { hits -> return hits.map { it.toCandidate() } }
        val words = Words.of(query).filter { it !in filler }.distinct()
        // Just "SNES" is more likely to mean the console than a game with that in its title
        if (words.isEmpty() || Platforms.isName(query)) return emptyList()
        val hits = ArrayList<Pair<Entry, Int>>()
        for (e in entries) {
            var inTitle = 0
            val fits = words.all { w ->
                val title = has(e.key, w)
                if (title) inTitle++
                title || w in e.system.words
            }
            if (fits && inTitle > 0) hits += e to score(e, words)
        }
        // "spiderman" and "megaman" are often written as one word
        if (hits.isEmpty()) {
            val joined = HashMap<System, String>()
            for (e in entries) {
                val title = joined.getOrPut(e.system) { words.filter { it !in e.system.words }.joinToString("") }
                if (title.length >= 5 && e.key.replace(" ", "").contains(title)) hits += e to score(e, words)
            }
        }
        return hits.sortedByDescending { it.second }.map { it.first.toCandidate() }
    }

    /** Games whose whole title appears somewhere in the text read from a box, longest title first. */
    fun fromBox(text: String): List<GameCandidate> {
        val words = Words.of(text)
        val seen = words.toSet()
        val run = " " + words.joinToString(" ") + " "
        return entries.mapNotNull { e ->
            val title = e.key.trim()
            if (title.length < 4 || title.all { it.isDigit() || it == ' ' }) return@mapNotNull null
            val inOrder = run.contains(e.key)
            // Words out of order are only convincing when there are a few of them
            if (!inOrder && title.count { it == ' ' }.let { it < 2 } || !inOrder && !title.split(' ').all { it in seen }) return@mapNotNull null
            val platform = e.system.words.count { it in seen && it !in filler }
            e to title.length * 10 + (if (inOrder) 40 else 0) + platform * 5 - regionRank(e) * 2 - e.edition.length.coerceAtMost(1)
        }.sortedByDescending { it.second }.take(40).map { it.first.toCandidate() }
    }

    /** The versions of one exact title, the user's own region first. [platform] null means any. */
    fun versions(title: String, platform: String?): List<GameCandidate> {
        val key = titleKey(title)
        if (key.isBlank()) return emptyList()
        return entries.filter { it.key == key && (platform == null || it.system.name == platform) }
            .sortedWith(compareBy({ regionRank(it) }, { it.edition.length })).map { it.toCandidate() }
    }

    private fun score(e: Entry, words: List<String>): Int {
        val asked = words.filter { has(e.key, it) }.joinToString(" ", " ", " ")
        val extra = e.key.count { it == ' ' } - asked.count { it == ' ' }
        return (if (e.key == asked) 10_000 else if (e.key.startsWith(asked)) 100 else 0) -
            extra * 30 - regionRank(e) * 60 - (if (e.edition.isEmpty()) 0 else 90) + (if (e.cover.isEmpty()) 0 else 5)
    }

    private fun regionRank(e: Entry): Int {
        val regions = e.region.split(", ")
        return home.indexOfFirst { it in regions }.let { if (it < 0) home.size else it }
    }

    private fun Entry.toCandidate(): GameCandidate {
        val c = columns
        fun text(i: Int) = c.getOrNull(i)?.takeIf { it.isNotEmpty() }
        return GameCandidate(
            name = title,
            platform = system.name,
            region = text(1),
            edition = text(2),
            releaseDate = text(3),
            developer = text(4),
            publisher = text(5),
            genre = text(6),
            franchise = text(7),
            productCode = text(8),
            barcode = text(9)?.substringBefore(';'),
            images = listOfNotNull(text(10)?.let { coverUrl(system.repo, system.branch, it) }),
            source = SOURCE,
        )
    }

    companion object {
        const val SOURCE = "game list"
        private const val COVERS = "https://raw.githubusercontent.com/libretro-thumbnails/"

        private val filler = setOf("the", "a", "an", "game", "games", "video", "nintendo", "sony", "sega", "microsoft", "for", "edition")

        @Volatile private var instance: GameCatalog? = null

        /** Takes a moment the first time, so call it away from the main thread. */
        fun get(context: Context): GameCatalog = instance ?: synchronized(this) {
            instance ?: context.assets.open("games.tsv").bufferedReader()
                .use { GameCatalog(it.lineSequence()) }.also { instance = it }
        }

        fun isCover(url: String) = url.startsWith(COVERS)

        private fun coverUrl(repo: String, branch: String, name: String) =
            "$COVERS$repo/$branch/Named_Boxarts/${Web.enc(name).replace("+", "%20")}.png"

        private fun titleKey(title: String): String {
            val words = Words.of(title)
            val start = if (words.size > 1 && words[0] in setOf("the", "a", "an")) 1 else 0
            return words.subList(start, words.size).joinToString(" ", " ", " ")
        }

        /** Numbers have to match exactly, so "mega man 1" doesn't find Mega Man 10. */
        private fun has(key: String, word: String) =
            if (word.all(Char::isDigit)) key.contains(" $word ") else key.contains(" $word")

        private fun plainCode(code: String) = code.filter(Char::isLetterOrDigit).uppercase()

        private fun homeRegions(country: String): List<String> = when (country.uppercase()) {
            "", "US", "CA", "MX" -> listOf("USA", "World", "Canada", "Europe", "UK", "Australia", "Japan")
            "JP" -> listOf("Japan", "World", "Asia", "USA", "Europe")
            "GB", "IE" -> listOf("UK", "Europe", "World", "Australia", "USA", "Japan")
            "AU", "NZ" -> listOf("Australia", "Europe", "World", "UK", "USA", "Japan")
            else -> listOf(Locale("", country).getDisplayCountry(Locale.US), "Europe", "World", "UK", "USA", "Japan")
        }
    }
}
